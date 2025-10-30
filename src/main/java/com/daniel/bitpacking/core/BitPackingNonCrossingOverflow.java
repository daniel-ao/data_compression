package com.daniel.bitpacking.core;

import com.daniel.bitpacking.api.BitPacking;
import com.daniel.bitpacking.api.SignedAware;
import com.daniel.bitpacking.util.BitOps;
import com.daniel.bitpacking.util.OverflowLayout;
import com.daniel.bitpacking.util.Signed;

/**
 * Non-crossing bit-packer with overflow area. Main area is block-aligned:
 * perWord = floor(32 / k), slots are placed LSB-first within a single 32-bit word.
 * Slot layout: slot = (payload << 1) | flag, k = 1 + max(s, o).
 */
public class BitPackingNonCrossingOverflow implements BitPacking, SignedAware {
	private int n;              // number of original integers
	private int s;              // small value bits
	private int o;              // overflow index bits
	private int k;              // slot bit width (1 + max(s, o))
	private int perWord;        // values per 32-bit word (floor(32/k))
	private int[] mainWords;    // packed slots
	private int[] overflow;     // raw overflow values (encoded if signed)
	private boolean signed;     // ZigZag enabled

	public BitPackingNonCrossingOverflow() {
		this.n = 0;
		this.s = 0;
		this.o = 0;
		this.k = 0;
		this.perWord = 32;
		this.mainWords = new int[0];
		this.overflow = new int[0];
		this.signed = false;
	}

	@Override
	public void setSigned(boolean signed) { this.signed = signed; }

	@Override
	public void compress(int[] input) {
		if (input == null) throw new IllegalArgumentException("input cannot be null");
		this.n = input.length;
		if (this.n == 0) {
			this.s = this.o = this.k = 0;
			this.perWord = 32;
			this.mainWords = new int[0];
			this.overflow = new int[0];
			return;
		}

		int maxVal = 0;
		for (int v : input) {
			int enc = this.signed ? Signed.toZigZag(v) : v;
			if (Integer.compareUnsigned(enc, maxVal) > 0) maxVal = enc;
		}

		// s-search upper bound: ceilLog2(maxVal) to avoid degenerate power-of-two case
		int sMax;
		if (maxVal == 0) sMax = 0; else if (maxVal < 0) sMax = 32; else sMax = BitOps.ceilLog2(maxVal);

		long bestTotalBits = Long.MAX_VALUE;
		int bestS = 0;
		for (int candS = 0; candS <= sMax; candS++) {
			int T = (candS == 32) ? 0xFFFFFFFF : ((candS == 0) ? 0 : ((1 << candS) - 1));
			int overflowCount = 0;
			for (int v : input) {
				int enc = this.signed ? Signed.toZigZag(v) : v;
				if (Integer.compareUnsigned(enc, T) > 0) overflowCount++;
			}
			int oBits = BitOps.ceilLog2(Math.max(1, overflowCount));
			int kBits = 1 + Math.max(candS, oBits);
			long total = (long) this.n * kBits + (long) overflowCount * 32L;
			if (total < bestTotalBits) { bestTotalBits = total; bestS = candS; }
		}

		this.s = bestS;
		int T = (this.s == 0) ? 0 : ((1 << this.s) - 1);
		int overflowCount = 0;
		for (int v : input) {
			int enc = this.signed ? Signed.toZigZag(v) : v;
			if (Integer.compareUnsigned(enc, T) > 0) overflowCount++;
		}
		this.o = BitOps.ceilLog2(Math.max(1, overflowCount));
		this.k = 1 + Math.max(this.s, this.o);

		if (this.k < 1 || this.k > 32) throw new IllegalArgumentException("k must be in [1,32]");
		this.perWord = 32 / this.k; // floor
		if (this.perWord < 1) throw new IllegalArgumentException("perWord must be >=1");

		int W = BitOps.ceilDiv(this.n, this.perWord);
		this.mainWords = new int[W]; // zeroed
		this.overflow = new int[overflowCount];

		int nextOverflowIdx = 0;
		final int slotMask = BitOps.mask(this.k);

		for (int i = 0; i < this.n; i++) {
			int vEnc = this.signed ? Signed.toZigZag(input[i]) : input[i];
			int flag;
			int payload;
			if (Integer.compareUnsigned(vEnc, T) <= 0) {
				flag = 0; payload = vEnc;
			} else {
				flag = 1; payload = nextOverflowIdx;
				this.overflow[nextOverflowIdx++] = vEnc;
			}
			int slot = (payload << 1) | flag;
			// Non-crossing write
			int w = i / this.perWord;
			int in = (i % this.perWord) * this.k;
			int clearMask = ~(slotMask << in);
			this.mainWords[w] = (this.mainWords[w] & clearMask) | ((slot & slotMask) << in);
		}
	}

	@Override
	public void decompress(int[] output) {
		if (output == null) throw new IllegalArgumentException("output cannot be null");
		if (output.length != this.n) throw new IllegalArgumentException("output length must equal original length n");
		for (int i = 0; i < this.n; i++) output[i] = get(i);
	}

	@Override
	public int get(int i) {
		if (i < 0 || i >= this.n) throw new IndexOutOfBoundsException();
		if (this.k == 0) return 0;
		int w = i / this.perWord;
		int in = (i % this.perWord) * this.k;
		int slot = (this.mainWords[w] >>> in) & BitOps.mask(this.k);
		int flag = OverflowLayout.flagFromSlot(slot);
		int payload = OverflowLayout.payloadFromSlot(slot);
		int enc = (flag == 0) ? payload : this.overflow[payload];
		return this.signed ? Signed.fromZigZag(enc) : enc;
	}

	@Override
	public int length() { return this.n; }

	@Override
	public int bitWidth() { return this.k; }
}

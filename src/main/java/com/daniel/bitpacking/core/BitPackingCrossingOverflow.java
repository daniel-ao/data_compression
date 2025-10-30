package com.daniel.bitpacking.core;

import com.daniel.bitpacking.api.BitPacking;
import com.daniel.bitpacking.api.SignedAware;
import com.daniel.bitpacking.util.BitOps;
import com.daniel.bitpacking.util.OverflowLayout;
import com.daniel.bitpacking.util.Signed;

/**
 * Crossing bit-packer with overflow area. Each main slot stores a flag in LSB
 * and a payload (either small value or overflow index) in the higher bits.
 * Slot width k = 1 + max(s, o), where s is small-value bits and o is bits for
 * overflow index. Slots are packed LSB-first using the crossing layout.
 */
public class BitPackingCrossingOverflow implements BitPacking, SignedAware {
	private int n;              // number of original integers
	private int s;              // small value bits
	private int o;              // overflow index bits
	private int k;              // slot bit width (1 + max(s, o))
	private int[] mainWords;    // packed slots
	private int[] overflow;     // raw overflow values
    private boolean signed;    // ZigZag enabled

	public BitPackingCrossingOverflow() {
		this.n = 0;
		this.s = 0;
		this.o = 0;
		this.k = 0;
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
			this.mainWords = new int[0];
			this.overflow = new int[0];
			return;
		}

		int maxVal = 0;
		for (int v : input) {
			int enc = this.signed ? Signed.toZigZag(v) : v;
			if (Integer.compareUnsigned(enc, maxVal) > 0) maxVal = enc;
		}

	// Use ceilLog2(maxVal) as upper bound to avoid the degenerate case when maxVal is a power of two
	// which would otherwise lead to choosing s that eliminates overflow but wastes a flag bit per slot.
	int sMax;
	if (maxVal == 0) sMax = 0; else if (maxVal < 0) sMax = 32; else sMax = BitOps.ceilLog2(maxVal); // inclusive upper bound for s search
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
			if (total < bestTotalBits) {
				bestTotalBits = total;
				bestS = candS;
			}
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

		// allocate main words and overflow array
		int totalBits = this.n * this.k;
		int W = BitOps.ceilDiv(totalBits, 32);
		this.mainWords = new int[W];
		this.overflow = new int[overflowCount];

		int nextOverflowIdx = 0;
		final int slotMask = BitOps.mask(this.k);

		for (int i = 0; i < this.n; i++) {
			int vEnc = this.signed ? Signed.toZigZag(input[i]) : input[i];
			int flag;
			int payload;
			if (Integer.compareUnsigned(vEnc, T) <= 0) {
				flag = 0;
				payload = vEnc;
			} else {
				flag = 1;
				payload = nextOverflowIdx;
				this.overflow[nextOverflowIdx++] = vEnc;
			}
			int slot = (payload << 1) | flag;
			// write 'slot' as k-bit value at position i using crossing writer
			int off = i * this.k;
			int w = off >>> 5;
			int in = off & 31;
			if (in + this.k <= 32) {
				int clearMask = ~(slotMask << in);
				this.mainWords[w] = (this.mainWords[w] & clearMask) | ((slot & slotMask) << in);
			} else {
				int lowBits = 32 - in;
				int lowMask = BitOps.mask(lowBits);
				int low = slot & lowMask;
				int highBits = this.k - lowBits;
				int highMask = BitOps.mask(highBits);
				int high = (slot >>> lowBits) & highMask;

				int clearMaskW0 = ~(lowMask << in);
				this.mainWords[w] = (this.mainWords[w] & clearMaskW0) | (low << in);

				int clearMaskW1 = ~highMask;
				this.mainWords[w + 1] = (this.mainWords[w + 1] & clearMaskW1) | high;
			}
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
		int off = i * this.k;
		int w = off >>> 5;
		int in = off & 31;
		int slot;
		if (in + this.k <= 32) {
			slot = (this.mainWords[w] >>> in) & BitOps.mask(this.k);
		} else {
			int lowBits = 32 - in;
			int low = (this.mainWords[w] >>> in) & BitOps.mask(lowBits);
			int high = this.mainWords[w + 1] & BitOps.mask(this.k - lowBits);
			slot = low | (high << lowBits);
		}
		int flag = OverflowLayout.flagFromSlot(slot);
		int payload = OverflowLayout.payloadFromSlot(slot);
		int enc = (flag == 0) ? payload : this.overflow[payload];
		return this.signed ? Signed.fromZigZag(enc) : enc;
	}

	@Override
	public int length() {
		return this.n;
	}

	@Override
	public int bitWidth() {
		return this.k;
	}
}

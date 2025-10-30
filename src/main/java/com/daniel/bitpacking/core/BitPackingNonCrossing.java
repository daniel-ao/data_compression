package com.daniel.bitpacking.core;

import com.daniel.bitpacking.api.BitPacking;
import com.daniel.bitpacking.api.SignedAware;
import com.daniel.bitpacking.util.BitOps;
import com.daniel.bitpacking.util.Signed;

/**
 * Non-crossing (block-aligned) bit-packing: each value's k bits stay within a single 32-bit word.
 * perWord = floor(32 / k). Values are placed LSB-first within each word.
 */
public class BitPackingNonCrossing implements BitPacking, SignedAware {
	private int n;          // number of original integers
	private int k;          // bit width used for packing
	private int perWord;    // number of values per 32-bit word
	private int[] words;    // packed words
    private boolean signed;

	public BitPackingNonCrossing() {
		this.n = 0;
		this.k = 0;
		this.perWord = 32;
		this.words = new int[0];
        this.signed = false;
	}

    @Override
    public void setSigned(boolean signed) { this.signed = signed; }

	@Override
	public void compress(int[] input) {
		if (input == null) throw new IllegalArgumentException("input cannot be null");
		this.n = input.length;
		if (n == 0) {
			this.k = 0;
			this.perWord = 32;
			this.words = new int[0];
			return;
		}

		int maxVal = 0;
		for (int v : input) {
			int enc = this.signed ? Signed.toZigZag(v) : v;
			if (Integer.compareUnsigned(enc, maxVal) > 0) maxVal = enc;
		}

		this.k = (maxVal == 0) ? 0 : (32 - Integer.numberOfLeadingZeros(maxVal));

		if (this.k == 0) {
			this.perWord = 32; // arbitrary, trivial all zeros
			this.words = new int[0];
			return;
		}

		if (this.k < 1 || this.k > 32) {
			throw new IllegalArgumentException("k must be in [1,32] for non-crossing");
		}

		this.perWord = 32 / this.k; // floor
		if (this.perWord == 0) {
			throw new IllegalArgumentException("k>32 unsupported in non-crossing");
		}

		int W = BitOps.ceilDiv(this.n, this.perWord);
		this.words = new int[W]; // zeroed

		final int valueMask = BitOps.mask(this.k);
		for (int i = 0; i < this.n; i++) {
			int vv = this.signed ? Signed.toZigZag(input[i]) : input[i];
			int v = vv & valueMask;
			int w = i / this.perWord;
			int in = (i % this.perWord) * this.k;

			int clearMask = ~(valueMask << in);
			this.words[w] = (this.words[w] & clearMask) | (v << in);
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
		int enc = (this.words[w] >>> in) & BitOps.mask(this.k);
		return this.signed ? Signed.fromZigZag(enc) : enc;
	}

	@Override
	public int length() { return this.n; }

	@Override
	public int bitWidth() { return this.k; }
}

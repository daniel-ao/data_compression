package com.daniel.bitpacking.core;

import com.daniel.bitpacking.api.BitPacking;
import com.daniel.bitpacking.util.BitOps;

/**
 * Non-crossing (block-aligned) bit-packing: each value's k bits stay within a single 32-bit word.
 * perWord = floor(32 / k). Values are placed LSB-first within each word.
 */
public class BitPackingNonCrossing implements BitPacking {
	private int n;          // number of original integers
	private int k;          // bit width used for packing
	private int perWord;    // number of values per 32-bit word
	private int[] words;    // packed words

	public BitPackingNonCrossing() {
		this.n = 0;
		this.k = 0;
		this.perWord = 32;
		this.words = new int[0];
	}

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
			if (v < 0) throw new IllegalArgumentException("Negative values not supported yet");
			if (v > maxVal) maxVal = v;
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
			int v = input[i] & valueMask;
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
		return (this.words[w] >>> in) & BitOps.mask(this.k);
	}

	@Override
	public int length() { return this.n; }

	@Override
	public int bitWidth() { return this.k; }
}

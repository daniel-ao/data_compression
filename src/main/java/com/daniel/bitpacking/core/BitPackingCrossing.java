package com.daniel.bitpacking.core;

import com.daniel.bitpacking.api.BitPacking;
import com.daniel.bitpacking.util.BitOps;

/**
 * Crossing (tight) bit-packing: values can span across 32-bit word boundaries.
 * Layout is LSB-first within each 32-bit word. Value i occupies bits [i*k .. i*k+k-1]
 * in the flat bitstream. Word index = (bitOffset >>> 5), in-word offset = (bitOffset & 31).
 */
public class BitPackingCrossing implements BitPacking {
	private int n;          // number of original integers
	private int k;          // bit width used for packing
	private int[] words;    // packed 32-bit words

	public BitPackingCrossing() {
		this.n = 0;
		this.k = 0;
		this.words = new int[0];
	}

	@Override
	public void compress(int[] input) {
		if (input == null) throw new IllegalArgumentException("input cannot be null");
		this.n = input.length;
		if (n == 0) {
			this.k = 0;
			this.words = new int[0];
			return;
		}

		int maxVal = 0;
		for (int v : input) {
			if (v < 0) {
				// For now, only non-negative supported (negative handling will be added later via ZigZag/bias)
				throw new IllegalArgumentException("Negative values not supported yet");
			}
			if (v > maxVal) maxVal = v;
		}

		// Compute bit width k as bit-length of maxVal: 0 if maxVal==0, else floor(log2(maxVal)) + 1
		this.k = (maxVal == 0) ? 0 : (32 - Integer.numberOfLeadingZeros(maxVal));

		if (this.k == 0) {
			this.words = new int[0];
			return;
		}

		int totalBits = n * this.k;
		int W = BitOps.ceilDiv(totalBits, 32);
		this.words = new int[W]; // zero-initialized

		final int valueMask = BitOps.mask(this.k);

		for (int i = 0; i < n; i++) {
			int v = input[i] & valueMask;
			int off = i * this.k;
			int w = off >>> 5;      // word index
			int in = off & 31;      // in-word offset

			if (in + this.k <= 32) {
				// Fits entirely within words[w]
				int clearMask = ~(valueMask << in);
				this.words[w] = (this.words[w] & clearMask) | (v << in);
			} else {
				// Spans two words
				int lowBits = 32 - in; // number of bits to store in words[w]
				int lowMask = BitOps.mask(lowBits);
				int low = v & lowMask;
				int highBits = this.k - lowBits;
				int highMask = BitOps.mask(highBits);
				int high = (v >>> lowBits) & highMask;

				int clearMaskW0 = ~(lowMask << in);
				this.words[w] = (this.words[w] & clearMaskW0) | (low << in);

				int clearMaskW1 = ~highMask; // position 0 in next word
				this.words[w + 1] = (this.words[w + 1] & clearMaskW1) | high;
			}
		}
	}

	@Override
	public void decompress(int[] output) {
		if (output == null) throw new IllegalArgumentException("output cannot be null");
		if (output.length != this.n) {
			throw new IllegalArgumentException("output length must equal original length n");
		}
		for (int i = 0; i < this.n; i++) {
			output[i] = get(i);
		}
	}

	@Override
	public int get(int i) {
		if (i < 0 || i >= this.n) throw new IndexOutOfBoundsException();
		if (this.k == 0) return 0;

		final int valueMask = BitOps.mask(this.k);
		int off = i * this.k;
		int w = off >>> 5;
		int in = off & 31;

		int v;
		if (in + this.k <= 32) {
			v = (this.words[w] >>> in);
		} else {
			int lowBits = 32 - in;
			int low = (this.words[w] >>> in) & BitOps.mask(lowBits);
			int high = this.words[w + 1] & BitOps.mask(this.k - lowBits);
			v = low | (high << lowBits);
		}
		return v & valueMask;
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

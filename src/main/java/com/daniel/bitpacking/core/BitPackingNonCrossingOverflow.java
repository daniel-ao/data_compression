package com.daniel.bitpacking.core;

import com.daniel.bitpacking.api.BitPacking;

/**
 * Placeholder for non-crossing packing with overflow area variant.
 * Currently unimplemented; methods throw UnsupportedOperationException.
 */
public class BitPackingNonCrossingOverflow implements BitPacking {
	@Override
	public void compress(int[] input) {
		throw new UnsupportedOperationException("Overflow variant not implemented yet");
	}

	@Override
	public void decompress(int[] output) {
		throw new UnsupportedOperationException("Overflow variant not implemented yet");
	}

	@Override
	public int get(int i) {
		throw new UnsupportedOperationException("Overflow variant not implemented yet");
	}

	@Override
	public int length() {
		return 0;
	}

	@Override
	public int bitWidth() {
		return 0;
	}
}

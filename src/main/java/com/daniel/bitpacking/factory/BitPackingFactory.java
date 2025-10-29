package com.daniel.bitpacking.factory;

import com.daniel.bitpacking.api.BitPacking;

public final class BitPackingFactory {
    private BitPackingFactory() {}

    public enum PackingMode { CROSSING, NON_CROSSING }
    public enum OverflowMode { NONE, WITH_OVERFLOW }

    public static BitPacking create(PackingMode packingMode, OverflowMode overflowMode) {
        // TODO: return appropriate implementation based on modes
        return null;
    }
}

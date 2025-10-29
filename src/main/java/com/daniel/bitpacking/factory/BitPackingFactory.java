package com.daniel.bitpacking.factory;

import com.daniel.bitpacking.api.BitPacking;
import com.daniel.bitpacking.core.*;

public final class BitPackingFactory {
    private BitPackingFactory() {}

    public enum PackingMode { CROSSING, NON_CROSSING }
    public enum OverflowMode { NONE, WITH_OVERFLOW }

    public static BitPacking create(PackingMode packingMode, OverflowMode overflowMode) {
        if (overflowMode == OverflowMode.NONE) {
            return packingMode == PackingMode.CROSSING
                    ? new BitPackingCrossing()
                    : new BitPackingNonCrossing();
        } else {
            return packingMode == PackingMode.CROSSING
                    ? new BitPackingCrossingOverflow()
                    : new BitPackingNonCrossingOverflow();
        }
    }
}

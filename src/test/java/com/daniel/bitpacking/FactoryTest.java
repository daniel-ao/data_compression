package com.daniel.bitpacking;

import com.daniel.bitpacking.api.BitPacking;
import com.daniel.bitpacking.core.BitPackingCrossing;
import com.daniel.bitpacking.core.BitPackingCrossingOverflow;
import com.daniel.bitpacking.core.BitPackingNonCrossing;
import com.daniel.bitpacking.core.BitPackingNonCrossingOverflow;
import com.daniel.bitpacking.factory.BitPackingFactory;
import com.daniel.bitpacking.factory.BitPackingFactory.OverflowMode;
import com.daniel.bitpacking.factory.BitPackingFactory.PackingMode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FactoryTest {
    @Test
    void testCreateCrossingNone() {
        BitPacking bp = BitPackingFactory.create(PackingMode.CROSSING, OverflowMode.NONE);
        assertTrue(bp instanceof BitPackingCrossing);
    }

    @Test
    void testCreateNonCrossingNone() {
        BitPacking bp = BitPackingFactory.create(PackingMode.NON_CROSSING, OverflowMode.NONE);
        assertTrue(bp instanceof BitPackingNonCrossing);
    }

    @Test
    void testCreateCrossingOverflow() {
        BitPacking bp = BitPackingFactory.create(PackingMode.CROSSING, OverflowMode.WITH_OVERFLOW);
        assertTrue(bp instanceof BitPackingCrossingOverflow);
    }

    @Test
    void testCreateNonCrossingOverflow() {
        BitPacking bp = BitPackingFactory.create(PackingMode.NON_CROSSING, OverflowMode.WITH_OVERFLOW);
        assertTrue(bp instanceof BitPackingNonCrossingOverflow);
    }
}

package com.daniel.bitpacking;

import com.daniel.bitpacking.util.OverflowLayout;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OverflowLayoutTest {

    @Test
    void testCalcSForCutoffPowers() {
        assertEquals(0, OverflowLayout.calcSForCutoff(0));   // 2^0 - 1 = 0
        assertEquals(1, OverflowLayout.calcSForCutoff(1));   // 2^1 - 1 = 1
        assertEquals(2, OverflowLayout.calcSForCutoff(3));   // 2^2 - 1 = 3
        assertEquals(3, OverflowLayout.calcSForCutoff(7));   // 2^3 - 1 = 7
        assertEquals(4, OverflowLayout.calcSForCutoff(15));  // 2^4 - 1 = 15
    }

    @Test
    void testCalcSForCutoffNonExact() {
        // Not exactly 2^s - 1 -> returns ceilLog2(cutoff+1)
        assertEquals(3, OverflowLayout.calcSForCutoff(6));   // ceilLog2(7) = 3
        assertEquals(5, OverflowLayout.calcSForCutoff(20));  // ceilLog2(21) = 5
    }

    @Test
    void testPayloadAndFlagExtraction() {
        // flag = 0, payload = 5 -> slot = (5<<1)|0 = 10
        int slot0 = (5 << 1) | 0;
        assertEquals(0, OverflowLayout.flagFromSlot(slot0));
        assertEquals(5, OverflowLayout.payloadFromSlot(slot0));

        // flag = 1, payload = 5 -> slot = (5<<1)|1 = 11
        int slot1 = (5 << 1) | 1;
        assertEquals(1, OverflowLayout.flagFromSlot(slot1));
        assertEquals(5, OverflowLayout.payloadFromSlot(slot1));

        // larger payload, ensure right shift is logical
        int payload = 0x00FF_FFFF;
        int slot = (payload << 1) | 1;
        assertEquals(1, OverflowLayout.flagFromSlot(slot));
        assertEquals(payload, OverflowLayout.payloadFromSlot(slot));
    }

    @Test
    void testInvalidCutoff() {
        assertThrows(IllegalArgumentException.class, () -> OverflowLayout.calcSForCutoff(-1));
    }
}

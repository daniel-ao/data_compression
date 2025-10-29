package com.daniel.bitpacking;

import com.daniel.bitpacking.util.BitOps;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BitOpsTest {

    @Test
    void testCeilLog2Basic() {
        assertEquals(0, BitOps.ceilLog2(1));
        assertEquals(1, BitOps.ceilLog2(2));
        assertEquals(2, BitOps.ceilLog2(3));
        assertEquals(10, BitOps.ceilLog2(1024));
        assertEquals(11, BitOps.ceilLog2(1025));
    }

    @Test
    void testCeilLog2Edges() {
        assertThrows(IllegalArgumentException.class, () -> BitOps.ceilLog2(0));
        assertEquals(31, BitOps.ceilLog2(1 << 30 | 1));
        assertEquals(31, BitOps.ceilLog2(Integer.MAX_VALUE));
    }

    @Test
    void testCeilDiv() {
        assertEquals(0, BitOps.ceilDiv(0, 32));
        assertEquals(2, BitOps.ceilDiv(33, 32));
        assertEquals(2, BitOps.ceilDiv(64, 32));
        assertEquals(2, BitOps.ceilDiv(63, 32));
        assertEquals(1, BitOps.ceilDiv(32, 32));
        assertEquals(1, BitOps.ceilDiv(1, 32));
        assertThrows(IllegalArgumentException.class, () -> BitOps.ceilDiv(1, 0));
        assertThrows(IllegalArgumentException.class, () -> BitOps.ceilDiv(1, -1));
    }

    @Test
    void testMask() {
        assertEquals(0, BitOps.mask(0));
        assertEquals(1, BitOps.mask(1));
        assertEquals(0x7FFFFFFF, BitOps.mask(31));
        assertEquals(0xFFFFFFFF, BitOps.mask(32));
        assertThrows(IllegalArgumentException.class, () -> BitOps.mask(-1));
        assertThrows(IllegalArgumentException.class, () -> BitOps.mask(33));
    }
}

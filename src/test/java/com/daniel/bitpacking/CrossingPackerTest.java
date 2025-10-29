package com.daniel.bitpacking;

import com.daniel.bitpacking.api.BitPacking;
import com.daniel.bitpacking.core.BitPackingCrossing;
import com.daniel.bitpacking.util.BitOps;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class CrossingPackerTest {

    @Test
    void testEmptyAndZeros() {
        BitPackingCrossing bp = new BitPackingCrossing();
        int[] empty = new int[0];
        bp.compress(empty);
        assertEquals(0, bp.length());
        assertEquals(0, bp.bitWidth());

        int[] zeros = new int[10];
        bp.compress(zeros);
        assertEquals(10, bp.length());
        assertEquals(0, bp.bitWidth());
        int[] out = new int[10];
        bp.decompress(out);
        assertArrayEquals(zeros, out);
    }

    @Test
    void testSingleAndMaxValues() {
        BitPackingCrossing bp = new BitPackingCrossing();
        int[] one = {7};
        bp.compress(one);
        assertEquals(1, bp.length());
        assertEquals(3, bp.bitWidth());
        assertEquals(7, bp.get(0));
        int[] out = new int[1];
        bp.decompress(out);
        assertArrayEquals(one, out);

        int[] max12 = {BitOps.mask(12)};
        bp.compress(max12);
        assertEquals(12, bp.bitWidth());
        assertEquals(BitOps.mask(12), bp.get(0));
    }

    @Test
    void testRoundTripSmallSamples() {
        BitPacking bp = new BitPackingCrossing();
        int[][] samples = new int[][]{
                {1,2,3,4,5},
                {0,0,0,0},
                {15, 1, 0, 7, 8, 31},
                {BitOps.mask(5), BitOps.mask(5), 0, 1}
        };
        for (int[] s : samples) {
            bp.compress(s);
            int[] out = new int[s.length];
            bp.decompress(out);
            assertArrayEquals(s, out);
            for (int i = 0; i < s.length; i++) {
                assertEquals(s[i], bp.get(i));
            }
        }
    }

    @Test
    void testCrossingWithK12() {
        // Force many crossings: k=12 -> values span across 32-bit boundaries frequently.
        BitPackingCrossing bp = new BitPackingCrossing();
        int n = 100;
        int[] arr = new int[n];
        Random rnd = new Random(123);
        int mask12 = BitOps.mask(12);
        for (int i = 0; i < n; i++) arr[i] = rnd.nextInt(mask12 + 1);
        bp.compress(arr);
        assertEquals(12, bp.bitWidth());
        int[] out = new int[n];
        bp.decompress(out);
        assertArrayEquals(arr, out);
        for (int i = 0; i < n; i++) {
            assertEquals(arr[i], bp.get(i));
        }
    }

    @RepeatedTest(2)
    void testRandomRoundTripVariousK() {
        Random rnd = new Random(42);
        BitPackingCrossing bp = new BitPackingCrossing();
        for (int trial = 0; trial < 10; trial++) {
            int k = 1 + rnd.nextInt(16); // 1..16
            int n = 1 + rnd.nextInt(200);
            int[] arr = new int[n];
            int mask = BitOps.mask(k);
            for (int i = 0; i < n; i++) arr[i] = rnd.nextInt(mask + 1);
            bp.compress(arr);
            assertEquals(k, bp.bitWidth());
            for (int i = 0; i < n; i++) assertEquals(arr[i], bp.get(i));
            int[] out = new int[n];
            bp.decompress(out);
            assertArrayEquals(arr, out);
        }
    }

    @Test
    void testRecompressClearsBits() {
        BitPackingCrossing bp = new BitPackingCrossing();
        int[] first = {1,2,3,4,5};
        bp.compress(first);
        int[] second = {31,31,31,31,31}; // larger k, but ensure write clears previous bits correctly
        bp.compress(second);
        int[] out = new int[second.length];
        bp.decompress(out);
        assertArrayEquals(second, out);
    }
}

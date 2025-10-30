package com.daniel.bitpacking;

//import com.daniel.bitpacking.api.BitPacking;
import com.daniel.bitpacking.core.BitPackingNonCrossing;
import com.daniel.bitpacking.util.BitOps;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class NonCrossingPackerTest {

    private static int getPrivateInt(Object o, String field) {
        try {
            Field f = o.getClass().getDeclaredField(field);
            f.setAccessible(true);
            return f.getInt(o);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static int[] getPrivateIntArray(Object o, String field) {
        try {
            Field f = o.getClass().getDeclaredField(field);
            f.setAccessible(true);
            return (int[]) f.get(o);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void testEmptyAndZeros() {
        BitPackingNonCrossing bp = new BitPackingNonCrossing();
        int[] empty = new int[0];
        bp.compress(empty);
        assertEquals(0, bp.length());
        assertEquals(0, bp.bitWidth());
        assertEquals(32, getPrivateInt(bp, "perWord"));

        int[] zeros = new int[7];
        bp.compress(zeros);
        assertEquals(7, bp.length());
        assertEquals(0, bp.bitWidth());
        assertEquals(32, getPrivateInt(bp, "perWord"));
        int[] out = new int[7];
        bp.decompress(out);
        assertArrayEquals(zeros, out);
    }

    @Test
    void testK12NoCrossingWordsLengthAndPadding() {
        BitPackingNonCrossing bp = new BitPackingNonCrossing();
        int n = 5; // odd to force partial last word
        int[] arr = new int[n];
        Random rnd = new Random(7);
        int k = 12;
        int mask = BitOps.mask(k);
        for (int i = 0; i < n; i++) arr[i] = rnd.nextInt(mask + 1);
        bp.compress(arr);
        assertEquals(k, bp.bitWidth());

        int perWord = getPrivateInt(bp, "perWord");
        assertEquals(32 / k, perWord); // should be 2
        int[] words = getPrivateIntArray(bp, "words");
        int expectedW = BitOps.ceilDiv(n, perWord);
        assertEquals(expectedW, words.length);

        // Verify padding bits in the last word are zero
        int usedInLast = n % perWord;
        if (usedInLast != 0) {
            int last = words[words.length - 1];
            int usedBits = usedInLast * k;
            int paddingMask = ~BitOps.mask(usedBits); // bits above used must be zero
            assertEquals(0, last & paddingMask);
        }

        int[] out = new int[n];
        bp.decompress(out);
        assertArrayEquals(arr, out);
        for (int i = 0; i < n; i++) assertEquals(arr[i], bp.get(i));
    }

    @Test
    void testRoundTripVariousK() {
        BitPackingNonCrossing bp = new BitPackingNonCrossing();
        Random rnd = new Random(1234);
        for (int trial = 0; trial < 10; trial++) {
            int k = 1 + rnd.nextInt(16); // 1..16 (some divide 32, some don't)
            int n = 1 + rnd.nextInt(200);
            int[] arr = new int[n];
            int mask = BitOps.mask(k);
            for (int i = 0; i < n; i++) arr[i] = rnd.nextInt(mask + 1);
            bp.compress(arr);
            assertEquals(k, bp.bitWidth());
            int[] out = new int[n];
            bp.decompress(out);
            assertArrayEquals(arr, out);
            for (int i = 0; i < n; i++) assertEquals(arr[i], bp.get(i));
        }
    }

    @Test
    void testRecompressClearsBits() {
        BitPackingNonCrossing bp = new BitPackingNonCrossing();
        int[] first = {1,2,3,4,5,6};
        bp.compress(first);
        int[] second = {BitOps.mask(12), BitOps.mask(12), 0, 1, 2, 3};
        bp.compress(second);
        int[] out = new int[second.length];
        bp.decompress(out);
        assertArrayEquals(second, out);
    }
}

package com.daniel.bitpacking;

import com.daniel.bitpacking.core.BitPackingCrossingOverflow;
import com.daniel.bitpacking.util.BitOps;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

public class CrossingOverflowPackerTest {

    private static int readSlot(int[] mainWords, int k, int index) {
        int off = index * k;
        int w = off >>> 5;
        int in = off & 31;
        if (in + k <= 32) {
            return (mainWords[w] >>> in) & BitOps.mask(k);
        } else {
            int lowBits = 32 - in;
            int low = (mainWords[w] >>> in) & BitOps.mask(lowBits);
            int high = mainWords[w + 1] & BitOps.mask(k - lowBits);
            return low | (high << lowBits);
        }
    }

    private static int[] getIntArrayField(Object obj, String name) throws Exception {
        Field f = obj.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return (int[]) f.get(obj);
    }

    private static int getIntField(Object obj, String name) throws Exception {
        Field f = obj.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return (int) f.get(obj);
    }

    @Test
    public void exampleSlotsAndRoundTrip() throws Exception {
        int[] input = {1, 2, 3, 1024, 4, 5, 2048};

        BitPackingCrossingOverflow packer = new BitPackingCrossingOverflow();
        packer.compress(input);

        // round-trip via get()
        for (int i = 0; i < input.length; i++) {
            assertEquals(input[i], packer.get(i));
        }

        int k = getIntField(packer, "k");
        int[] mainWords = getIntArrayField(packer, "mainWords");

        String[] expected = {"0-1", "0-2", "0-3", "1-0", "0-4", "0-5", "1-1"};
        for (int i = 0; i < input.length; i++) {
            int slot = readSlot(mainWords, k, i);
            int flag = slot & 1;
            int payload = slot >>> 1;
            String got = flag + "-" + payload;
            assertEquals(expected[i], got, "slot mismatch at index " + i);
        }
    }

    @Test
    public void heavyTailRoundTripAndSizeSanity() throws Exception {
        Random rnd = new Random(12345);
        int n = 2000;
        int[] input = new int[n];
        for (int i = 0; i < n; i++) {
            if (rnd.nextDouble() < 0.9) {
                input[i] = rnd.nextInt(32); // small values dominate
            } else {
                input[i] = rnd.nextInt(1 << 20); // occasional large values
            }
        }

        BitPackingCrossingOverflow packer = new BitPackingCrossingOverflow();
        packer.compress(input);

        int[] out = new int[n];
        packer.decompress(out);
        assertArrayEquals(input, out);

        int k = getIntField(packer, "k");
        int[] mainWords = getIntArrayField(packer, "mainWords");
        int[] overflow = getIntArrayField(packer, "overflow");

        int expectedWords = (int) Math.ceil((n * (double) k) / 32.0);
        assertEquals(expectedWords, mainWords.length);
        assertTrue(k >= 1 && k <= 32);
        assertTrue(overflow.length >= 0);
    }
}

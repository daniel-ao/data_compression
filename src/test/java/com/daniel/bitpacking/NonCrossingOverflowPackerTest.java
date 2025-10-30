package com.daniel.bitpacking;

import com.daniel.bitpacking.core.BitPackingNonCrossingOverflow;
import com.daniel.bitpacking.util.BitOps;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

public class NonCrossingOverflowPackerTest {

    private static int readSlotNonCrossing(int[] mainWords, int k, int perWord, int index) {
        int w = index / perWord;
        int in = (index % perWord) * k;
        return (mainWords[w] >>> in) & BitOps.mask(k);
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
        BitPackingNonCrossingOverflow packer = new BitPackingNonCrossingOverflow();
        packer.compress(input);

        // round-trip via get()
        for (int i = 0; i < input.length; i++) {
            assertEquals(input[i], packer.get(i));
        }

        int k = getIntField(packer, "k");
        int perWord = getIntField(packer, "perWord");
        int[] mainWords = getIntArrayField(packer, "mainWords");

        String[] expected = {"0-1", "0-2", "0-3", "1-0", "0-4", "0-5", "1-1"};
        for (int i = 0; i < input.length; i++) {
            int slot = readSlotNonCrossing(mainWords, k, perWord, i);
            int flag = slot & 1;
            int payload = slot >>> 1;
            String got = flag + "-" + payload;
            assertEquals(expected[i], got, "slot mismatch at index " + i);
        }
    }

    @Test
    public void heavyTailRoundTrip_sizeAndPadding() throws Exception {
        Random rnd = new Random(9876);
        int n = 2001; // non-multiple of perWord likely to test padding
        int[] input = new int[n];
        for (int i = 0; i < n; i++) {
            if (rnd.nextDouble() < 0.9) input[i] = rnd.nextInt(32); else input[i] = rnd.nextInt(1 << 20);
        }
        BitPackingNonCrossingOverflow packer = new BitPackingNonCrossingOverflow();
        packer.compress(input);

        int[] out = new int[n];
        packer.decompress(out);
        assertArrayEquals(input, out);

        int k = getIntField(packer, "k");
        int perWord = getIntField(packer, "perWord");
        int[] mainWords = getIntArrayField(packer, "mainWords");
        int[] overflow = getIntArrayField(packer, "overflow");

        assertTrue(k >= 1 && k <= 32);
        assertTrue(perWord >= 1);
        int expectedWords = (int) Math.ceil((double) n / perWord);
        assertEquals(expectedWords, mainWords.length);

        // Padding check: high unused bits in the last word must be zero
        int usedSlotsInLast = (n % perWord == 0) ? perWord : (n % perWord);
        int usedBitsInLast = usedSlotsInLast * k;
        int usedMask = BitOps.mask(usedBitsInLast);
        int lastWord = mainWords[mainWords.length - 1];
        assertEquals(0, lastWord & ~usedMask, "unused upper bits in last word must be zero");

        assertTrue(overflow.length >= 0);
    }
}

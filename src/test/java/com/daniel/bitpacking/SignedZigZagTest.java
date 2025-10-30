package com.daniel.bitpacking;

import com.daniel.bitpacking.api.BitPacking;
import com.daniel.bitpacking.api.SignedAware;
import com.daniel.bitpacking.core.BitPackingCrossing;
import com.daniel.bitpacking.core.BitPackingCrossingOverflow;
import com.daniel.bitpacking.core.BitPackingNonCrossing;
import com.daniel.bitpacking.util.Signed;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

public class SignedZigZagTest {

    @Test
    public void testZigZagRoundTrip() {
        int[] vals = {-3, -2, -1, 0, 1, 2, 3, Integer.MIN_VALUE, Integer.MAX_VALUE};
        for (int v : vals) {
            int enc = Signed.toZigZag(v);
            int dec = Signed.fromZigZag(enc);
            assertEquals(v, dec);
        }
    }

    private static void roundTrip(BitPacking p, int[] arr) {
        ((SignedAware) p).setSigned(true);
        p.compress(arr);
        int[] out = new int[arr.length];
        p.decompress(out);
        assertArrayEquals(arr, out);
        // check a few gets
        if (arr.length > 0) {
            assertEquals(arr[0], p.get(0));
            assertEquals(arr[arr.length-1], p.get(arr.length-1));
        }
    }

    @Test
    public void randomSignedCrossing() {
        Random rnd = new Random(1);
        int n = 1000;
        int[] a = new int[n];
        for (int i = 0; i < n; i++) a[i] = rnd.nextInt();
        BitPacking p = new BitPackingCrossing();
        roundTrip(p, a);
    }

    @Test
    public void randomSignedNonCrossing() {
        Random rnd = new Random(2);
        int n = 1000;
        int[] a = new int[n];
        for (int i = 0; i < n; i++) a[i] = rnd.nextInt();
        BitPacking p = new BitPackingNonCrossing();
        roundTrip(p, a);
    }

    @Test
    public void randomSignedCrossingOverflow() {
        Random rnd = new Random(3);
        int n = 1000;
        int[] a = new int[n];
        // mix negatives and positives, biased small with occasional large
        for (int i = 0; i < n; i++) {
            int r = rnd.nextInt(100);
            if (r < 70) a[i] = rnd.nextInt(256) - 128; // small
            else a[i] = rnd.nextInt();
        }
        BitPacking p = new BitPackingCrossingOverflow();
        roundTrip(p, a);
    }
}

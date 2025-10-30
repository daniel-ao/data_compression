package com.daniel.bitpacking;

import com.daniel.bitpacking.api.BitPacking;
import com.daniel.bitpacking.api.SignedAware;
import com.daniel.bitpacking.core.BitPackingCrossing;
import com.daniel.bitpacking.core.BitPackingCrossingOverflow;
import com.daniel.bitpacking.core.BitPackingNonCrossing;
import com.daniel.bitpacking.factory.BitPackingFactory;
import com.daniel.bitpacking.util.BitOps;
import com.daniel.bitpacking.util.Codec;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

public class RobustnessEdgeCasesTest {

    @Test
    void emptyArrays_allPackers() {
        // crossing
        BitPackingCrossing c = new BitPackingCrossing();
        c.compress(new int[0]);
        assertEquals(0, c.length());
        assertEquals(0, c.bitWidth());
        c.decompress(new int[0]);

        // non-crossing
        BitPackingNonCrossing nc = new BitPackingNonCrossing();
        nc.compress(new int[0]);
        assertEquals(0, nc.length());
        assertEquals(0, nc.bitWidth());
        nc.decompress(new int[0]);

        // crossing + overflow
        BitPackingCrossingOverflow co = new BitPackingCrossingOverflow();
        co.compress(new int[0]);
        assertEquals(0, co.length());
        assertEquals(0, co.bitWidth());
        co.decompress(new int[0]);
    }

    @Test
    void allZeros_k0_nonOverflowModes() {
        int[] zeros = new int[16];
        // crossing
        BitPackingCrossing c = new BitPackingCrossing();
        c.compress(zeros);
        assertEquals(0, c.bitWidth());
        int[] outC = new int[zeros.length];
        c.decompress(outC);
        assertArrayEquals(zeros, outC);
        // non-crossing
        BitPackingNonCrossing nc = new BitPackingNonCrossing();
        nc.compress(zeros);
        assertEquals(0, nc.bitWidth());
        int[] outNC = new int[zeros.length];
        nc.decompress(outNC);
        assertArrayEquals(zeros, outNC);
        // overflow mode: may use k>=1 due to flag bit, but must round-trip zeros
        BitPackingCrossingOverflow co = new BitPackingCrossingOverflow();
        co.compress(zeros);
        int[] outCO = new int[zeros.length];
        co.decompress(outCO);
        assertArrayEquals(zeros, outCO);
    }

    @Test
    void singleElement_roundTrip_allModes() {
        int[] one = {123456};
        // crossing
        BitPackingCrossing c = new BitPackingCrossing();
        c.compress(one);
        assertEquals(one[0], c.get(0));
        // non-crossing
        BitPackingNonCrossing nc = new BitPackingNonCrossing();
        nc.compress(one);
        assertEquals(one[0], nc.get(0));
        // overflow
        BitPackingCrossingOverflow co = new BitPackingCrossingOverflow();
        co.compress(one);
        assertEquals(one[0], co.get(0));
    }

    @Test
    void valuesForceK32_unsignedAndSigned() {
        // unsigned perspective: negative ints should yield k=32 and round-trip as same bit pattern
        int[] arrUnsigned = {-1, 0x80000000};
        BitPackingCrossing c = new BitPackingCrossing();
        c.compress(arrUnsigned);
        assertEquals(32, c.bitWidth());
        int[] outC = new int[arrUnsigned.length];
        c.decompress(outC);
        assertArrayEquals(arrUnsigned, outC);

        BitPackingNonCrossing nc = new BitPackingNonCrossing();
        nc.compress(arrUnsigned);
        assertEquals(32, nc.bitWidth());
        int[] outNC = new int[arrUnsigned.length];
        nc.decompress(outNC);
        assertArrayEquals(arrUnsigned, outNC);

        // signed ZigZag: MIN_VALUE forces 32-bit encoded width
        int[] arrSigned = {Integer.MIN_VALUE, -1, 0};
        BitPackingCrossing cS = new BitPackingCrossing();
        ((SignedAware) cS).setSigned(true);
        cS.compress(arrSigned);
        assertEquals(32, cS.bitWidth());
        int[] outCS = new int[arrSigned.length];
        cS.decompress(outCS);
        assertArrayEquals(arrSigned, outCS);

        BitPackingNonCrossing ncS = new BitPackingNonCrossing();
        ((SignedAware) ncS).setSigned(true);
        ncS.compress(arrSigned);
        assertEquals(32, ncS.bitWidth());
        int[] outNCS = new int[arrSigned.length];
        ncS.decompress(outNCS);
        assertArrayEquals(arrSigned, outNCS);
    }

    @Test
    void nonCrossing_impossibleK_gt32_throwsCleanError() throws Exception {
        // This scenario cannot arise via normal compress(), but we validate the guard by simulating k>32
        BitPackingNonCrossing nc = new BitPackingNonCrossing();
        // reflectively set internal fields
        Field fK = nc.getClass().getDeclaredField("k");
        Field fN = nc.getClass().getDeclaredField("n");
        Field fPer = nc.getClass().getDeclaredField("perWord");
        Field fWords = nc.getClass().getDeclaredField("words");
        fK.setAccessible(true); fN.setAccessible(true); fPer.setAccessible(true); fWords.setAccessible(true);
        fK.setInt(nc, 33);
        fN.setInt(nc, 1);
        fPer.setInt(nc, 1);
        fWords.set(nc, new int[]{0});
        // Any operation that uses mask(k) should throw
        assertThrows(IllegalArgumentException.class, () -> nc.get(0));
    }

    @Test
    void repeatedCompress_reuseAndResizeBuffers() {
        // crossing
        BitPackingCrossing c = new BitPackingCrossing();
        int[] a = {1,2,3,4,5};
        int[] b = {BitOps.mask(12), 7, 0, 1024, 31, 1, 2, 3};
        c.compress(a);
        c.compress(b);
        int[] out = new int[b.length];
        c.decompress(out);
        assertArrayEquals(b, out);

        // non-crossing
        BitPackingNonCrossing nc = new BitPackingNonCrossing();
        nc.compress(a);
        nc.compress(b);
        int[] out2 = new int[b.length];
        nc.decompress(out2);
        assertArrayEquals(b, out2);

        // crossing + overflow
        BitPackingCrossingOverflow co = new BitPackingCrossingOverflow();
        co.compress(a);
        co.compress(b);
        int[] out3 = new int[b.length];
        co.decompress(out3);
        assertArrayEquals(b, out3);
    }

    @Test
    void serializationDeserialization_random_allModes_signedAndUnsigned() throws Exception {
        Random rnd = new Random(123);
        for (boolean signed : new boolean[]{false, true}) {
            for (BitPackingFactory.PackingMode pm : new BitPackingFactory.PackingMode[]{BitPackingFactory.PackingMode.CROSSING, BitPackingFactory.PackingMode.NON_CROSSING}) {
                // no-overflow modes
                int n = 1000;
                int[] arr = new int[n];
                for (int i = 0; i < n; i++) {
                    int v = signed ? (rnd.nextBoolean() ? rnd.nextInt() : -rnd.nextInt()) : rnd.nextInt(1<<12);
                    arr[i] = v;
                }
                BitPacking packer = BitPackingFactory.create(pm, BitPackingFactory.OverflowMode.NONE);
                if (packer instanceof SignedAware) ((SignedAware) packer).setSigned(signed);
                packer.compress(arr);
                Path tmp = Files.createTempFile("rt-", ".bp");
                Codec.writeBp(tmp, pm, BitPackingFactory.OverflowMode.NONE, packer);
                Codec.Bp bp = Codec.readBp(tmp);
                assertEquals(n, bp.n);
                // verify direct get and full decompression
                int[] out = new int[n];
                for (int i = 0; i < n; i++) out[i] = Codec.get(bp, i);
                assertArrayEquals(arr, out);
                Files.deleteIfExists(tmp);
            }
            // crossing + overflow
            int n2 = 1500;
            int[] arr2 = new int[n2];
            for (int i = 0; i < n2; i++) {
                // heavy-tail: mostly small, occasional large (and negatives if signed)
                if (rnd.nextDouble() < 0.9) {
                    arr2[i] = signed ? (rnd.nextInt(64) - 32) : rnd.nextInt(64);
                } else {
                    int big = rnd.nextInt(1<<28);
                    arr2[i] = signed ? (rnd.nextBoolean() ? big : -big) : big;
                }
            }
            BitPacking packer2 = BitPackingFactory.create(BitPackingFactory.PackingMode.CROSSING, BitPackingFactory.OverflowMode.WITH_OVERFLOW);
            if (packer2 instanceof SignedAware) ((SignedAware) packer2).setSigned(signed);
            packer2.compress(arr2);
            Path tmp2 = Files.createTempFile("rt-ov-", ".bp");
            Codec.writeBp(tmp2, BitPackingFactory.PackingMode.CROSSING, BitPackingFactory.OverflowMode.WITH_OVERFLOW, packer2);
            Codec.Bp bp2 = Codec.readBp(tmp2);
            assertEquals(n2, bp2.n);
            int[] out2 = new int[n2];
            for (int i = 0; i < n2; i++) out2[i] = Codec.get(bp2, i);
            assertArrayEquals(arr2, out2);
            Files.deleteIfExists(tmp2);
        }
    }
}

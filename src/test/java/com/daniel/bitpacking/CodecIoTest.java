package com.daniel.bitpacking;

import com.daniel.bitpacking.api.BitPacking;
import com.daniel.bitpacking.factory.BitPackingFactory;
import com.daniel.bitpacking.util.Codec;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

public class CodecIoTest {

    @Test
    public void crossingOverflow_roundTrip_fileIO() throws Exception {
        int[] input = {1,2,3,1024,4,5,2048};
        Path inBin = Files.createTempFile("bp-in", ".bin");
        Path outBp = Files.createTempFile("bp-out", ".bp");
        Path outBin = Files.createTempFile("bp-decompressed", ".bin");

        // write raw input
        Codec.writeRawIntsLE(inBin, input);

        // compress via packer and write .bp
        BitPacking packer = BitPackingFactory.create(BitPackingFactory.PackingMode.CROSSING, BitPackingFactory.OverflowMode.WITH_OVERFLOW);
        packer.compress(input);
        Codec.writeBp(outBp, BitPackingFactory.PackingMode.CROSSING, BitPackingFactory.OverflowMode.WITH_OVERFLOW, packer);

        // read .bp and spot-check get()
        Codec.Bp bp = Codec.readBp(outBp);
        assertEquals(input.length, bp.n);
        assertTrue(bp.k >= 1);
        assertEquals(1, bp.o); // for this example overflowCount=2 -> o=1
        assertEquals(3, bp.s);
        assertEquals(4, bp.k); // k = 1+max(s=3,o=1)
        // check slots map back to values
        for (int i = 0; i < input.length; i++) assertEquals(input[i], Codec.get(bp, i));

        // decompress to raw bin and verify
        Codec.decompressToFile(bp, outBin);
        int[] roundTrip = Codec.readRawIntsLE(outBin);
        assertArrayEquals(input, roundTrip);
    }

    @Test
    public void crossing_noOverflow_randomRoundTrip() throws Exception {
        Random rnd = new Random(42);
        int n = 500;
        int[] input = new int[n];
        for (int i = 0; i < n; i++) input[i] = rnd.nextInt(1<<12);

        Path outBp = Files.createTempFile("bp-out", ".bp");
        BitPacking packer = BitPackingFactory.create(BitPackingFactory.PackingMode.CROSSING, BitPackingFactory.OverflowMode.NONE);
        packer.compress(input);
        Codec.writeBp(outBp, BitPackingFactory.PackingMode.CROSSING, BitPackingFactory.OverflowMode.NONE, packer);
        Codec.Bp bp = Codec.readBp(outBp);
        int[] out = new int[n];
        for (int i = 0; i < n; i++) out[i] = Codec.get(bp, i);
        assertArrayEquals(input, out);
    }

    @Test
    public void nonCrossing_noOverflow_randomRoundTrip() throws Exception {
        Random rnd = new Random(7);
        int n = 300;
        int[] input = new int[n];
        for (int i = 0; i < n; i++) input[i] = rnd.nextInt(1<<10);

        Path outBp = Files.createTempFile("bp-out", ".bp");
        BitPacking packer = BitPackingFactory.create(BitPackingFactory.PackingMode.NON_CROSSING, BitPackingFactory.OverflowMode.NONE);
        packer.compress(input);
        Codec.writeBp(outBp, BitPackingFactory.PackingMode.NON_CROSSING, BitPackingFactory.OverflowMode.NONE, packer);
        Codec.Bp bp = Codec.readBp(outBp);
        int[] out = new int[n];
        for (int i = 0; i < n; i++) out[i] = Codec.get(bp, i);
        assertArrayEquals(input, out);
    }

    @Test
    public void nonCrossingOverflow_roundTrip_fileIO() throws Exception {
        int[] input = {1,2,3,1024,4,5,2048};
        Path inBin = Files.createTempFile("bp-in", ".bin");
        Path outBp = Files.createTempFile("bp-out", ".bp");
        Path outBin = Files.createTempFile("bp-decompressed", ".bin");

        Codec.writeRawIntsLE(inBin, input);

        BitPacking packer = BitPackingFactory.create(BitPackingFactory.PackingMode.NON_CROSSING, BitPackingFactory.OverflowMode.WITH_OVERFLOW);
        packer.compress(input);
        Codec.writeBp(outBp, BitPackingFactory.PackingMode.NON_CROSSING, BitPackingFactory.OverflowMode.WITH_OVERFLOW, packer);

        Codec.Bp bp = Codec.readBp(outBp);
        assertEquals(input.length, bp.n);
        assertTrue(bp.k >= 1);
        // check slots map back to values
        for (int i = 0; i < input.length; i++) assertEquals(input[i], Codec.get(bp, i));

        Codec.decompressToFile(bp, outBin);
        int[] roundTrip = Codec.readRawIntsLE(outBin);
        assertArrayEquals(input, roundTrip);
    }
}

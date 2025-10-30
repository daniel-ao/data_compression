package com.daniel.bitpacking.util;

import com.daniel.bitpacking.api.BitPacking;
import com.daniel.bitpacking.core.BitPackingCrossing;
import com.daniel.bitpacking.core.BitPackingCrossingOverflow;
import com.daniel.bitpacking.core.BitPackingNonCrossing;
import com.daniel.bitpacking.core.BitPackingNonCrossingOverflow;
import com.daniel.bitpacking.factory.BitPackingFactory;

import java.io.*;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Codec for the on-disk .bp format and simple little-endian raw int I/O.
 *
 * File format (.bp), all 32-bit little-endian ints:
 * magic=0x31305042 ('BP01'), version=1,
 * mode (0=crossing,1=noncrossing), overflow (0/1),
 * n, k, s, o, perWord, overflowCount,
 * mainLen, then main words..., then overflow words...
 */
public final class Codec {
    private Codec() {}

    public static final int MAGIC = 0x31305042; // 'B''P''0''1' in little-endian
    public static final int VERSION = 1;

    public enum Mode { CROSSING(0), NON_CROSSING(1); public final int code; Mode(int c){code=c;} public static Mode from(int c){return c==0?CROSSING:NON_CROSSING;}}

    public static final class Bp {
    public Mode mode;
        public boolean overflow;
    public boolean signed;
        public int n;
        public int k;
        public int s; // only for overflow variants
        public int o; // only for overflow variants
        public int perWord; // only for non-crossing
        public int[] main; // crossing or crossing+overflow main slots/words
        public int[] overflowArr; // overflow values if overflow
    }

    // ---------------- Little-endian primitives ----------------
    private static void writeIntLE(DataOutput out, int v) throws IOException {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
        out.write((v >>> 16) & 0xFF);
        out.write((v >>> 24) & 0xFF);
    }

    private static int readIntLE(DataInput in) throws IOException {
        int b0 = in.readUnsignedByte();
        int b1 = in.readUnsignedByte();
        int b2 = in.readUnsignedByte();
        int b3 = in.readUnsignedByte();
        return (b0) | (b1 << 8) | (b2 << 16) | (b3 << 24);
    }

    // ---------------- Raw int .bin helpers ----------------
    public static int[] readRawIntsLE(Path path) throws IOException {
        byte[] bytes = Files.readAllBytes(path);
        if (bytes.length % 4 != 0) throw new IOException("Input .bin length not multiple of 4");
        int n = bytes.length / 4;
        int[] arr = new int[n];
        ByteBuffer bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < n; i++) arr[i] = bb.getInt();
        return arr;
    }

    public static void writeRawIntsLE(Path path, int[] arr) throws IOException {
        ByteBuffer bb = ByteBuffer.allocate(arr.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (int v : arr) bb.putInt(v);
        Files.write(path, bb.array());
    }

    // ---------------- .bp read/write ----------------
    public static void writeBp(Path out, BitPackingFactory.PackingMode pm, BitPackingFactory.OverflowMode om, BitPacking packer) throws IOException {
        Bp bp = fromPacker(pm, om, packer);
        try (DataOutputStream dos = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(out)))) {
            writeIntLE(dos, MAGIC);
            writeIntLE(dos, VERSION);
            writeIntLE(dos, bp.mode.code);
            writeIntLE(dos, bp.overflow ? 1 : 0);
            writeIntLE(dos, bp.signed ? 1 : 0);
            writeIntLE(dos, bp.n);
            writeIntLE(dos, bp.k);
            writeIntLE(dos, bp.s);
            writeIntLE(dos, bp.o);
            writeIntLE(dos, bp.perWord);
            int overflowCount = bp.overflowArr == null ? 0 : bp.overflowArr.length;
            writeIntLE(dos, overflowCount);
            int mainLen = bp.main == null ? 0 : bp.main.length;
            writeIntLE(dos, mainLen);
            if (mainLen > 0) for (int w : bp.main) writeIntLE(dos, w);
            if (overflowCount > 0) for (int v : bp.overflowArr) writeIntLE(dos, v);
        }
    }

    public static Bp readBp(Path in) throws IOException {
        try (DataInputStream dis = new DataInputStream(new BufferedInputStream(Files.newInputStream(in)))) {
            int magic = readIntLE(dis);
            if (magic != MAGIC) throw new IOException("Invalid magic in .bp");
            int ver = readIntLE(dis);
            if (ver != VERSION) throw new IOException("Unsupported .bp version: " + ver);
            Mode mode = Mode.from(readIntLE(dis));
            boolean overflow = readIntLE(dis) != 0;
            boolean signed = readIntLE(dis) != 0;
            Bp bp = new Bp();
            bp.mode = mode;
            bp.overflow = overflow;
            bp.signed = signed;
            bp.n = readIntLE(dis);
            bp.k = readIntLE(dis);
            bp.s = readIntLE(dis);
            bp.o = readIntLE(dis);
            bp.perWord = readIntLE(dis);
            int overflowCount = readIntLE(dis);
            int mainLen = readIntLE(dis);
            bp.main = new int[mainLen];
            for (int i = 0; i < mainLen; i++) bp.main[i] = readIntLE(dis);
            if (overflowCount > 0) {
                bp.overflowArr = new int[overflowCount];
                for (int i = 0; i < overflowCount; i++) bp.overflowArr[i] = readIntLE(dis);
            } else {
                bp.overflowArr = new int[0];
            }
            return bp;
        }
    }

    // Build Bp from a packed instance via reflection to extract internal arrays and fields
    public static Bp fromPacker(BitPackingFactory.PackingMode pm, BitPackingFactory.OverflowMode om, BitPacking packer) {
        try {
            Bp bp = new Bp();
            bp.mode = (pm == BitPackingFactory.PackingMode.CROSSING) ? Mode.CROSSING : Mode.NON_CROSSING;
            bp.overflow = (om == BitPackingFactory.OverflowMode.WITH_OVERFLOW);
            bp.n = packer.length();
            bp.k = packer.bitWidth();
            // Discover signed flag via reflection if available
            try {
                Field fSigned = packer.getClass().getDeclaredField("signed");
                fSigned.setAccessible(true);
                Object sv = fSigned.get(packer);
                bp.signed = (sv instanceof Boolean) ? (Boolean) sv : false;
            } catch (NoSuchFieldException ignore) {
                bp.signed = false;
            } catch (IllegalAccessException e) {
                throw new RuntimeException(e);
            }
            if (bp.overflow) {
                if (packer instanceof BitPackingCrossingOverflow) {
                    BitPackingCrossingOverflow p = (BitPackingCrossingOverflow) packer;
                    Field fs = p.getClass().getDeclaredField("s"); fs.setAccessible(true);
                    Field fo = p.getClass().getDeclaredField("o"); fo.setAccessible(true);
                    Field fMain = p.getClass().getDeclaredField("mainWords"); fMain.setAccessible(true);
                    Field fOv = p.getClass().getDeclaredField("overflow"); fOv.setAccessible(true);
                    bp.s = (int) fs.get(p);
                    bp.o = (int) fo.get(p);
                    bp.perWord = 0;
                    bp.main = (int[]) fMain.get(p);
                    bp.overflowArr = (int[]) fOv.get(p);
                } else if (packer instanceof BitPackingNonCrossingOverflow) {
                    BitPackingNonCrossingOverflow p = (BitPackingNonCrossingOverflow) packer;
                    Field fs = p.getClass().getDeclaredField("s"); fs.setAccessible(true);
                    Field fo = p.getClass().getDeclaredField("o"); fo.setAccessible(true);
                    Field fPer = p.getClass().getDeclaredField("perWord"); fPer.setAccessible(true);
                    Field fMain = p.getClass().getDeclaredField("mainWords"); fMain.setAccessible(true);
                    Field fOv = p.getClass().getDeclaredField("overflow"); fOv.setAccessible(true);
                    bp.s = (int) fs.get(p);
                    bp.o = (int) fo.get(p);
                    bp.perWord = (int) fPer.get(p);
                    bp.main = (int[]) fMain.get(p);
                    bp.overflowArr = (int[]) fOv.get(p);
                } else {
                    throw new IllegalArgumentException("Unsupported packer type for overflow serialization");
                }
            } else {
                if (packer instanceof BitPackingCrossing) {
                    BitPackingCrossing p = (BitPackingCrossing) packer;
                    Field fWords = p.getClass().getDeclaredField("words"); fWords.setAccessible(true);
                    bp.s = bp.o = 0; bp.perWord = 0;
                    bp.main = (int[]) fWords.get(p);
                    bp.overflowArr = new int[0];
                } else if (packer instanceof BitPackingNonCrossing) {
                    BitPackingNonCrossing p = (BitPackingNonCrossing) packer;
                    Field fWords = p.getClass().getDeclaredField("words"); fWords.setAccessible(true);
                    Field fPer = p.getClass().getDeclaredField("perWord"); fPer.setAccessible(true);
                    bp.s = bp.o = 0;
                    bp.perWord = (int) fPer.get(p);
                    bp.main = (int[]) fWords.get(p);
                    bp.overflowArr = new int[0];
                } else {
                    throw new IllegalArgumentException("Unsupported packer type for serialization");
                }
            }
            return bp;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Reflection failed: " + e, e);
        }
    }

    // ---------------- Value access/decompression from .bp ----------------
    public static int get(Bp bp, int index) {
        if (index < 0 || index >= bp.n) throw new IndexOutOfBoundsException();
        if (bp.k == 0) return 0;
        if (bp.mode == Mode.CROSSING) {
            if (bp.overflow) {
                // crossing + overflow: read slot from main
                int off = index * bp.k;
                int w = off >>> 5;
                int in = off & 31;
                int slot;
                if (in + bp.k <= 32) {
                    slot = (bp.main[w] >>> in) & BitOps.mask(bp.k);
                } else {
                    int lowBits = 32 - in;
                    int low = (bp.main[w] >>> in) & BitOps.mask(lowBits);
                    int high = bp.main[w + 1] & BitOps.mask(bp.k - lowBits);
                    slot = low | (high << lowBits);
                }
                int flag = OverflowLayout.flagFromSlot(slot);
                int payload = OverflowLayout.payloadFromSlot(slot);
                int enc = (flag == 0 ? payload : bp.overflowArr[payload]);
                return bp.signed ? Signed.fromZigZag(enc) : enc;
            } else {
                // crossing without overflow
                int off = index * bp.k;
                int w = off >>> 5;
                int in = off & 31;
                if (in + bp.k <= 32) {
                    int enc = (bp.main[w] >>> in) & BitOps.mask(bp.k);
                    return bp.signed ? Signed.fromZigZag(enc) : enc;
                } else {
                    int lowBits = 32 - in;
                    int low = (bp.main[w] >>> in) & BitOps.mask(lowBits);
                    int high = bp.main[w + 1] & BitOps.mask(bp.k - lowBits);
                    int enc = (low | (high << lowBits)) & BitOps.mask(bp.k);
                    return bp.signed ? Signed.fromZigZag(enc) : enc;
                }
            }
        } else {
            // non-crossing
            int w = index / bp.perWord;
            int in = (index % bp.perWord) * bp.k;
            if (bp.overflow) {
                int slot = (bp.main[w] >>> in) & BitOps.mask(bp.k);
                int flag = OverflowLayout.flagFromSlot(slot);
                int payload = OverflowLayout.payloadFromSlot(slot);
                int enc = (flag == 0 ? payload : bp.overflowArr[payload]);
                return bp.signed ? Signed.fromZigZag(enc) : enc;
            } else {
                int enc = (bp.main[w] >>> in) & BitOps.mask(bp.k);
                return bp.signed ? Signed.fromZigZag(enc) : enc;
            }
        }
    }

    public static void decompressToFile(Bp bp, Path outBin) throws IOException {
        int[] out = new int[bp.n];
        for (int i = 0; i < bp.n; i++) out[i] = get(bp, i);
        writeRawIntsLE(outBin, out);
    }
}

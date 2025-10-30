package com.daniel.bitpacking.cli;

import com.daniel.bitpacking.api.BitPacking;
import com.daniel.bitpacking.core.BitPackingCrossingOverflow;
import com.daniel.bitpacking.factory.BitPackingFactory;
import com.daniel.bitpacking.factory.BitPackingFactory.OverflowMode;
import com.daniel.bitpacking.factory.BitPackingFactory.PackingMode;
import com.daniel.bitpacking.util.BitOps;
import com.daniel.bitpacking.util.OverflowLayout;

import java.lang.reflect.Field;
import java.util.Arrays;

public final class Main {
    public static void main(String[] args) {
        try {
            run(args);
        } catch (Exception e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(1);
        }
    }

    private static void run(String[] args) {
        if (args.length == 0 || hasArg(args, "--help")) {
            printHelp();
            return;
        }
        // Subcommands: compress|get|decompress|bench
        String cmd = args[0];
        if ("compress".equalsIgnoreCase(cmd)) { cmdCompress(args); return; }
        if ("get".equalsIgnoreCase(cmd)) { cmdGet(args); return; }
        if ("decompress".equalsIgnoreCase(cmd)) { cmdDecompress(args); return; }
        if ("bench".equalsIgnoreCase(cmd)) {
            String[] tail = java.util.Arrays.copyOfRange(args, 1, args.length);
            com.daniel.bitpacking.bench.BenchRunner.run(tail);
            return;
        }

        // Legacy array demo mode (no subcommand)
        PackingMode pm = parseMode(getArgValue(args, "--mode", "crossing"));
        OverflowMode om = parseOverflow(getArgValue(args, "--overflow", "with-overflow"));
        // Determine signedness BEFORE parsing --input/--expected so we accept negatives when --signed=true
        String signedStr = getArgValue(args, "--signed", "false");
        boolean signed = Boolean.parseBoolean(signedStr);
        String inputStr = getArgValue(args, "--input", null);
        String expectedStr = getArgValue(args, "--expected", null);
        boolean dump = hasArg(args, "--dump");

        if (inputStr == null) throw new IllegalArgumentException("--input is required (comma-separated ints)");
        int[] input = parseIntList(inputStr, signed);
        int[] expected = expectedStr != null ? parseIntList(expectedStr, signed) : null;

        BitPacking packer = BitPackingFactory.create(pm, om);
        // If packer supports signed, set it
        if (packer instanceof com.daniel.bitpacking.api.SignedAware) {
            ((com.daniel.bitpacking.api.SignedAware) packer).setSigned(signed);
        }
        System.out.println("Mode: " + pm + ", Overflow: " + om);
        System.out.println("Input (n=" + input.length + "): " + Arrays.toString(input));

        try {
            packer.compress(input);
        } catch (UnsupportedOperationException uoe) {
            System.err.println("Selected implementation is not available yet: " + uoe.getMessage());
            System.err.println("Try --mode crossing --overflow with-overflow or --overflow none");
            return;
        }

        int n = packer.length();
        int k = packer.bitWidth();
        System.out.println("bitWidth k=" + k);

        // Round-trip
        int[] out = new int[n];
        packer.decompress(out);
        boolean equal = Arrays.equals(input, out);
        System.out.println("Round-trip equals input: " + equal);

        // If expected provided, compare against expected
        if (expected != null) {
            if (expected.length != n) {
                System.out.println("Expected length (" + expected.length + ") != n (" + n + ")");
            }
            int m = Math.min(expected.length, n);
            int mismatches = 0;
            for (int i = 0; i < m; i++) {
                int got = packer.get(i);
                if (got != expected[i]) {
                    System.out.println("Mismatch at i=" + i + ": expected=" + expected[i] + ", got=" + got);
                    mismatches++;
                }
            }
            if (mismatches == 0) System.out.println("All expected values matched.");
        }

        // Always show a few get(i) samples
        System.out.print("get[0..min(9,n-1)]: ");
        int limit = Math.min(10, n);
        int[] head = new int[limit];
        for (int i = 0; i < limit; i++) head[i] = packer.get(i);
        System.out.println(Arrays.toString(head));

        // Dump internals for crossing-overflow (flag/payload, mainWords, overflow)
        if (dump && packer instanceof BitPackingCrossingOverflow) {
            dumpCrossingOverflowInternals((BitPackingCrossingOverflow) packer);
        }
    }

    // ---------------- Subcommands ----------------
    private static void cmdCompress(String[] args) {
        PackingMode pm = parseMode(getArgValue(args, "--mode", "crossing"));
        OverflowMode om = parseOverflow(getArgValue(args, "--overflow", "with-overflow"));
        boolean signed = Boolean.parseBoolean(getArgValue(args, "--signed", "false"));
        String inPath = getArgValue(args, "--in", null);
        String outPath = getArgValue(args, "--out", null);
        if (inPath == null || outPath == null) throw new IllegalArgumentException("compress requires --in and --out");
        try {
            int[] input = com.daniel.bitpacking.util.Codec.readRawIntsLE(java.nio.file.Path.of(inPath));
            BitPacking packer = BitPackingFactory.create(pm, om);
            if (packer instanceof com.daniel.bitpacking.api.SignedAware) {
                ((com.daniel.bitpacking.api.SignedAware) packer).setSigned(signed);
            }
            packer.compress(input);
            com.daniel.bitpacking.util.Codec.writeBp(java.nio.file.Path.of(outPath), pm, om, packer);
            System.out.println("Wrote .bp: " + outPath + " (n=" + packer.length() + ", k=" + packer.bitWidth() + ")");
        } catch (UnsupportedOperationException uoe) {
            System.err.println("Selected implementation is not available yet: " + uoe.getMessage());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void cmdGet(String[] args) {
        String inPath = getArgValue(args, "--in", null);
        String idxStr = getArgValue(args, "--index", null);
        if (inPath == null || idxStr == null) throw new IllegalArgumentException("get requires --in and --index");
        int index = Integer.parseInt(idxStr);
        try {
            com.daniel.bitpacking.util.Codec.Bp bp = com.daniel.bitpacking.util.Codec.readBp(java.nio.file.Path.of(inPath));
            int v = com.daniel.bitpacking.util.Codec.get(bp, index);
            System.out.println(v);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void cmdDecompress(String[] args) {
        String inPath = getArgValue(args, "--in", null);
        String outPath = getArgValue(args, "--out", null);
        if (inPath == null || outPath == null) throw new IllegalArgumentException("decompress requires --in and --out");
        try {
            com.daniel.bitpacking.util.Codec.Bp bp = com.daniel.bitpacking.util.Codec.readBp(java.nio.file.Path.of(inPath));
            com.daniel.bitpacking.util.Codec.decompressToFile(bp, java.nio.file.Path.of(outPath));
            System.out.println("Wrote raw ints: " + outPath + " (n=" + bp.n + ")");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void dumpCrossingOverflowInternals(BitPackingCrossingOverflow p) {
        try {
            Field fk = p.getClass().getDeclaredField("k"); fk.setAccessible(true);
            Field fn = p.getClass().getDeclaredField("n"); fn.setAccessible(true);
            Field fs = p.getClass().getDeclaredField("s"); fs.setAccessible(true);
            Field fo = p.getClass().getDeclaredField("o"); fo.setAccessible(true);
            Field fMain = p.getClass().getDeclaredField("mainWords"); fMain.setAccessible(true);
            Field fOv = p.getClass().getDeclaredField("overflow"); fOv.setAccessible(true);

            int k = (int) fk.get(p);
            int n = (int) fn.get(p);
            int s = (int) fs.get(p);
            int o = (int) fo.get(p);
            int[] main = (int[]) fMain.get(p);
            int[] ov = (int[]) fOv.get(p);

            System.out.println("-- Crossing+Overflow internals --");
            System.out.println("n=" + n + ", s=" + s + ", o=" + o + ", k=" + k);
            System.out.println("mainWords (" + main.length + "):");
            for (int i = 0; i < main.length; i++) {
                System.out.printf("  W[%d] = 0x%08X (%d)\n", i, main[i], main[i]);
            }
            System.out.println("overflow (" + ov.length + "): " + Arrays.toString(ov));

            // Decode and print slots as flag-payload for first n entries
            System.out.println("slots (flag-payload):");
            for (int i = 0; i < n; i++) {
                int slot = readSlot(main, k, i);
                int flag = OverflowLayout.flagFromSlot(slot);
                int payload = OverflowLayout.payloadFromSlot(slot);
                System.out.println("  i=" + i + ": " + flag + "-" + payload);
            }
        } catch (ReflectiveOperationException e) {
            System.err.println("Reflection failed: " + e);
        }
    }

    private static int readSlot(int[] mainWords, int k, int index) {
        int off = index * k;
        int w = off >>> 5;
        int in = off & 31;
        if (k == 0) return 0;
        if (in + k <= 32) {
            return (mainWords[w] >>> in) & BitOps.mask(k);
        } else {
            int lowBits = 32 - in;
            int low = (mainWords[w] >>> in) & BitOps.mask(lowBits);
            int high = mainWords[w + 1] & BitOps.mask(k - lowBits);
            return low | (high << lowBits);
        }
    }

    private static boolean hasArg(String[] args, String name) {
        for (String a : args) if (name.equals(a)) return true;
        return false;
    }

    private static String getArgValue(String[] args, String name, String def) {
        for (int i = 0; i < args.length - 1; i++) {
            if (name.equals(args[i])) return args[i + 1];
            if (args[i].startsWith(name + "=")) return args[i].substring(name.length() + 1);
        }
        // also check last for name=value
        if (args.length > 0 && args[args.length - 1].startsWith(name + "=")) {
            return args[args.length - 1].substring(name.length() + 1);
        }
        return def;
    }

    private static PackingMode parseMode(String s) {
        String v = s.trim().toLowerCase();
        if ("crossing".equals(v)) return PackingMode.CROSSING;
        if ("non-crossing".equals(v) || "non_crossing".equals(v) || "noncrossing".equals(v)) return PackingMode.NON_CROSSING;
        throw new IllegalArgumentException("Invalid --mode: " + s);
    }

    private static OverflowMode parseOverflow(String s) {
        String v = s.trim().toLowerCase();
        if ("none".equals(v)) return OverflowMode.NONE;
        if ("with-overflow".equals(v) || "with_overflow".equals(v) || "withoverflow".equals(v)) return OverflowMode.WITH_OVERFLOW;
        throw new IllegalArgumentException("Invalid --overflow: " + s);
    }

    private static int[] parseIntList(String s, boolean signed) {
        String[] parts = s.split(",");
        int[] arr = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String t = parts[i].trim();
            if (t.isEmpty()) throw new IllegalArgumentException("Empty value at position " + i);
            arr[i] = signed ? Integer.parseInt(t) : Integer.parseUnsignedInt(t);
        }
        return arr;
    }

    private static void printHelp() {
        System.out.println("bitpacking - bit-packing compression of int arrays with O(1) random access");
        System.out.println("Usage: java -jar bitpacking.jar <command> [options]");
        System.out.println("Commands:");
        System.out.println("  compress   --mode <crossing|non-crossing> --overflow <none|with-overflow> --in INPUT.bin --out OUT.bp");
        System.out.println("  get        --in OUT.bp --index I");
        System.out.println("  decompress --in OUT.bp --out OUTPUT.bin");
    System.out.println("  bench      --n N --dist <uniform8|zipf|full32|blocks> --mode <crossing|noncrossing> --overflow <none|with> --iters I --warmups W --seed S [--csv out.csv]");
        System.out.println("Options:");
        System.out.println("  --help                         Show this help and exit");
        System.out.println("  --mode <crossing|non-crossing> Packing mode (default: crossing)");
        System.out.println("  --overflow <none|with-overflow>Overflow (default: with-overflow)");
    System.out.println("  --signed <true|false>            Treat inputs as signed (ZigZag) (default: false)");
        System.out.println("  --input <a,b,c,...>            Comma-separated unsigned integers");
        System.out.println("  --expected <a,b,c,...>         Optional: compare get(i) to this list");
        System.out.println("  --dump                         Dump internal layout (for crossing+overflow)");
        System.out.println();
        System.out.println("Examples:");
        System.out.println("  java -jar bitpacking.jar compress --mode crossing --overflow with-overflow --in in.bin --out out.bp");
        System.out.println("  java -jar bitpacking.jar get --in out.bp --index 3");
        System.out.println("  java -jar bitpacking.jar decompress --in out.bp --out out.bin");
        System.out.println("  java -jar bitpacking.jar --mode crossing --overflow with-overflow --input 1,2,3,1024,4,5,2048 --dump");
        System.out.println("  java -jar bitpacking.jar --mode non-crossing --overflow none --input 10,20,30,40");
    }
}

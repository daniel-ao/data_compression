package com.daniel.bitpacking.cli;

import com.daniel.bitpacking.api.BitPacking;
import com.daniel.bitpacking.api.SignedAware;
import com.daniel.bitpacking.core.BitPackingCrossingOverflow;
import com.daniel.bitpacking.factory.BitPackingFactory;
import com.daniel.bitpacking.factory.BitPackingFactory.OverflowMode;
import com.daniel.bitpacking.factory.BitPackingFactory.PackingMode;
import com.daniel.bitpacking.util.BitOps;
import com.daniel.bitpacking.util.OverflowLayout;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Locale;
import java.util.Scanner;

/**
 * Interactive console UI to try bit-packing quickly without remembering flags.
 * This does NOT replace the CLI; it's just a helper for demo/testing.
 */
public final class MainUI {
    private MainUI() {}

    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);
        System.out.println("bitpacking interactive demo");
        System.out.println("Type Ctrl+C to exit at any time.\n");
        while (true) {
            try {
                int choice = askTopMenu(sc);
                switch (choice) {
                    case 1: // Array demo
                        runArrayDemo(sc);
                        break;
                    case 2: // File: compress
                        runFileCompress(sc);
                        break;
                    case 3: // File: get
                        runFileGet(sc);
                        break;
                    case 4: // File: decompress
                        runFileDecompress(sc);
                        break;
                    case 5:
                        System.out.println("Bye.");
                        return;
                }
                System.out.println();
            } catch (Exception e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    private static int askTopMenu(Scanner sc) {
        while (true) {
            System.out.println("Choose an action:");
            System.out.println("  1) Demo arrays (choose mode/overflow/signed, enter CSV)");
            System.out.println("  2) File: compress (.bin → .bp)");
            System.out.println("  3) File: get (read one value from .bp)");
            System.out.println("  4) File: decompress (.bp → .bin)");
            System.out.println("  5) Exit");
            System.out.print("> ");
            String s = sc.nextLine().trim();
            if (s.matches("[1-5]")) return Integer.parseInt(s);
            System.out.println("Invalid selection.\n");
        }
    }

    private static void runArrayDemo(Scanner sc) {
        PackingMode pm = askMode(sc);
        OverflowMode om = askOverflow(sc);
        boolean signed = askSigned(sc);
        int[] input = askInput(sc, signed);
        boolean dump = (pm == PackingMode.CROSSING && om == OverflowMode.WITH_OVERFLOW) && askDump(sc);

        BitPacking packer = BitPackingFactory.create(pm, om);
        if (packer instanceof SignedAware) ((SignedAware) packer).setSigned(signed);

        System.out.println("\nCompressing...\n");
        try {
            packer.compress(input);
        } catch (UnsupportedOperationException uoe) {
            System.out.println("Operation not supported by selected implementation: " + uoe.getMessage());
            return;
        }

        int n = packer.length();
        int k = packer.bitWidth();
        System.out.println("Mode: " + pm + ", Overflow: " + om + ", signed=" + signed);
        System.out.println("Input (n=" + input.length + "): " + Arrays.toString(input));
        System.out.println("bitWidth k=" + k);

        int[] out = new int[n];
        packer.decompress(out);
        boolean equal = Arrays.equals(input, out);
        System.out.println("Round-trip equals input: " + equal);

        int limit = Math.min(10, n);
        int[] head = new int[limit];
        for (int i = 0; i < limit; i++) head[i] = packer.get(i);
        System.out.println("get[0..min(9,n-1)]: " + Arrays.toString(head));

        if (dump && packer instanceof BitPackingCrossingOverflow) {
            dumpCrossingOverflowInternals((BitPackingCrossingOverflow) packer);
        }
    }

    private static void runFileCompress(Scanner sc) {
        PackingMode pm = askMode(sc);
        OverflowMode om = askOverflow(sc);
        boolean signed = askSigned(sc);
        String inPath = askPath(sc, "Input raw ints .bin (little-endian)");
        String outPath = askPath(sc, "Output .bp path");
        try {
            int[] input = com.daniel.bitpacking.util.Codec.readRawIntsLE(java.nio.file.Path.of(inPath));
            BitPacking packer = BitPackingFactory.create(pm, om);
            if (packer instanceof SignedAware) ((SignedAware) packer).setSigned(signed);
            packer.compress(input);
            com.daniel.bitpacking.util.Codec.writeBp(java.nio.file.Path.of(outPath), pm, om, packer);
            System.out.println("Wrote .bp: " + outPath + " (n=" + packer.length() + ", k=" + packer.bitWidth() + ")");
        } catch (UnsupportedOperationException uoe) {
            System.out.println("Operation not supported by selected implementation: " + uoe.getMessage());
        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
        }
    }

    private static void runFileGet(Scanner sc) {
        String inPath = askPath(sc, ".bp file path");
        int index = askInt(sc, "Index to read");
        try {
            com.daniel.bitpacking.util.Codec.Bp bp = com.daniel.bitpacking.util.Codec.readBp(java.nio.file.Path.of(inPath));
            int v = com.daniel.bitpacking.util.Codec.get(bp, index);
            System.out.println("Value[" + index + "] = " + v);
        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
        }
    }

    private static void runFileDecompress(Scanner sc) {
        String inPath = askPath(sc, ".bp file path");
        String outPath = askPath(sc, "Output raw ints .bin path");
        try {
            com.daniel.bitpacking.util.Codec.Bp bp = com.daniel.bitpacking.util.Codec.readBp(java.nio.file.Path.of(inPath));
            com.daniel.bitpacking.util.Codec.decompressToFile(bp, java.nio.file.Path.of(outPath));
            System.out.println("Wrote raw ints: " + outPath + " (n=" + bp.n + ")");
        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
        }
    }

    private static String askPath(Scanner sc, String prompt) {
        System.out.println(prompt + ":");
        System.out.print("> ");
        String s = sc.nextLine().trim();
        if (s.isEmpty()) throw new IllegalArgumentException("Path cannot be empty");
        return s;
    }

    private static int askInt(Scanner sc, String prompt) {
        while (true) {
            System.out.println(prompt + ":");
            System.out.print("> ");
            String s = sc.nextLine().trim();
            try {
                return Integer.parseInt(s);
            } catch (NumberFormatException nfe) {
                System.out.println("Not an integer.\n");
            }
        }
    }

    private static PackingMode askMode(Scanner sc) {
        while (true) {
            System.out.println("Choose mode: 1) crossing  2) non-crossing");
            System.out.print("> ");
            String s = sc.nextLine().trim();
            if ("1".equals(s)) return PackingMode.CROSSING;
            if ("2".equals(s)) return PackingMode.NON_CROSSING;
            System.out.println("Invalid selection.\n");
        }
    }

    private static OverflowMode askOverflow(Scanner sc) {
        while (true) {
            System.out.println("Overflow: 1) with-overflow  2) none");
            System.out.print("> ");
            String s = sc.nextLine().trim();
            if ("1".equals(s)) return OverflowMode.WITH_OVERFLOW;
            if ("2".equals(s)) return OverflowMode.NONE;
            System.out.println("Invalid selection.\n");
        }
    }

    private static boolean askSigned(Scanner sc) {
        while (true) {
            System.out.println("Treat inputs as signed (ZigZag)? 1) yes  2) no");
            System.out.print("> ");
            String s = sc.nextLine().trim();
            if ("1".equals(s)) return true;
            if ("2".equals(s)) return false;
            System.out.println("Invalid selection.\n");
        }
    }

    private static boolean askDump(Scanner sc) {
        while (true) {
            System.out.println("Dump internals (slots/mainWords/overflow)? 1) yes  2) no");
            System.out.print("> ");
            String s = sc.nextLine().trim();
            if ("1".equals(s)) return true;
            if ("2".equals(s)) return false;
            System.out.println("Invalid selection.\n");
        }
    }

    private static int[] askInput(Scanner sc, boolean signed) {
        System.out.println("Enter comma-separated integers (e.g., 1,2,3,1024,4,5,2048)");
        if (signed) System.out.println("Signed mode enabled: negatives allowed.");
        System.out.print("> ");
        String line = sc.nextLine().trim();
        if (line.isEmpty()) throw new IllegalArgumentException("Input cannot be empty");
        String[] parts = line.split(",");
        int[] a = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String t = parts[i].trim();
            if (t.isEmpty()) throw new IllegalArgumentException("Empty token at position " + i);
            a[i] = signed ? Integer.parseInt(t) : Integer.parseUnsignedInt(t);
        }
        return a;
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
            System.out.println("mainWords (" + main.length + "): ");
            for (int i = 0; i < main.length; i++) {
                System.out.printf(Locale.ROOT, "  W[%d] = 0x%08X (%d)%n", i, main[i], main[i]);
            }
            System.out.println("overflow (" + ov.length + "): " + Arrays.toString(ov));
            System.out.println("slots (flag-payload):");
            for (int i = 0; i < n; i++) {
                int slot = readSlot(main, k, i);
                int flag = OverflowLayout.flagFromSlot(slot);
                int payload = OverflowLayout.payloadFromSlot(slot);
                System.out.println("  i=" + i + ": " + flag + "-" + payload);
            }
        } catch (ReflectiveOperationException e) {
            System.out.println("Reflection failed: " + e);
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
}

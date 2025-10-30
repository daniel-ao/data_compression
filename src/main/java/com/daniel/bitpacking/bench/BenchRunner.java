package com.daniel.bitpacking.bench;

import com.daniel.bitpacking.api.BitPacking;
import com.daniel.bitpacking.factory.BitPackingFactory;
import com.daniel.bitpacking.factory.BitPackingFactory.OverflowMode;
import com.daniel.bitpacking.factory.BitPackingFactory.PackingMode;
import com.daniel.bitpacking.util.Codec;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Random;

/**
 * Benchmark harness.
 * CLI:
 *   bench --n N --dist [uniform8|zipf|full32|blocks]
 *         --mode [crossing|noncrossing]
 *         --overflow [none|with]
 *         --iters 5 --warmups 3 --seed 42
 *         [--csv out.csv]
 */
public final class BenchRunner {
    private BenchRunner() {}

    public static void main(String[] args) { run(args); }

    public static void run(String[] args) {
        // Defaults
        int n = parseInt(getArgValue(args, "--n", "1000000"));
        String dist = getArgValue(args, "--dist", "uniform8");
        PackingMode pm = parseMode(getArgValue(args, "--mode", "crossing"));
        OverflowMode om = parseOverflow(getArgValue(args, "--overflow", "with"));
        int iters = Math.max(1, parseInt(getArgValue(args, "--iters", "5")));
        int warmups = Math.max(0, parseInt(getArgValue(args, "--warmups", "3")));
        long seed = parseLong(getArgValue(args, "--seed", "42"));
        String csv = getArgValue(args, "--csv", null);

        System.out.println("-- bench config --");
        System.out.println("n=" + n + ", dist=" + dist + ", mode=" + pm + ", overflow=" + om);
        System.out.println("iters=" + iters + ", warmups=" + warmups + ", seed=" + seed);

        // Generate input
        int[] data = generate(dist, n, seed);
        double rawBytes = n * 4.0;
        double rawBits = rawBytes * 8.0;

        // Warmups
        for (int w = 0; w < warmups; w++) {
            BitPacking packer = BitPackingFactory.create(pm, om);
            tryCompressDecompress(packer, data, new Random(seed + w), false);
        }

        long compSum = 0L, decompSum = 0L, getSum = 0L;
        long getOps = 100_000L;
        long checksum = 0L; // to prevent dead-code elimination
        long cmpSizeBytes = -1L; // set on first measured iteration using serializer

        for (int it = 0; it < iters; it++) {
            BitPacking packer = BitPackingFactory.create(pm, om);
            // compress
            long t0 = System.nanoTime();
            packer.compress(data);
            long t1 = System.nanoTime();
            compSum += (t1 - t0);

            // compressed size via serializer (.bp file)
            if (cmpSizeBytes < 0) {
                try {
                    Path tmp = Files.createTempFile("bench", ".bp");
                    Codec.writeBp(tmp, pm, om, packer);
                    cmpSizeBytes = Files.size(tmp);
                    Files.deleteIfExists(tmp);
                } catch (IOException e) {
                    throw new RuntimeException("Failed to serialize .bp for size", e);
                }
            }

            // decompress
            int[] out = new int[n];
            long t2 = System.nanoTime();
            packer.decompress(out);
            long t3 = System.nanoTime();
            decompSum += (t3 - t2);
            for (int v : out) checksum += (v & 0xFFFFFFFFL);

            // random get benchmark
            Random rnd = new Random(seed + 1234 + it);
            long t4 = System.nanoTime();
            for (long q = 0; q < getOps; q++) {
                int idx = rnd.nextInt(n);
                checksum += (packer.get(idx) & 0xFFFFFFFFL);
            }
            long t5 = System.nanoTime();
            getSum += (t5 - t4);
        }

        double compAvgNs = compSum / (double) iters;
        double decompAvgNs = decompSum / (double) iters;
        double getAvgNs = getSum / (double) (iters * 1.0 * getOps);

        double compSec = compAvgNs * 1e-9;
        double decompSec = decompAvgNs * 1e-9;
        double totalSec = compSec + decompSec;
        double cmpBits = (cmpSizeBytes < 0 ? rawBits : (cmpSizeBytes * 8.0));

        double compMiBs = (rawBytes / (1024.0 * 1024.0)) / compSec;
        double decompMiBs = (rawBytes / (1024.0 * 1024.0)) / decompSec;
        Double breakEvenBitsPerSec = null;
        if (totalSec > 0) {
            breakEvenBitsPerSec = (rawBits - cmpBits) / totalSec;
        }

        // Print results
        System.out.println("-- results --");
        System.out.printf(Locale.ROOT, "raw size: %.2f MiB (%.0f bits)\n", rawBytes / (1024.0 * 1024.0), rawBits);
        if (cmpSizeBytes >= 0) {
            System.out.printf(Locale.ROOT, "compressed: %.2f MiB (%.0f bits), ratio=%.3f\n",
                    cmpSizeBytes / (1024.0 * 1024.0), cmpBits, (cmpSizeBytes / rawBytes));
        } else {
            System.out.println("compressed: N/A");
        }
        System.out.printf(Locale.ROOT, "compress: %.3f ms, throughput: %.2f MiB/s\n", compAvgNs / 1e6, compMiBs);
        System.out.printf(Locale.ROOT, "decompress: %.3f ms, throughput: %.2f MiB/s\n", decompAvgNs / 1e6, decompMiBs);
        System.out.printf(Locale.ROOT, "random get: avg %.3f ns/op (%d ops)\n", getAvgNs, getOps);
        if (breakEvenBitsPerSec == null) {
            System.out.println("break-even bandwidth B*: N/A");
        } else {
            System.out.printf(Locale.ROOT, "break-even bandwidth B*: %.2f Mbit/s\n", breakEvenBitsPerSec / 1e6);
        }
        // Sink checksum so JIT can't optimize away loops
        if (checksum == 42) System.out.println("checksum: " + checksum);

        // CSV output
        if (csv != null && !csv.isBlank()) {
            try {
                boolean exists = Files.exists(Path.of(csv));
                try (PrintWriter pw = new PrintWriter(Files.newBufferedWriter(Path.of(csv), exists ? java.nio.file.StandardOpenOption.APPEND : java.nio.file.StandardOpenOption.CREATE))) {
                    if (!exists) {
                        pw.println("timestamp,n,dist,mode,overflow,iters,warmups,seed,comp_ns,decomp_ns,get_ns,raw_bits,cmp_bits,comp_mibs,decomp_mibs,break_even_bits_per_s");
                    }
                    String ts = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
                    pw.printf(Locale.ROOT,
                            "%s,%d,%s,%s,%s,%d,%d,%d,%.0f,%.0f,%.6f,%.0f,%.0f,%.6f,%.6f,%.6f%n",
                            ts, n, dist, pm, om, iters, warmups, seed,
                            compAvgNs, decompAvgNs, getAvgNs,
                            rawBits, cmpBits,
                            compMiBs, decompMiBs,
                            breakEvenBitsPerSec == null ? Double.NaN : breakEvenBitsPerSec);
                }
                System.out.println("Wrote CSV: " + csv);
            } catch (IOException e) {
                throw new RuntimeException("Failed to write CSV", e);
            }
        }
    }

    private static int[] generate(String dist, int n, long seed) {
        Random rnd = new Random(seed);
        int[] a = new int[n];
        switch (dist.toLowerCase(Locale.ROOT)) {
            case "uniform8":
                for (int i = 0; i < n; i++) a[i] = rnd.nextInt(256);
                return a;
            case "zipf":
                for (int i = 0; i < n; i++) {
                    int k = 0;
                    while (k < 20 && rnd.nextBoolean()) k++; // geometric-like tail
                    int bound = 1 << Math.min(20, k + 1);
                    a[i] = rnd.nextInt(bound);
                }
                return a;
            case "full32":
                for (int i = 0; i < n; i++) a[i] = rnd.nextInt() & 0x7FFFFFFF;
                return a;
            case "blocks":
                int block = 1024;
                for (int base = 0; base < n; base += block) {
                    int b = rnd.nextInt(1 << 20); // base value
                    int len = Math.min(block, n - base);
                    for (int i = 0; i < len; i++) {
                        a[base + i] = b + rnd.nextInt(64); // small local variation
                    }
                }
                return a;
            default:
                throw new IllegalArgumentException("Unknown --dist: " + dist);
        }
    }

    // -------------- arg helpers (simple) --------------
    /*private static boolean hasArg(String[] args, String name) {
        for (String a : args) if (name.equals(a)) return true; return false;
    }*/
    private static String getArgValue(String[] args, String name, String def) {
        for (int i = 0; i < args.length - 1; i++) {
            if (name.equals(args[i])) return args[i + 1];
            if (args[i].startsWith(name + "=")) return args[i].substring(name.length() + 1);
        }
        if (args.length > 0 && args[args.length - 1].startsWith(name + "=")) return args[args.length - 1].substring(name.length() + 1);
        return def;
    }
    private static int parseInt(String s) { return Integer.parseInt(s.trim()); }
    private static long parseLong(String s) { return Long.parseLong(s.trim()); }

    private static PackingMode parseMode(String s) {
        String v = s.trim().toLowerCase(Locale.ROOT);
        if ("crossing".equals(v)) return PackingMode.CROSSING;
        if ("non-crossing".equals(v) || "noncrossing".equals(v) || "non_crossing".equals(v)) return PackingMode.NON_CROSSING;
        throw new IllegalArgumentException("Invalid --mode: " + s);
    }
    private static OverflowMode parseOverflow(String s) {
        String v = s.trim().toLowerCase(Locale.ROOT);
        if ("none".equals(v)) return OverflowMode.NONE;
        if ("with".equals(v) || "with-overflow".equals(v) || "with_overflow".equals(v) || "withoverflow".equals(v)) return OverflowMode.WITH_OVERFLOW;
        throw new IllegalArgumentException("Invalid --overflow: " + s);
    }

    private static void tryCompressDecompress(BitPacking packer, int[] data, Random rnd, boolean sink) {
        try {
            packer.compress(data);
            int[] out = new int[data.length];
            packer.decompress(out);
            long s = 0; for (int v : out) s += (v & 0xFFFFFFFFL);
            if (sink && s == rnd.nextLong()) System.out.println(".");
        } catch (UnsupportedOperationException ignore) {
            // ignore warmup failures for unsupported combinations
        }
    }
}

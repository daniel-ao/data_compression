package com.daniel.bitpacking.util;

public final class BitOps {
    private BitOps() {}

    // x >= 1
    public static int ceilLog2(int x) {
        if (x < 1) {
            throw new IllegalArgumentException("x must be >= 1");
        }
        if (x == 1) return 0;
        return 32 - Integer.numberOfLeadingZeros(x - 1);
    }

    public static int ceilDiv(int a, int b) {
        if (b <= 0) {
            throw new IllegalArgumentException("b must be > 0");
        }
        return (a + b - 1) / b;
    }

    public static int mask(int k) {
        if (k < 0 || k > 32) {
            throw new IllegalArgumentException("k must be in [0, 32]");
        }
        if (k == 32) return 0xFFFFFFFF;
        if (k == 0) return 0;
        return (1 << k) - 1;
    }
}

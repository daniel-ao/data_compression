package com.daniel.bitpacking.util;

/** Utilities for ZigZag encoding of signed integers to unsigned form and back. */
public final class Signed {
    private Signed() {}

    // Map signed int to unsigned int using ZigZag
    public static int toZigZag(int x) {
        return (x << 1) ^ (x >> 31);
    }

    // Map unsigned int (as encoded) back to signed int using ZigZag
    public static int fromZigZag(int u) {
        return (u >>> 1) ^ -(u & 1);
    }
}

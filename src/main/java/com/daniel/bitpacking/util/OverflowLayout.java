package com.daniel.bitpacking.util;

/**
 * Shared overflow layout helpers.
 * Convention: LSB (bit 0) is the flag.
 * Each slot encodes: slot = (payload << 1) | flag, where
 *  - flag = 0 => small value (payload = value)
 *  - flag = 1 => overflow index (payload = idx)
 * Slot width k = 1 + max(s, o), where s is small-value bits and o is overflow-index bits.
 */
public final class OverflowLayout {
    private OverflowLayout() {}

    /**
     * Given cutoff T, returns s such that T = 2^s - 1.
     * If cutoff is not of the exact form 2^s - 1, this returns s = ceilLog2(cutoff + 1),
     * so that 2^s - 1 >= cutoff.
     */
    public static int calcSForCutoff(int cutoff) {
        if (cutoff < 0) throw new IllegalArgumentException("cutoff must be >= 0");
        // cutoff = 2^s - 1 => s = ceilLog2(cutoff + 1)
        return BitOps.ceilLog2(cutoff + 1);
    }

    /**
     * Extracts payload from a slot: payload = slot >>> 1.
     */
    public static int payloadFromSlot(int slot) {
        return slot >>> 1;
    }

    /**
     * Extracts flag from a slot: flag = slot & 1.
     */
    public static int flagFromSlot(int slot) {
        return slot & 1;
    }
}

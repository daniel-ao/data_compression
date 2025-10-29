package com.daniel.bitpacking.api;

public interface BitPacking {
    void compress(int[] input);      // store compressed state internally
    void decompress(int[] output);   // fill output with original values
    int get(int i);                  // O(1) random access
    int length();                    // number of original ints
    int bitWidth();                  // k used in main packing (no-overflow or main area)
}

package com.daniel.bitpacking.api;

/** Marker for packers that can encode/decode using ZigZag for signed integers. */
public interface SignedAware {
    void setSigned(boolean signed);
}

package com.daniel.bitpacking;

import com.daniel.bitpacking.cli.Main;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;

import static org.junit.jupiter.api.Assertions.assertTrue;

public class CliIntegrationTest {
    private PrintStream origOut;
    private PrintStream origErr;
    private ByteArrayOutputStream out;
    private ByteArrayOutputStream err;

    @BeforeEach
    void setup() {
        origOut = System.out;
        origErr = System.err;
        out = new ByteArrayOutputStream();
        err = new ByteArrayOutputStream();
        System.setOut(new PrintStream(out));
        System.setErr(new PrintStream(err));
    }

    @AfterEach
    void teardown() {
        System.setOut(origOut);
        System.setErr(origErr);
    }

    @Test
    void crossingOverflowExampleDump() {
        String[] args = new String[] {
                "--mode", "crossing",
                "--overflow", "with-overflow",
                "--input", "1,2,3,1024,4,5,2048",
                "--dump"
        };
        Main.main(args);
        String s = out.toString();
        assertTrue(s.contains("Mode: CROSSING, Overflow: WITH_OVERFLOW"));
        assertTrue(s.contains("Round-trip equals input: true"));
        assertTrue(s.contains("slots (flag-payload):"));
        // Spot-check a slot
        assertTrue(s.contains("i=3: 1-0"));
    }

    @Test
    void nonCrossingNoOverflowRoundTrip() {
        String[] args = new String[] {
                "--mode", "non-crossing",
                "--overflow", "none",
                "--input", "10,20,30,40"
        };
        Main.main(args);
        String s = out.toString();
        assertTrue(s.contains("Mode: NON_CROSSING, Overflow: NONE"));
        assertTrue(s.contains("Round-trip equals input: true"));
    }
}

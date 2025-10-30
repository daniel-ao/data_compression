# bitpacking

Bit-packing compression of integer arrays with O(1) random access.

## Requirements

- Java 21 (OpenJDK 21 or newer LTS)
- Maven 3.8+ (3.9+ recommended)

You can verify your environment with:

```
mvn -v
```

## Build and test

Run the full test suite:

```
mvn test
```

Show detailed failures and print `System.out` from tests in the console:

```
mvn -DtrimStackTrace=false -DredirectTestOutputToFile=false test
```

Run a specific test/class or method:

```
mvn -Dtest=CrossingOverflowPackerTest test
mvn -Dtest=CrossingOverflowPackerTest#exampleSlotsAndRoundTrip test
```

Text and XML test reports are under `target/surefire-reports/`.

### Test strategy: unit vs CLI

- Unit tests cover core logic precisely (bit math, crossing/non-crossing packers, overflow layout). They run on `mvn test`.
- A small CLI integration test invokes `Main.main(...)` with sample args and asserts key lines (mode, round-trip, slots). This ensures the demo/UX doesn’t regress.
- We keep the CLI test minimal to avoid duplicating unit test coverage. Deep checks live in unit tests.

Going forward: after each task we update the code, unit tests, CLI (if relevant), and the report. This keeps the user-facing demo and the automated checks in sync.

## CLI: try your own values

A simple CLI lets you try custom arrays and see round-trip results and internals.

Build the JAR and run:

```
mvn -q -DskipTests package
java -jar target/bitpacking-*.jar --help
```

Options:

- `--mode <crossing|non-crossing>` (default: `crossing`)
- `--overflow <none|with-overflow>` (default: `with-overflow`)
- `--input <a,b,c,...>` comma-separated unsigned integers (required)
- `--expected <a,b,c,...>` optional expected outputs for comparison
- `--dump` print internals (for crossing+overflow: slots, mainWords, overflow)

Examples:

```
# Crossing + Overflow with example sequence (and internals)
java -jar target/bitpacking-*.jar \
	--mode crossing --overflow with-overflow \
	--input 1,2,3,1024,4,5,2048 --dump

# Non-crossing without overflow
java -jar target/bitpacking-*.jar \
	--mode non-crossing --overflow none \
	--input 10,20,30,40

# Compare against an expected list (prints mismatches if any)
java -jar target/bitpacking-*.jar \
	--mode crossing --overflow with-overflow \
	--input 1,2,3,1024,4,5,2048 \
	--expected 1,2,3,1024,4,5,2048
```

Notes:
- If you select `--mode non-crossing --overflow with-overflow`, that variant is not implemented yet; the CLI will inform you.
- Negative values are not supported yet (ZigZag to be added in a later task).

## .bp on-disk format and CLI commands

We also support a simple binary on-disk format (`.bp`) and subcommands for file I/O.

### File format (.bp)

All fields are 32-bit little-endian integers, in order:

- magic = `BP01` (0x31305042), version = 1
- mode (0=crossing, 1=non-crossing)
- overflow (0/1)
- signed (0/1)
- n (number of values)
- k (main slot width)
- s, o (only meaningful when overflow=1; else 0)
- perWord (only for non-crossing; else 0)
- overflowCount
- mainLen (length of main words array)
- main words…
- overflow words… (present if overflowCount>0)

### Commands

- Compress raw little-endian ints to `.bp`:

```
java -jar target/bitpacking-*.jar compress \
	--mode crossing --overflow with-overflow \
	--in input.bin --out data.bp
```

- Get a single value by index from `.bp`:

```
java -jar target/bitpacking-*.jar get --in data.bp --index 3
```

- Decompress `.bp` back to raw little-endian ints (`.bin`):

```
java -jar target/bitpacking-*.jar decompress --in data.bp --out output.bin
```

Implementation lives in `util/Codec.java` (read/write `.bp`, read/write raw `.bin`, `get`, and full decompress). The CLI subcommands are in `cli/Main.java`.

### Signed integers (ZigZag)

You can treat inputs as signed ints and encode them via ZigZag for better packing of small negatives.

- Enable with `--signed true` in demo and `compress`. The `signed` bit is stored in the `.bp` header; `get` and `decompress` will decode automatically.
- ZigZag mapping: `toZigZag(x) = (x << 1) ^ (x >> 31)`, `fromZigZag(u) = (u >>> 1) ^ -(u & 1)`.

Examples:

```
# Demo with signed data (Crossing + Overflow)
java -jar target/bitpacking-*.jar \
	--mode crossing --overflow with-overflow --signed true \
	--input -5,-1,0,1,2,1000000000,-2000000000

# File I/O with signed data
java -jar target/bitpacking-*.jar compress \
	--mode crossing --overflow with-overflow --signed true \
	--in signed.bin --out signed.bp
java -jar target/bitpacking-*.jar get --in signed.bp --index 0
java -jar target/bitpacking-*.jar decompress --in signed.bp --out roundtrip.bin
```

Note: When specifying options, choose a single value per option; don’t paste documentation placeholders like `uniform8|zipf` or bracketed `[--csv ...]` directly into bash.

## Benchmarks (Task 10)

A built-in benchmark harness measures compression, decompression, and random get performance, and computes a break-even bandwidth.

Run via CLI:

```
java -jar target/bitpacking-*.jar bench \
	--n 1000000 \
	--dist uniform8|zipf|full32|blocks \
	--mode crossing|noncrossing \
	--overflow none|with \
	--iters 5 --warmups 3 --seed 42 \
	[--csv results.csv]
```

What it reports:

- C (compression time), D (decompression time), and random `get` latency (avg ns/op over 1e5 ops)
- Throughput for compression/decompression in MiB/s, using raw size S_raw = 32·n bits
- Compressed size S_cmp from the actual `.bp` serializer
- Break-even bandwidth B* in bits/s: `B* = (S_raw - S_cmp) / (C + D)`; if `C + D == 0`, prints N/A

Distributions:

- `uniform8`: values in 0..255
- `zipf`: small values are prevalent with rare spikes up to about 2^20
- `full32`: random non-negative 31-bit integers
- `blocks`: repeated blocks with small local variation

Example:

```
java -jar target/bitpacking-*.jar bench \
	--n 100000 --dist uniform8 --mode crossing --overflow with \
	--iters 1 --warmups 0 --seed 1 --csv bench_sanity.csv
```

This prints sizes, throughput, latencies, and writes a CSV row if `--csv` is provided (a header is created on first write).
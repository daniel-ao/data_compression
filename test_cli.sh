#!/usr/bin/env bash
set -euo pipefail

# -------- Config & app launcher autodetect --------
# Override with: RUN_CLI="java -jar path/to/bitpacking.jar" ./test_cli.sh
if [[ -n "${RUN_CLI:-}" ]]; then
  APP="$RUN_CLI"
else
  # Try local jar first, then target jar, else run class from target/classes
  if [[ -f "./bitpacking.jar" ]]; then
    APP="java -jar ./bitpacking.jar"
  else
    JAR_CAND=$(ls -1 target/*bitpack*.jar 2>/dev/null | head -n1 || true)
    if [[ -n "$JAR_CAND" ]]; then
      APP="java -jar $JAR_CAND"
    else
      # Fallback to compiled classes (requires `mvn -q -DskipTests package` or similar done beforehand)
      APP="java -cp target/classes com.daniel.bitpacking.cli.Main"
    fi
  fi
fi

echo "Using launcher: $APP"

# -------- Utilities --------
TMPDIR="$(mktemp -d)"
cleanup() { rm -rf "$TMPDIR"; }
trap cleanup EXIT

green() { printf "\033[32m%s\033[0m\n" "$*"; }
red()   { printf "\033[31m%s\033[0m\n" "$*"; }
bold()  { printf "\033[1m%s\033[0m\n" "$*"; }

# write_raw_ints_le FILE i1 i2 ...
# Writes 32-bit signed integers in little-endian to FILE.
write_raw_ints_le() {
  local out="$1"; shift
  python3 - "$out" "$@" <<'PY'
import struct, sys
out = sys.argv[1]
nums = list(map(int, sys.argv[2:]))
with open(out, "wb") as f:
    for n in nums:
        f.write(struct.pack("<i", n))
print(out)
PY
}

# run_cmd "name" exit_code_contains "substring"
run_cmd() {
  local name="$1"; shift
  local -i expected_exit="$1"; shift
  local expect_substr="${1:-}"; shift || true

  set +e
  local out
  out="$($APP "$@" 2>&1)"
  local status=$?
  set -e

  if [[ $status -ne $expected_exit ]]; then
    red "[$name] ✗ exit=$status (expected $expected_exit)"
    echo "--- output ---"
    echo "$out"
    echo "--------------"
    return 1
  fi
  if [[ -n "$expect_substr" && "$out" != *"$expect_substr"* ]]; then
    red "[$name] ✗ output did not contain: $expect_substr"
    echo "--- output ---"
    echo "$out"
    echo "--------------"
    return 1
  fi
  green "[$name] ✓"
  return 0
}

# assert_file_equals f1 f2
assert_file_equals() {
  local f1="$1" f2="$2" name="$3"
  if cmp -s "$f1" "$f2"; then
    green "[$name] ✓ files identical"
  else
    red "[$name] ✗ files differ"
    return 1
  fi
}

# -------- Tests --------
fails=0

# T1: --help prints usage and exit 0
if ! run_cmd "help" 0 "Usage: java -jar bitpacking.jar" --help; then fails=$((fails+1)); fi

# T2: Legacy no-subcommand mode: round-trip with input
#     Example from your help: crossing + with-overflow + --input + --dump
if ! out="$($APP --mode crossing --overflow with-overflow --input 1,2,3,1024,4,5,2048 --dump 2>&1)"; then
  red "[legacy-roundtrip] ✗ command failed"
  echo "$out"; fails=$((fails+1))
else
  if [[ "$out" == *"Round-trip equals input: true"* && "$out" == *"-- Crossing+Overflow internals --"* ]]; then
    green "[legacy-roundtrip] ✓"
  else
    red "[legacy-roundtrip] ✗ expected round-trip true and dump header"
    echo "$out"; fails=$((fails+1))
  fi
fi

# Prepare raw ints for subcommands
RAW_IN="$TMPDIR/in.bin"
write_raw_ints_le "$RAW_IN" 1 2 3 1024 4 5 2048 >/dev/null

# T3: compress -> .bp, then get some indices
BP_OUT="$TMPDIR/out.bp"
if ! out="$($APP compress --mode crossing --overflow with-overflow --in "$RAW_IN" --out "$BP_OUT" 2>&1)"; then
  red "[compress] ✗ command failed"
  echo "$out"; fails=$((fails+1))
else
  # Expect a line like: Wrote .bp: ... (n=7, k=...)
  if [[ "$out" == *"Wrote .bp:"*"(n=7,"* ]]; then
    green "[compress] ✓"
  else
    red "[compress] ✗ unexpected output"
    echo "$out"; fails=$((fails+1))
  fi
fi

# T4: get indices: expect value 3 at index 2, 1024 at index 3
if ! val="$($APP get --in "$BP_OUT" --index 2 2>&1)"; then
  red "[get-index-2] ✗ command failed"
  echo "$val"; fails=$((fails+1))
else
  if [[ "$val" == "3" ]]; then green "[get-index-2] ✓"; else red "[get-index-2] ✗ expected 3, got: $val"; fails=$((fails+1)); fi
fi
if ! val="$($APP get --in "$BP_OUT" --index 3 2>&1)"; then
  red "[get-index-3] ✗ command failed"
  echo "$val"; fails=$((fails+1))
else
  if [[ "$val" == "1024" ]]; then green "[get-index-3] ✓"; else red "[get-index-3] ✗ expected 1024, got: $val"; fails=$((fails+1)); fi
fi

# T5: decompress -> raw; should equal original RAW_IN
RAW_OUT="$TMPDIR/out.bin"
if ! out="$($APP decompress --in "$BP_OUT" --out "$RAW_OUT" 2>&1)"; then
  red "[decompress] ✗ command failed"
  echo "$out"; fails=$((fails+1))
else
  if [[ "$out" == *"Wrote raw ints:"*"(n=7)"* ]]; then
    green "[decompress] ✓"
  else
    red "[decompress] ✗ unexpected output"
    echo "$out"; fails=$((fails+1))
  fi
fi
if ! assert_file_equals "$RAW_IN" "$RAW_OUT" "roundtrip-file-compare"; then fails=$((fails+1)); fi

# T6: invalid mode -> exit 1 with clear error
set +e
err="$($APP --mode nope --overflow none --input 1,2 2>&1)"
status=$?
set -e
if [[ $status -eq 1 && "$err" == *"Error: Invalid --mode:"* ]]; then
  green "[invalid-mode] ✓"
else
  red "[invalid-mode] ✗ expected exit 1 and error message"
  echo "$err"; fails=$((fails+1))
fi

# -------- Summary --------
if [[ $fails -eq 0 ]]; then
  bold "$(green 'All tests passed ✅')"
  exit 0
else
  bold "$(red "$fails test(s) failed ❌")"
  exit 1
fi


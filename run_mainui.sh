#!/usr/bin/env bash
# Helper to run the interactive MainUI demo.
# Usage: ./run_mainui.sh

set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT_DIR"

# If classes not built, build package (fast path)
if [ ! -d target/classes ]; then
  echo "Building project (mvn -q -DskipTests package)..."
  mvn -q -DskipTests package
fi

echo "Running MainUI (interactive demo). Press Ctrl+C to exit."
java -cp target/classes com.daniel.bitpacking.cli.MainUI

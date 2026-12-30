#!/usr/bin/env bash
set -euo pipefail

# TP7 Secure University Student Smart Card — Local / Codespaces Test Runner
# Independent of GitHub Actions hosted runners.
# Exits with a non-zero status code if Java/Maven are missing or any test fails.

echo "=========================================="
echo " TP7 Smart Card — Java Card Test Runner"
echo "=========================================="

if ! command -v java >/dev/null 2>&1; then
    echo "ERROR: 'java' is not installed or not on PATH." >&2
    exit 1
fi

if ! command -v mvn >/dev/null 2>&1; then
    echo "ERROR: 'mvn' (Apache Maven) is not installed or not on PATH." >&2
    exit 1
fi

echo "--- Checking Java version ---"
java -version

echo "--- Checking Maven version ---"
mvn -version

echo "--- Running Maven clean test (jCardSim + JUnit 5) ---"
if mvn -B clean test; then
    echo "=========================================="
    echo " PASS: All TP7 smart card tests succeeded."
    echo "=========================================="
    exit 0
else
    EXIT_CODE=$?
    echo "==========================================" >&2
    echo " FAIL: Maven build or tests failed (exit code: ${EXIT_CODE})." >&2
    echo "==========================================" >&2
    exit "${EXIT_CODE}"
fi

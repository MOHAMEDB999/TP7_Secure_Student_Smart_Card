#!/usr/bin/env bash
set -euo pipefail

# TP7 Secure University Student Smart Card — Clean Submission Archive Packager
# Generates a reproducible ZIP archive from tracked Git files using `git archive`,
# automatically excluding target/, .git/, credentials, logs, and temporary files.

ARCHIVE_NAME="${1:-TP7_Secure_Student_Smart_Card_Submission.zip}"
PREFIX="TP7_Secure_Student_Smart_Card/"

if ! command -v git >/dev/null 2>&1; then
    echo "ERROR: 'git' is required to build a reproducible submission archive." >&2
    exit 1
fi

if ! git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
    echo "ERROR: Run this script from inside the Git repository." >&2
    exit 1
fi

if [ -n "$(git status --porcelain)" ]; then
    echo "WARNING: Working tree has uncommitted changes; packaging committed HEAD only." >&2
fi

COMMIT_SHA="$(git rev-parse --short HEAD)"
echo "Packaging commit ${COMMIT_SHA} into ${ARCHIVE_NAME}..."

git archive --format=zip --prefix="${PREFIX}" --output="${ARCHIVE_NAME}" HEAD

echo "Archive created: ${ARCHIVE_NAME}"
echo "--- Verifying archive contents ---"

if command -v unzip >/dev/null 2>&1; then
    LISTING="$(unzip -l "${ARCHIVE_NAME}")"
elif command -v python3 >/dev/null 2>&1; then
    LISTING="$(python3 -m zipfile -l "${ARCHIVE_NAME}")"
else
    echo "Note: Neither 'unzip' nor 'python3' found to list archive entries."
    exit 0
fi

echo "${LISTING}"

if echo "${LISTING}" | grep -Eq '(^|/)target/|(^|/)\.git/|(^|/)\.env'; then
    echo "ERROR: Forbidden build or secret files detected in ${ARCHIVE_NAME}!" >&2
    exit 1
fi

echo "PASS: Clean submission archive verified (${ARCHIVE_NAME}, commit ${COMMIT_SHA})."

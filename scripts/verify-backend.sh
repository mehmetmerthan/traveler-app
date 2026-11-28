#!/usr/bin/env bash
# Backend gate (docs/architecture/TESTING.md §1.1).
# Runs the Gradle `check` lifecycle in backend/: compilation, unit tests and integration
# tests against a real PostgreSQL started by Testcontainers. Tests are always re-executed
# (`cleanTest`), so a pass is never an "up-to-date" result from an earlier run.
# Last line: VERIFY-BACKEND: PASS or VERIFY-BACKEND: FAIL; the exit code matches.
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BACKEND="$ROOT/backend"

fail() {
  echo "$1" >&2
  echo "VERIFY-BACKEND: FAIL"
  exit 1
}

[ -x "$BACKEND/gradlew" ] || [ -f "$BACKEND/gradlew" ] || fail "backend/gradlew not found."
docker info >/dev/null 2>&1 || fail "Docker is not running (Testcontainers needs it). Start Docker Desktop and retry."

echo "== Backend gate: ./gradlew cleanTest check (backend/) =="
cd "$BACKEND" || fail "cannot enter backend/"
bash ./gradlew cleanTest check --console=plain
status=$?

# Summarize the JUnit XML reports (works without jq).
results="$BACKEND/build/test-results/test"
if [ -d "$results" ] && ls "$results"/*.xml >/dev/null 2>&1; then
  cat "$results"/*.xml | grep -o '<testsuite [^>]*' \
    | sed -E 's/.*tests="([0-9]+)".*skipped="([0-9]+)".*failures="([0-9]+)".*errors="([0-9]+)".*/\1 \2 \3 \4/' \
    | awk '{t+=$1; s+=$2; f+=$3; e+=$4} END {printf "Backend tests: %d run, %d failed, %d errors, %d skipped\n", t, f, e, s}'
else
  echo "Backend tests: no test reports found"
fi

if [ "$status" -eq 0 ]; then
  echo "VERIFY-BACKEND: PASS"
  exit 0
fi
echo "VERIFY-BACKEND: FAIL"
exit 1

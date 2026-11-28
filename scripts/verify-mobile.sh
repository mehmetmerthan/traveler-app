#!/usr/bin/env bash
# Mobile gate (docs/architecture/TESTING.md §1.2).
# Installs dependencies from the committed lockfile when needed, then runs `npm run verify`
# in mobile/: typecheck → lint → test → codegen:check → i18n:check → doctor → bundle:check,
# stopping at the first failure. The exported bundles are removed afterwards.
# Last line: VERIFY-MOBILE: PASS or VERIFY-MOBILE: FAIL; the exit code matches.
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MOBILE="$ROOT/mobile"

fail() {
  echo "$1" >&2
  echo "VERIFY-MOBILE: FAIL"
  exit 1
}

[ -f "$MOBILE/package.json" ] || fail "mobile/package.json not found."
cd "$MOBILE" || fail "cannot enter mobile/"

# Reinstall when node_modules is missing or older than the lockfile.
if [ ! -f node_modules/.package-lock.json ] || [ package-lock.json -nt node_modules/.package-lock.json ]; then
  echo "== Installing mobile dependencies: npm ci =="
  npm ci --no-audit --no-fund || fail "npm ci failed."
fi

echo "== Mobile gate: npm run verify (mobile/) =="
npm run verify
status=$?

rm -rf "$MOBILE/dist"

if [ "$status" -eq 0 ]; then
  echo "VERIFY-MOBILE: PASS"
  exit 0
fi
echo "VERIFY-MOBILE: FAIL"
exit 1

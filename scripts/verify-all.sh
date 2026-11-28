#!/usr/bin/env bash
# Full gate (docs/architecture/TESTING.md §1.3): runs the backend gate and the mobile gate.
# Both gates always run, so one report shows every failure.
# The LAST output line is exactly `VERIFY-ALL: PASS` or `VERIFY-ALL: FAIL`; the exit code matches.
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

backend="FAIL"
mobile="FAIL"

bash "$ROOT/scripts/verify-backend.sh" && backend="PASS"
bash "$ROOT/scripts/verify-mobile.sh" && mobile="PASS"

echo "== Summary: backend $backend, mobile $mobile =="
if [ "$backend" = "PASS" ] && [ "$mobile" = "PASS" ]; then
  echo "VERIFY-ALL: PASS"
  exit 0
fi
echo "VERIFY-ALL: FAIL"
exit 1

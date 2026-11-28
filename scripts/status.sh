#!/usr/bin/env bash
# Prints a summary of docs/plan/STATE.md. Read-only; safe to run at any time.
# Used by the Coordinator at session start and at the end of every turn
# (docs/process/WORKFLOW.md, sections 2 and 14).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
STATE_FILE="$ROOT/docs/plan/STATE.md"

if [ ! -f "$STATE_FILE" ]; then
  echo "STATE: missing file docs/plan/STATE.md"
  exit 1
fi

awk -F'|' '
  function trim(s) { gsub(/^[ \t]+|[ \t\r]+$/, "", s); return s }
  /^\|[ \t]*P[0-9]+-[A-Z0-9]+[ \t]*\|/ {
    id = trim($2); st = trim($5)
    total++
    if (st == "TODO" || st == "IN_PROGRESS" || st == "IN_REVIEW" || st == "DONE" || st == "BLOCKED" || st == "SKIPPED") {
      count[st]++
    } else {
      invalid = invalid " " id "(" st ")"
    }
    if (st == "IN_PROGRESS" || st == "IN_REVIEW") inflight = inflight " " id
    if (st == "BLOCKED") blocked = blocked " " id
    if (st == "TODO" && next_todo == "") next_todo = id
  }
  END {
    d = count["DONE"] + 0; s = count["SKIPPED"] + 0; b = count["BLOCKED"] + 0
    p = count["IN_PROGRESS"] + 0; r = count["IN_REVIEW"] + 0; t = count["TODO"] + 0
    printf "STATE: DONE %d/%d | SKIPPED %d | BLOCKED %d | IN_PROGRESS %d | IN_REVIEW %d | TODO %d\n", d, total, s, b, p, r, t
    printf "REMAINING: %d\n", t + p + r
    printf "IN_FLIGHT:%s\n", (inflight == "" ? " none" : inflight)
    printf "BLOCKED_IDS:%s\n", (blocked == "" ? " none" : blocked)
    printf "NEXT_TODO: %s\n", (next_todo == "" ? "none" : next_todo)
    if (invalid != "") printf "INVALID_STATUS:%s\n", invalid
    if (total == 0) { print "ERROR: no task rows found in STATE.md"; exit 1 }
  }
' "$STATE_FILE"

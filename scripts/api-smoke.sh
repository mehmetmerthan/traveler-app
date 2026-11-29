#!/usr/bin/env bash
# API smoke (docs/architecture/TESTING.md section 1.4): starts the local stack and the backend (profile dev), runs the scripted
# multi-user journey in scripts/smoke/ through the public API (stage "main": Phases 2 to 9 on the main database, ending with every
# GraphQL document of the mobile app), then creates a THROWAWAY database and starts a second backend on it for the month rollover
# (stage "timetravel": Phase 10, with the development clock control), and always stops both backends, drops the throwaway database
# and stops the stack.
# Usage: bash scripts/api-smoke.sh [--reset]    (--reset: fresh main database first)
# Last output line: API-SMOKE: PASS or API-SMOKE: FAIL; the exit code matches.
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="$ROOT/infra/.env"
WORK="$ROOT/.tmp/api-smoke"
LOG="$WORK/backend.log"
E2E_LOG="$WORK/backend-e2e.log"
BUILD_LOG="$WORK/build.log"
PREFERRED_PORT=58080
HEALTH_TIMEOUT="${API_SMOKE_HEALTH_TIMEOUT:-120}"
E2E_DB="gezgin_e2e"

RESET=""
case "${1:-}" in
  "") ;;
  --reset) RESET="yes" ;;
  *) echo "Usage: bash scripts/api-smoke.sh [--reset]" >&2; echo "API-SMOKE: FAIL"; exit 2 ;;
esac

RESULT="FAIL"
BACKEND_PID=""
E2E_PID=""
PORT=""
E2E_PORT=""
STACK_STARTED=""
E2E_DB_CREATED=""
CURRENT_LOG="$LOG"

# Read one KEY=value from infra/.env, falling back to a default.
env_value() {
  local value=""
  if [ -f "$ENV_FILE" ]; then
    value="$(grep -E "^$1=" "$ENV_FILE" | tail -n 1 | cut -d= -f2- | tr -d '\r' || true)"
  fi
  echo "${value:-$2}"
}

# Stops one backend process (and, on Windows, the native java process behind the Git Bash PID).
stop_pid() {
  local pid="$1"
  [ -n "$pid" ] || return 0
  local winpid=""
  [ -r "/proc/$pid/winpid" ] && winpid="$(cat "/proc/$pid/winpid" 2>/dev/null || true)"
  kill "$pid" 2>/dev/null || true
  if [ -n "$winpid" ]; then
    # Native Windows java process: end it and its children.
    taskkill //PID "$winpid" //T //F >/dev/null 2>&1 || true
  fi
  local i
  for i in 1 2 3 4 5 6 7 8 9 10; do
    kill -0 "$pid" 2>/dev/null || break
    sleep 1
  done
}

# psql in the Compose PostgreSQL container, as the application user, against the maintenance database.
psql_admin() {
  docker exec gezgin-postgres psql -U "$(env_value POSTGRES_USER gezgin)" -d postgres -v ON_ERROR_STOP=1 -q -c "$1"
}

cleanup() {
  local code=$?
  trap - EXIT INT TERM
  echo "== Cleanup =="
  stop_pid "$E2E_PID"
  E2E_PID=""
  stop_pid "$BACKEND_PID"
  BACKEND_PID=""
  if [ -n "$E2E_DB_CREATED" ]; then
    # The throwaway database goes away with its backend (FORCE ends any connection that is still open).
    psql_admin "DROP DATABASE IF EXISTS $E2E_DB WITH (FORCE)" >/dev/null 2>&1 || echo "WARNING: the database $E2E_DB was not dropped."
  fi
  if [ -n "$STACK_STARTED" ]; then
    bash "$ROOT/scripts/dev-down.sh" >/dev/null 2>&1 || echo "WARNING: the stack did not stop cleanly."
  fi
  # No `gradlew --stop`: builds run without a daemon (backend/gradle.properties), and --stop
  # would also stop daemons that an IDE may be running for this project.
  local p
  for p in "$PORT" "$E2E_PORT"; do
    if [ -n "$p" ] && [ "$(node "$ROOT/scripts/smoke/free-port.mjs" "$p" 2>/dev/null)" != "$p" ]; then
      echo "WARNING: port $p is still in use after cleanup."
      RESULT="FAIL"
    fi
  done
  rm -rf "$WORK/e2e-media"
  if [ "$RESULT" = "PASS" ] && [ "$code" -eq 0 ]; then
    echo "API-SMOKE: PASS"
    exit 0
  fi
  echo "API-SMOKE: FAIL"
  exit 1
}
trap cleanup EXIT
trap 'echo "Interrupted."; exit 130' INT TERM

fail() {
  echo "FAIL $1" >&2
  if [ -f "$CURRENT_LOG" ]; then
    echo "-- last lines of $CURRENT_LOG --" >&2
    tail -n 30 "$CURRENT_LOG" >&2 || true
  fi
  exit 1
}

# Starts one backend jar (profile dev, loopback) and waits until it is healthy.
#   start_backend <port> <database name> <log file> <media directory or empty>  -> sets STARTED_PID
STARTED_PID=""
start_backend() {
  local port="$1" database="$2" logfile="$3" media="$4"
  CURRENT_LOG="$logfile"
  export SPRING_DATASOURCE_URL="jdbc:postgresql://127.0.0.1:$(env_value POSTGRES_HOST_PORT 55432)/$database"
  export SPRING_DATASOURCE_USERNAME="$(env_value POSTGRES_USER gezgin)"
  export SPRING_DATASOURCE_PASSWORD="$(env_value POSTGRES_PASSWORD gezgin_local_only)"
  export SERVER_PORT="$port"
  # The journey registers far more users from one address than the per-address limits of a real deployment allow (BR-2 defaults
  # 10 registrations and 30 code mails per hour, in memory per instance); the limits themselves are proved by the backend tests.
  export GEZGIN_AUTH_LIMITS_REGISTRATIONSPERADDRESSPERHOUR=1000
  export GEZGIN_AUTH_LIMITS_CODEREQUESTSPERADDRESSPERHOUR=1000
  export GEZGIN_AUTH_LIMITS_CODEVERIFYATTEMPTSPERADDRESS=1000
  if [ -n "$media" ]; then
    export GEZGIN_MEDIA_STORAGE_DIRECTORY="$media"
  else
    unset GEZGIN_MEDIA_STORAGE_DIRECTORY
  fi
  java -jar "$JAR" --spring.profiles.active=dev >"$logfile" 2>&1 &
  STARTED_PID=$!
  local deadline=$((SECONDS + HEALTH_TIMEOUT))
  while [ "$SECONDS" -lt "$deadline" ]; do
    if ! kill -0 "$STARTED_PID" 2>/dev/null; then
      STARTED_PID=""
      fail "setup: the backend process on port $port exited during startup."
    fi
    if curl -s -m 2 "http://127.0.0.1:$port/actuator/health" | grep -q '"status":"UP"'; then
      return 0
    fi
    sleep 1
  done
  fail "setup: the backend on port $port was not healthy within ${HEALTH_TIMEOUT}s."
}

command -v node >/dev/null 2>&1 || fail "setup: Node.js is not installed."
docker info >/dev/null 2>&1 || fail "setup: Docker is not running. Start Docker Desktop and retry."

rm -rf "$WORK"
mkdir -p "$WORK"

if [ -n "$RESET" ]; then
  echo "== Resetting the stack (fresh database) =="
  bash "$ROOT/scripts/dev-down.sh" --reset >/dev/null 2>&1 || fail "setup: could not reset the stack."
fi

echo "== Starting the local stack =="
STACK_STARTED="yes"
bash "$ROOT/scripts/dev-up.sh" >"$WORK/stack.log" 2>&1 || { tail -n 20 "$WORK/stack.log" >&2; fail "setup: the stack did not start."; }

echo "== Building the backend jar =="
(cd "$ROOT/backend" && bash ./gradlew bootJar --console=plain >"$BUILD_LOG" 2>&1) \
  || { tail -n 30 "$BUILD_LOG" >&2; fail "setup: bootJar failed."; }
JAR="$(ls "$ROOT"/backend/build/libs/*.jar 2>/dev/null | grep -v -- '-plain' | head -n 1)"
[ -n "$JAR" ] || fail "setup: no backend jar found in backend/build/libs."

PORT="$(node "$ROOT/scripts/smoke/free-port.mjs" "$PREFERRED_PORT")"
[ -n "$PORT" ] || fail "setup: could not find a free port."
if [ "$PORT" != "$PREFERRED_PORT" ]; then
  echo "Port $PREFERRED_PORT is not usable; using port $PORT."
fi

echo "== Starting the backend on port $PORT (profile dev) =="
start_backend "$PORT" "$(env_value POSTGRES_DB gezgin)" "$LOG" ""
BACKEND_PID="$STARTED_PID"

export SMOKE_MAILPIT_URL="http://127.0.0.1:$(env_value MAILPIT_UI_HOST_PORT 58025)"
echo "== Running the journey (stage main) =="
export SMOKE_BASE_URL="http://127.0.0.1:$PORT"
if ! node "$ROOT/scripts/smoke/run.mjs" main; then
  CURRENT_LOG="$LOG"
  fail "journey: see the failing step above."
fi

echo "== Creating the throwaway database $E2E_DB and its backend (month rollover, development clock) =="
E2E_DB_CREATED="yes"
psql_admin "DROP DATABASE IF EXISTS $E2E_DB WITH (FORCE)" || fail "setup: could not drop an old $E2E_DB."
psql_admin "CREATE DATABASE $E2E_DB" || fail "setup: could not create $E2E_DB."
E2E_PORT="$(node "$ROOT/scripts/smoke/free-port.mjs" 0)"
[ -n "$E2E_PORT" ] && [ "$E2E_PORT" != "$PORT" ] || fail "setup: could not find a free port for the second backend."
echo "Starting the second backend on port $E2E_PORT."
start_backend "$E2E_PORT" "$E2E_DB" "$E2E_LOG" "$WORK/e2e-media"
E2E_PID="$STARTED_PID"

echo "== Running the journey (stage timetravel) =="
export SMOKE_BASE_URL="http://127.0.0.1:$E2E_PORT"
if ! node "$ROOT/scripts/smoke/run.mjs" timetravel; then
  CURRENT_LOG="$E2E_LOG"
  fail "journey: see the failing step above."
fi
RESULT="PASS"

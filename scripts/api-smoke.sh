#!/usr/bin/env bash
# API smoke (docs/architecture/TESTING.md section 1.4): starts the local stack and the backend
# (profile dev), runs the scripted user journey in scripts/smoke/ through the public API, then
# always stops the backend and the stack.
# Usage: bash scripts/api-smoke.sh [--reset]    (--reset: fresh database first)
# Last output line: API-SMOKE: PASS or API-SMOKE: FAIL; the exit code matches.
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="$ROOT/infra/.env"
WORK="$ROOT/.tmp/api-smoke"
LOG="$WORK/backend.log"
BUILD_LOG="$WORK/build.log"
PREFERRED_PORT=58080
HEALTH_TIMEOUT="${API_SMOKE_HEALTH_TIMEOUT:-120}"

RESET=""
case "${1:-}" in
  "") ;;
  --reset) RESET="yes" ;;
  *) echo "Usage: bash scripts/api-smoke.sh [--reset]" >&2; echo "API-SMOKE: FAIL"; exit 2 ;;
esac

RESULT="FAIL"
BACKEND_PID=""
PORT=""
STACK_STARTED=""

# Read one KEY=value from infra/.env, falling back to a default.
env_value() {
  local value=""
  if [ -f "$ENV_FILE" ]; then
    value="$(grep -E "^$1=" "$ENV_FILE" | tail -n 1 | cut -d= -f2- | tr -d '\r' || true)"
  fi
  echo "${value:-$2}"
}

stop_backend() {
  [ -n "$BACKEND_PID" ] || return 0
  local winpid=""
  [ -r "/proc/$BACKEND_PID/winpid" ] && winpid="$(cat "/proc/$BACKEND_PID/winpid" 2>/dev/null || true)"
  kill "$BACKEND_PID" 2>/dev/null || true
  if [ -n "$winpid" ]; then
    # Native Windows java process: end it and its children.
    taskkill //PID "$winpid" //T //F >/dev/null 2>&1 || true
  fi
  local i
  for i in 1 2 3 4 5 6 7 8 9 10; do
    kill -0 "$BACKEND_PID" 2>/dev/null || break
    sleep 1
  done
  BACKEND_PID=""
}

cleanup() {
  local code=$?
  trap - EXIT INT TERM
  echo "== Cleanup =="
  stop_backend
  if [ -n "$STACK_STARTED" ]; then
    bash "$ROOT/scripts/dev-down.sh" >/dev/null 2>&1 || echo "WARNING: the stack did not stop cleanly."
  fi
  # No `gradlew --stop`: builds run without a daemon (backend/gradle.properties), and --stop
  # would also stop daemons that an IDE may be running for this project.
  if [ -n "$PORT" ] && [ "$(node "$ROOT/scripts/smoke/free-port.mjs" "$PORT" 2>/dev/null)" != "$PORT" ]; then
    echo "WARNING: port $PORT is still in use after cleanup."
    RESULT="FAIL"
  fi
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
  if [ -f "$LOG" ]; then
    echo "-- last lines of $LOG --" >&2
    tail -n 30 "$LOG" >&2 || true
  fi
  exit 1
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
export SPRING_DATASOURCE_URL="jdbc:postgresql://127.0.0.1:$(env_value POSTGRES_HOST_PORT 55432)/$(env_value POSTGRES_DB gezgin)"
export SPRING_DATASOURCE_USERNAME="$(env_value POSTGRES_USER gezgin)"
export SPRING_DATASOURCE_PASSWORD="$(env_value POSTGRES_PASSWORD gezgin_local_only)"
export SERVER_PORT="$PORT"
java -jar "$JAR" --spring.profiles.active=dev >"$LOG" 2>&1 &
BACKEND_PID=$!

deadline=$((SECONDS + HEALTH_TIMEOUT))
healthy=""
while [ "$SECONDS" -lt "$deadline" ]; do
  if ! kill -0 "$BACKEND_PID" 2>/dev/null; then
    BACKEND_PID=""
    fail "setup: the backend process exited during startup."
  fi
  if curl -s -m 2 "http://127.0.0.1:$PORT/actuator/health" | grep -q '"status":"UP"'; then
    healthy="yes"
    break
  fi
  sleep 1
done
[ -n "$healthy" ] || fail "setup: the backend was not healthy within ${HEALTH_TIMEOUT}s."

echo "== Running the journey =="
export SMOKE_BASE_URL="http://127.0.0.1:$PORT"
export SMOKE_MAILPIT_URL="http://127.0.0.1:$(env_value MAILPIT_UI_HOST_PORT 58025)"
if node "$ROOT/scripts/smoke/run.mjs"; then
  RESULT="PASS"
else
  fail "journey: see the failing step above."
fi

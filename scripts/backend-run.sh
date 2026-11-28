#!/usr/bin/env bash
# Run the backend in the foreground with the `dev` profile (for humans; stop with Ctrl+C).
# Needs the local stack: bash scripts/dev-up.sh
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="$ROOT/infra/.env"

# Read one KEY=value from infra/.env, falling back to a default.
env_value() {
  local value=""
  if [ -f "$ENV_FILE" ]; then
    value="$(grep -E "^$1=" "$ENV_FILE" | tail -n 1 | cut -d= -f2- | tr -d '\r' || true)"
  fi
  echo "${value:-$2}"
}

DB_PORT="$(env_value POSTGRES_HOST_PORT 55432)"
DB_NAME="$(env_value POSTGRES_DB gezgin)"
DB_USER="$(env_value POSTGRES_USER gezgin)"
DB_PASSWORD="$(env_value POSTGRES_PASSWORD gezgin_local_only)"

if ! (echo > "/dev/tcp/127.0.0.1/$DB_PORT") 2>/dev/null; then
  echo "ERROR: PostgreSQL is not reachable on 127.0.0.1:$DB_PORT." >&2
  echo "Start the local stack first:  bash scripts/dev-up.sh" >&2
  exit 1
fi

# Keep the dev profile in line with infra/.env when its values were changed.
export SPRING_PROFILES_ACTIVE=dev
export SPRING_DATASOURCE_URL="jdbc:postgresql://127.0.0.1:$DB_PORT/$DB_NAME"
export SPRING_DATASOURCE_USERNAME="$DB_USER"
export SPRING_DATASOURCE_PASSWORD="$DB_PASSWORD"

echo "Starting the backend (profile dev). GraphQL: http://127.0.0.1:58080/graphql"
echo "GraphiQL: http://127.0.0.1:58080/graphiql   Health: http://127.0.0.1:58080/actuator/health"
cd "$ROOT/backend"
exec ./gradlew bootRun

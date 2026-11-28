#!/usr/bin/env bash
# Start the local Gezgin stack (PostgreSQL + Mailpit) and wait until it is healthy.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
COMPOSE_FILE="$ROOT/infra/docker-compose.yml"
ENV_FILE="$ROOT/infra/.env"
TIMEOUT="${DEV_UP_TIMEOUT:-120}"

if [ ! -f "$ENV_FILE" ]; then
  cp "$ROOT/infra/.env.example" "$ENV_FILE"
  echo "Created infra/.env from infra/.env.example (local-only defaults)."
fi

compose() { docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" "$@"; }

if ! compose up -d --wait --wait-timeout "$TIMEOUT"; then
  echo "ERROR: the stack did not become healthy within ${TIMEOUT}s." >&2
  compose ps >&2 || true
  compose logs --tail 30 >&2 || true
  exit 1
fi

compose ps

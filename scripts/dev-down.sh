#!/usr/bin/env bash
# Stop the local Gezgin stack. With --reset, also delete the named volumes (fresh database).
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
COMPOSE_FILE="$ROOT/infra/docker-compose.yml"
ENV_FILE="$ROOT/infra/.env"

RESET=""
case "${1:-}" in
  "") ;;
  --reset) RESET="--volumes" ;;
  *) echo "Usage: bash scripts/dev-down.sh [--reset]" >&2; exit 2 ;;
esac

# Compose still needs the variables to parse the file, even for `down`.
if [ ! -f "$ENV_FILE" ]; then
  cp "$ROOT/infra/.env.example" "$ENV_FILE"
fi

# shellcheck disable=SC2086  # RESET is intentionally unquoted: empty means no argument.
docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" down --remove-orphans $RESET

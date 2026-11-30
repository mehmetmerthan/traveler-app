#!/usr/bin/env bash
# Container health check: GET /actuator/health on the local port and expect "UP". Uses bash's /dev/tcp so that the runtime
# image needs no curl. Exit 0 when healthy, 1 otherwise.
set -u
port="${SERVER_PORT:-8080}"
exec 3<>"/dev/tcp/127.0.0.1/${port}" || exit 1
printf 'GET /actuator/health HTTP/1.0\r\nHost: localhost\r\nConnection: close\r\n\r\n' >&3
response="$(timeout 4 cat <&3)"
case "$response" in
  *'"status":"UP"'*) exit 0 ;;
  *) exit 1 ;;
esac

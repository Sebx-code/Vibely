#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/../.."

work=$(mktemp -d)
port=$(python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1]); s.close()')
password=$(openssl rand -hex 24)
export VIBELY_TEST_DB_URL="jdbc:postgresql://127.0.0.1:${port}/postgres"
export VIBELY_TEST_DB_PASSWORD="$password"

cleanup() {
  if [ -d "$work/db" ]; then pg_ctl -D "$work/db" -m fast -w stop >/dev/null 2>&1 || true; fi
  rm -rf "$work"
}
trap cleanup EXIT

printf '%s\n' "$password" > "$work/password"
initdb --pwfile="$work/password" -U postgres --auth-local=trust --auth-host=scram-sha-256 --no-locale -E UTF8 -D "$work/db" >/dev/null
pg_ctl -D "$work/db" -l "$work/log" -o "-h 127.0.0.1 -p $port -c listen_addresses='127.0.0.1' -c password_encryption=scram-sha-256 -c wal_level=logical" -w start >/dev/null
export PGPASSWORD="$password"

for sql in tests/vibely/bootstrap.sql supabase/migrations/*.sql; do
  psql -X -h 127.0.0.1 -p "$port" -U postgres -d postgres -v ON_ERROR_STOP=1 -qf "$sql"
done

./kotlin test -m server -p jvm

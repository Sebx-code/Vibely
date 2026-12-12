#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/../.."
work=$(mktemp -d)
export PGHOST="$work" PGUSER=postgres PGDATABASE=postgres
initdb -U postgres --auth-local=trust --auth-host=reject --no-locale -E UTF8 -D "$work/db" >/dev/null
pg_ctl -D "$work/db" -l "$work/log" -o "-k $work -c listen_addresses='' -c wal_level=logical" -w start
trap 'pg_ctl -D "$work/db" -m fast -w stop' EXIT
for sql in tests/vibely/bootstrap.sql supabase/migrations/*.sql tests/vibely/permissions.sql; do
  psql -X -v ON_ERROR_STOP=1 -qf "$sql"
done
echo "PostgreSQL: migration and RLS assertions passed"

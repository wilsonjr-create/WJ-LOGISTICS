#!/bin/sh
set -eu

secret=/run/secrets/demo_maintenance_password

fail() {
    printf '%s\n' "WJ: DEMO_RETENTION_FAILED: $1" >&2
    exit 1
}

[ -r "$secret" ] || fail "SECRET_UNAVAILABLE"
password=$(cat "$secret") || fail "SECRET_UNAVAILABLE"

[ "${#password}" -eq 64 ] || fail "INVALID_SECRET"
case "$password" in
    *[!a-f0-9]*) fail "INVALID_SECRET" ;;
esac

count=$(PGPASSWORD="$password" \
    PGCONNECT_TIMEOUT=5 \
    PGOPTIONS="-c statement_timeout=15000 -c lock_timeout=2000" \
    psql -XqAt -w -h demo-db -p 5432 \
    -U wj_demo_maintenance -d wj_demo \
    -v ON_ERROR_STOP=1 \
    -c 'SELECT demo_maintenance.purge_expired_sessions();' \
    2>/dev/null) || fail "DATABASE_OPERATION_FAILED"

unset password

case "$count" in
    ""|*[!0-9]*) fail "INVALID_RESULT" ;;
esac

[ "$count" -le 500 ] || fail "INVALID_BATCH_SIZE"

printf 'WJ: DEMO_RETENTION_DELETED: %s\n' "$count"

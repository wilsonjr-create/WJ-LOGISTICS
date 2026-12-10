#!/bin/sh
set -eu

interval="${1:-300}"

case "$interval" in
    ""|*[!0-9]*) exit 2 ;;
esac

[ "${#interval}" -le 4 ] || exit 2
[ "$interval" -ge 1 ] && [ "$interval" -le 3600 ] || exit 2

stopping=0
sleeper=""

stop() {
    stopping=1
    if [ -n "$sleeper" ]; then
        kill "$sleeper" 2>/dev/null || true
    fi
}

trap stop TERM INT

printf 'WJ: RETENTION_SCHEDULER_STARTED: %s\n' "$interval"

while [ "$stopping" -eq 0 ]; do
    if timeout -k 2 25 /bin/sh /worker.sh; then
        printf '%s\n' "WJ: RETENTION_CYCLE_SUCCEEDED"
    else
        printf '%s\n' "WJ: RETENTION_CYCLE_FAILED"
    fi

    [ "$stopping" -eq 0 ] || break

    sleep "$interval" &
    sleeper=$!

    if [ "$stopping" -ne 0 ]; then
        kill "$sleeper" 2>/dev/null || true
    fi

    wait "$sleeper" || true
    sleeper=""
done

printf '%s\n' "WJ: RETENTION_SCHEDULER_STOPPED"

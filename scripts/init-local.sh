#!/usr/bin/env bash
# The app creates its tables after PostgreSQL starts accepting TCP connections.
# Wait in the background so the database can finish starting.
(
    export PGPASSWORD="$POSTGRES_PASSWORD"
    db=(psql -X -h 127.0.0.1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v ON_ERROR_STOP=1)
    ready="SELECT 1 FROM information_schema.columns
           WHERE table_schema='public' AND table_name='bookings' AND column_name='idempotency_key'"
    until [[ "$("${db[@]}" -Atc "$ready" 2>/dev/null)" == 1 ]]; do
        sleep 3
    done
    "${db[@]}" -f /seed-local.sql
) &

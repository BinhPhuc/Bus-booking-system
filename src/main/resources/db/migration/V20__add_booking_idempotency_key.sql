-- NULL for bookings made without the header; PostgreSQL never treats two NULLs as duplicates.
ALTER TABLE bookings ADD COLUMN idempotency_key VARCHAR(100);
ALTER TABLE bookings ADD CONSTRAINT uk_bookings_user_idempotency_key UNIQUE (user_id, idempotency_key);

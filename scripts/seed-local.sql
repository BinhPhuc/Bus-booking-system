-- Local development only. The Compose entrypoint runs this once on a fresh database.
BEGIN;
-- Hibernate uses UTC for JDBC timestamps. Build the timetable in Vietnam local time.
SET LOCAL TIME ZONE 'UTC';
-- Serialize concurrent seed runs because trips has no unique schedule constraint.
SELECT pg_advisory_xact_lock(hashtext('busbooking.seed-local'));

-- DemoBus@123, BCrypt cost 10. Leave existing accounts and privileges untouched.
INSERT INTO users (full_name, email, password, phone, role_id, email_verified)
SELECT demo.full_name, demo.email, '$2y$10$p3Lvb7gUB6OhqUsCRzkc3.ZK7AhbpMJGXsz4cQMi3Xb4PBbJNnN.q',
       demo.phone, r.id, true
FROM (VALUES
    ('Nguyễn Minh Anh', 'user@demo.example',  '0900000101', 'USER'),
    ('Trần Hoàng Nam',  'admin@demo.example', '0900000102', 'ADMIN')
) AS demo(full_name, email, phone, role_name)
JOIN roles r ON r.name = demo.role_name
ON CONFLICT (email) DO NOTHING;

INSERT INTO bus_operators (name, address, phone, email, status) VALUES
    ('An Bình Demo', '12 Cầu Giấy, Hà Nội', '0900000201', 'anbinh@demo.example', 'ACTIVE'),
    ('Sao Mai Demo', '35 Lê Lợi, Đà Nẵng',  '0900000202', 'saomai@demo.example', 'ACTIVE')
ON CONFLICT (email) DO NOTHING;

CREATE TEMP TABLE demo_stops ON COMMIT DROP AS
SELECT * FROM (VALUES
    ('HN',  'Bến xe Mỹ Đình',    'Hà Nội',      '20 Phạm Hùng'),
    ('HP',  'Bến xe Vĩnh Niệm',  'Hải Phòng',   'Đường Bùi Viện'),
    ('DN',  'Bến xe Đà Nẵng',    'Đà Nẵng',     '201 Tôn Đức Thắng'),
    ('HUE', 'Bến xe phía Nam',   'Huế',         '97 An Dương Vương'),
    ('HCM', 'Bến xe Miền Tây',   'Hồ Chí Minh', '395 Kinh Dương Vương'),
    ('CT',  'Bến xe Cần Thơ',    'Cần Thơ',     'Quốc lộ 1A')
) AS stop(code, name, province, address);

INSERT INTO locations (name, province, address)
SELECT name, province, address FROM demo_stops
ON CONFLICT DO NOTHING;

-- Each line has an outbound trip in the morning and a return trip in the afternoon.
CREATE TEMP TABLE demo_lines ON COMMIT DROP AS
WITH stops AS (
    SELECT s.code, l.id FROM demo_stops s
    JOIN locations l ON lower(l.name) = lower(s.name) AND lower(l.province) = lower(s.province)
                    AND lower(l.address) = lower(s.address)
)
SELECT origin.id AS start_id, destination.id AS end_id, line.minutes, line.price, line.plate_prefix
FROM (VALUES
    ('HN',  'HP',  120, 150000, '29B'),
    ('DN',  'HUE', 150, 180000, '43B'),
    ('HCM', 'CT',  210, 200000, '51B')
) AS line(start_code, end_code, minutes, price, plate_prefix)
JOIN stops origin ON origin.code = line.start_code
JOIN stops destination ON destination.code = line.end_code;

INSERT INTO routes (origin_id, destination_id, estimated_duration_minutes, status)
SELECT start_id, end_id, minutes, 'ACTIVE' FROM demo_lines
UNION ALL
SELECT end_id, start_id, minutes, 'ACTIVE' FROM demo_lines
ON CONFLICT (origin_id, destination_id) DO NOTHING;

CREATE TEMP TABLE demo_fleet ON COMMIT DROP AS
SELECT l.*, o.id AS operator_id, l.plate_prefix || f.suffix AS plate,
       f.vehicle_type, f.capacity, f.outbound, f.inbound, f.surcharge
FROM demo_lines l CROSS JOIN (VALUES
    ('anbinh@demo.example', '90001', 'Ghế ngồi',   40, time '07:00', time '14:00', 0),
    ('saomai@demo.example', '90002', 'Limousine', 16, time '09:00', time '16:00', 50000)
) AS f(email, suffix, vehicle_type, capacity, outbound, inbound, surcharge)
JOIN bus_operators o ON o.email = f.email AND o.status = 'ACTIVE';

INSERT INTO vehicles (operator_id, license_plate, vehicle_type, seat_capacity, status)
SELECT operator_id, plate, vehicle_type, capacity, 'ACTIVE' FROM demo_fleet
ON CONFLICT (license_plate) DO NOTHING;

-- Only new trips may receive demo bookings. Preserve existing cancellations and seat counts.
CREATE TEMP TABLE new_trips ON COMMIT DROP AS
WITH departures AS (
    SELECT r.id AS route_id, v.id AS vehicle_id, v.seat_capacity, f.price + f.surcharge AS price,
           ((now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::date + day_offset + leg.departure)
               AT TIME ZONE 'Asia/Ho_Chi_Minh' AS departure_time,
           make_interval(mins => r.estimated_duration_minutes) AS duration
    FROM demo_fleet f
    JOIN vehicles v ON v.license_plate = f.plate AND v.operator_id = f.operator_id AND v.status = 'ACTIVE'
    CROSS JOIN LATERAL (VALUES
        (f.start_id, f.end_id, f.outbound), (f.end_id, f.start_id, f.inbound)
    ) AS leg(origin_id, destination_id, departure)
    JOIN routes r ON r.origin_id = leg.origin_id AND r.destination_id = leg.destination_id AND r.status = 'ACTIVE'
    CROSS JOIN generate_series(0, 14) AS days(day_offset)
), inserted AS (
    INSERT INTO trips (route_id, vehicle_id, departure_time, arrival_time, price, available_seats, status)
    SELECT route_id, vehicle_id, departure_time, departure_time + duration, price, seat_capacity, 'SCHEDULED'
    FROM departures d
    WHERE departure_time > now() AND NOT EXISTS (
        SELECT 1 FROM trips t WHERE t.vehicle_id = d.vehicle_id AND t.departure_time = d.departure_time
    )
    ORDER BY departure_time, route_id
    RETURNING id, departure_time, price, available_seats
)
SELECT id, departure_time AT TIME ZONE 'UTC' AT TIME ZONE 'Asia/Ho_Chi_Minh' AS departure_time,
       price, available_seats
FROM inserted;

WITH new_bookings AS (
    INSERT INTO bookings (booking_code, user_id, trip_id, passenger_name, passenger_phone,
                          quantity, unit_price, total_amount, status, booked_at)
    SELECT 'DEMO-' || t.id, u.id, t.id, u.full_name, u.phone, 2, t.price, 2 * t.price,
           CASE WHEN t.departure_time::time = time '07:00' THEN 'CONFIRMED' ELSE 'CANCELLED' END,
           localtimestamp
    FROM new_trips t CROSS JOIN users u
    WHERE u.email = 'user@demo.example' AND u.status = 'ACTIVE' AND u.email_verified
      AND u.role_id = (SELECT id FROM roles WHERE name = 'USER') AND t.available_seats >= 2
      AND t.departure_time::time IN (time '07:00', time '16:00')
    RETURNING trip_id, quantity, status
)
UPDATE trips t SET available_seats = t.available_seats - b.quantity
FROM new_bookings b WHERE t.id = b.trip_id AND b.status = 'CONFIRMED';

SELECT count(*) AS new_trips, min(departure_time) AS first_departure, max(departure_time) AS last_departure
FROM new_trips;
COMMIT;

"""Run one burst per fresh 40-seat trip on a local load-test database.

Uses the dependencies of Locust. Seed with EXTRA_HOT_CAPACITY=40, HOT_TRIPS=5,
then run make_tokens.py. The first trip is left for the regular Hot Trip scenario.
"""
import argparse
import json
import math
import re
import time
from collections import Counter
from pathlib import Path

import gevent
from geventhttpclient import HTTPClient


def statement_counts(client):
    metrics = client.get("/actuator/prometheus").read().decode()
    patterns = {
        "select_for_update": r'^booking_trip_lock_wait_seconds_count\{[^}]*operation="create"[^}]*\} (\S+)',
        "conditional_updates": r'^booking_trip_conditional_update_seconds_count(?:\{[^}]*\})? (\S+)',
    }
    return {name: int(float(match[1])) for name, pattern in patterns.items()
            if (match := re.search(pattern, metrics, re.MULTILINE))}


def burst(client, trip_id, tokens, count):
    def remaining():
        trip = json.loads(client.get(f"/api/trips/{trip_id}").read())
        if trip["status"] != "SCHEDULED" or trip["vehicle"]["seatCapacity"] != 40:
            raise RuntimeError("Expected a generated 40-seat trip")
        return trip["availableSeats"]

    if remaining() != 40:
        raise RuntimeError(f"Trip {trip_id} has already been used. Seed fresh test data.")
    payload = json.dumps(dict(tripId=trip_id, quantity=1, passengerName="Burst", passengerPhone="0901234567"))
    before = statement_counts(client)

    def book(i):
        headers = {"Authorization": f"Bearer {tokens[i % len(tokens)]}", "Content-Type": "application/json"}
        response = client.post("/api/bookings", body=payload, headers=headers)
        body = json.loads(response.read())
        elapsed = time.perf_counter() - start
        if response.status_code == 201:
            return "created", elapsed, body["id"]
        if response.status_code == 409 and body.get("error") == "INSUFFICIENT_SEATS":
            return "sold_out", elapsed, None
        return str(response.status_code), elapsed, None

    # Measure from the same release time, including client-side scheduling.
    jobs = [gevent.spawn(book, i) for i in range(count)]
    start = time.perf_counter()
    gevent.joinall(jobs, raise_error=True)
    results = [job.get() for job in jobs]
    times = sorted(t for _, t, _ in results)
    statuses = Counter(status for status, _, _ in results)
    created = {booking_id for _, _, booking_id in results if booking_id is not None}
    after = statement_counts(client)
    left = remaining()
    if statuses["created"] != len(created) or len(created) + left != 40:
        raise RuntimeError(f"Booking/seat mismatch on trip {trip_id}: {statuses}, seats left {left}")
    return dict(trip_id=trip_id, requests=count, statuses=dict(statuses), seats_left=left,
                **{name: after[name] - before[name] for name in before.keys() & after.keys()},
                rps=round(count / times[-1], 2), success_rps=round(len(created) / times[-1], 2),
                p95_ms=round(times[math.ceil(0.95 * count) - 1] * 1000, 2),
                sellout_ms=round(max(t for s, t, _ in results if s == "created") * 1000, 2) if left == 0 else None,
                unexpected_pct=100 * (count - statuses["created"] - statuses["sold_out"]) / count)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--generated", type=Path, default=Path(__file__).resolve().parents[1] / "datasets/generated")
    parser.add_argument("--port", type=int, default=8085)
    args = parser.parse_args()
    trips = json.loads((args.generated / "large_dataset_manifest.json").read_text())["hot_trip_ids"]
    tokens = json.loads((args.generated / "tokens.json").read_text())
    if len(trips) < 5 or not tokens:
        raise RuntimeError("Generate at least five hot trips and load-test accounts")
    client = HTTPClient("127.0.0.1", port=args.port, concurrency=1000, network_timeout=20)
    try:
        for run, trip_id in enumerate(trips[1:5]):
            print(json.dumps({"run": run, **burst(client, trip_id, tokens, 1000)}), flush=True)
    finally:
        client.close()

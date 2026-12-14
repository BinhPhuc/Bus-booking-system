"""Keep four users booking/cancelling on B. Run with 4 users, then 404 to add 400 writers on A."""
import itertools
import json
import os
from pathlib import Path

from locust import HttpUser, between, task

tokens = json.loads(Path(os.environ["BUSBOOKING_TOKENS"]).read_text())
hot_trip_id = int(os.environ["TRIP_A"])
other_trip_id = int(os.environ["TRIP_B"])
if hot_trip_id == other_trip_id or len(tokens) < 404:
    raise ValueError("Expected two distinct trips and at least 404 test accounts")
other_tokens = itertools.cycle(tokens[:4])
hot_tokens = itertools.cycle(tokens[4:])


def book(user, trip_id, name):
    with user.client.post(
        "/api/bookings", name=name, headers=user.headers, timeout=15, catch_response=True,
        json=dict(tripId=trip_id, passengerName="Isolation", passengerPhone="0901234567", quantity=1),
    ) as response:
        if response.status_code != 201:
            response.failure(f"HTTP {response.status_code}")
            return None
        return response.json()["id"]


class OtherTripUser(HttpUser):
    fixed_count = 4
    wait_time = between(0.2, 0.6)

    def on_start(self):
        self.headers = {"Authorization": f"Bearer {next(other_tokens)}"}
        self.booking_id = None

    @task
    def book_and_cancel(self):
        # Retry a rejected cancellation before buying another seat.
        if self.booking_id is None:
            self.booking_id = book(self, other_trip_id, "POST booking B")
        if self.booking_id is not None:
            with self.client.delete(
                f"/api/bookings/{self.booking_id}", name="DELETE booking B",
                headers=self.headers, timeout=15, catch_response=True,
            ) as response:
                if response.status_code == 200 and response.json()["status"] == "CANCELLED":
                    self.booking_id = None
                else:
                    response.failure(f"HTTP {response.status_code}")


class HotTripUser(HttpUser):
    wait_time = between(0.2, 0.6)

    def on_start(self):
        self.headers = {"Authorization": f"Bearer {next(hot_tokens)}"}

    @task
    def create_booking(self):
        book(self, hot_trip_id, "POST booking A")

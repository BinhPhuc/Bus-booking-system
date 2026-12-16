"""Offline checks for the six self-contained notebooks. No services or HTTP traffic."""

import ast
import asyncio
import hashlib
import json
import tempfile
import unittest
from collections import Counter
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import AsyncMock, patch

from combine_results import LEVELS, PAIRS


def scripts(item):
    path = Path(__file__).parent / item / f"{item}-before-after.ipynb"
    cells = json.loads(path.read_text(encoding="utf-8"))["cells"]
    result = {}
    for cell in cells:
        if cell["cell_type"] != "code":
            continue
        source = "".join(cell["source"])
        if source.startswith("%%writefile "):
            title, body = source.split("\n", 1)
            name = title.split()[1]
            if name.endswith(".py"):
                ast.parse(body)
            if name != "scenario.py":
                result[name] = body
        else:
            ast.parse(source)
            if cell["id"].endswith("-02"):
                result["timing"] = next(line for line in source.splitlines() if line.startswith("CONFIG.update("))
    return result


class CommonWorkloadTest(unittest.TestCase):
    def test_notebooks_share_the_same_protocol(self):
        reference = scripts("A1")
        self.assertEqual(reference["timing"], "CONFIG.update(warmup=15, repeat=3, seconds=60)")
        for item in PAIRS:
            with self.subTest(item=item):
                actual = scripts(item)
                self.assertEqual(actual.keys(), reference.keys())
                for name in reference:
                    self.assertTrue(reference[name] == actual[name], f"{item}: {name} differs from A1")

    def test_protocol_uses_real_manifest_hashes_including_requirements(self):
        sources = scripts("A1")
        scope = {}
        with patch.dict("sys.modules", infra=SimpleNamespace(CLOCK=lambda: 0)):
            exec(sources["common_workload.py"], scope)
        config = dict(workload=scope["PROFILE"], warmup=15, repeat=3, seconds=60)
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            for name, body in sources.items():
                if name != "timing":
                    (root / name).write_text(body, encoding="utf-8")
            (root / "scenario.py").write_text("pass")

            def protocol():
                hashes = scope["artifact_hashes"](root)
                self.assertIn("requirements.txt", hashes)
                return scope["protocol_id"](dict(config=config, hashes=hashes))

            baseline = protocol()
            for name in ("scenario.py", "before.jar", "b3.patch"):
                (root / name).write_text("different experiment")
            self.assertEqual(baseline, protocol())
            (root / "requirements.txt").write_text("different dependencies")
            self.assertNotEqual(baseline, protocol())

    def test_b3_embeds_a_verified_patch_for_the_after_jar(self):
        path = Path(__file__).parent / "B3" / "B3-before-after.ipynb"
        cells = {c["id"]: "".join(c["source"]) for c in json.loads(path.read_text())["cells"]}
        cfg, _ = json.JSONDecoder().raw_decode(cells["b3-02"].split("CONFIG = ", 1)[1])
        _, before, after = cfg["pairs"][0]
        self.assertEqual(before, after)
        self.assertRegex(before, r"^[a-f0-9]{40}$")
        patch_lines = next(node for node in ast.walk(ast.parse(cells["b3-patch"])) if isinstance(node, ast.List))
        body = "".join(ast.literal_eval(patch_lines)).encode("utf-8")
        self.assertEqual(hashlib.sha256(body).hexdigest(), cfg["patch_sha256"])
        self.assertIn(b"RedisReadCircuit.java", body)
        self.assertNotIn(b"AuthRequestRateLimiter.java", body)

    def test_b3_records_transitions_even_across_log_reads(self):
        path = Path(__file__).parent / "B3" / "B3-before-after.ipynb"
        code = next("".join(c["source"]) for c in json.loads(path.read_text())["cells"] if c["id"] == "b3-04")
        scope, checks, transitions = {}, {}, []
        with patch.dict("sys.modules", measure=SimpleNamespace(save_csv=lambda path, rows: transitions.extend(rows))):
            exec(code.split("\n", 1)[1], scope)

        def record(previous, state):
            message = f"Redis read circuit: State transition from {previous} to {state}"
            return json.dumps({"@timestamp": "test", "message": message}) + "\n"

        opening = record("CLOSED", "OPEN")
        with tempfile.TemporaryDirectory() as folder:
            log = Path(folder) / "a.log"
            log.touch()

            async def window(phase, vu, action, run, seconds):
                with log.open("a") as stream:
                    if phase == "timeout":
                        stream.write(opening[:50] if run == 1 else opening[50:])
                    if phase == "recovery" and run == 1:
                        stream.write(record("OPEN", "HALF_OPEN") + record("HALF_OPEN", "CLOSED"))

            trial = SimpleNamespace(
                variant="400", run=Path(folder), out=Path(folder), after=True,
                config=dict(warmup=15, seconds=60, repeat=2), window=window,
                runs=[{"fallback_count": 0}], procs={"redis": SimpleNamespace(send_signal=lambda sig: None)},
                start_redis=AsyncMock(), stop=lambda service: None, audit=lambda: 0,
                record=lambda name, **values: checks.update({name: values}),
            )
            asyncio.run(scope["scenario"](trial))
        self.assertEqual([event["state"] for event in transitions], ["OPEN", "HALF_OPEN", "CLOSED"])
        self.assertTrue(checks["circuit_400"]["opened"])
        self.assertTrue(checks["circuit_400"]["recovered"])
        self.assertTrue(checks["circuit_400"]["metrics_available"])

    def test_burst_only_exempts_confirmed_sold_out_responses(self):
        scope = {}
        with patch.dict("sys.modules", infra=SimpleNamespace(Lab=object, CLOCK=lambda: 0, API=""),
                        aiohttp=SimpleNamespace(), psutil=SimpleNamespace()):
            exec(scripts("A3")["measure.py"], scope)
        trial = scope["Trial"]()
        trial.events = []
        response = SimpleNamespace(status=409, headers={}, read=AsyncMock())
        client = SimpleNamespace(request=lambda *args, **kwargs: context)
        context = AsyncMock()
        context.__aenter__.return_value = response
        trial.client = client
        response.read.return_value = b'{"error":"INSUFFICIENT_SEATS"}'
        asyncio.run(trial.request("burst", "/bookings", expected=201, shape="book"))
        events = [("burst", 201, 100, 10, True, False)] * 40 + trial.events * 960
        result = scope["describe"](events, 1)
        self.assertEqual(result["error_pct"], 0)
        self.assertEqual(result["sold_out_409"], 960)
        self.assertEqual(result["ok"], 40)
        self.assertEqual(result["p95_ok_ms"], 100)
        response.read.return_value = b'{"error":"OTHER_CONFLICT"}'
        asyncio.run(trial.request("burst", "/bookings", expected=201, shape="book"))
        response.status = 503
        asyncio.run(trial.request("burst", "/bookings", expected=201, shape="book"))
        result = scope["describe"](trial.events[1:], 1)
        self.assertEqual(result["error_pct"], 100)
        self.assertEqual(result["other_error_pct"], 50)
        self.assertEqual(result["http_503_pct"], 50)

    def test_outbox_deadline_separates_queued_and_missing_mail(self):
        path = Path(__file__).parent / "B1" / "B1-before-after.ipynb"
        code = next("".join(c["source"]) for c in json.loads(path.read_text())["cells"] if c["id"] == "b1-04")
        scope = {}
        clock = iter([0, 601, 601])
        with patch.dict("sys.modules", infra=SimpleNamespace(CLOCK=lambda: next(clock)),
                        measure=SimpleNamespace(percentile=lambda times: None)):
            exec(code.split("\n", 1)[1], scope)
        recorded = {}
        trial = SimpleNamespace(variant="hang", outbox=True, mail=SimpleNamespace(receipts=[]),
                                load=AsyncMock(), runs=[], record=lambda name, **kv: recorded.update(kv),
                                rows=lambda sql, params: [("waiting", 1)] if "JOIN" in sql else [("waiting",), ("missing",)])
        asyncio.run(scope["scenario"](trial))
        self.assertEqual(recorded["missing"], 1)
        self.assertEqual(recorded["queued_unreceived"], 1)
        self.assertFalse(recorded["drain_completed"])
        self.assertIsNone(recorded["drain_seconds"])

    def test_rotating_actions_and_summary(self):
        shared = {}
        with patch.dict("sys.modules", infra=SimpleNamespace(CLOCK=lambda: 0)):
            exec(scripts("A1")["common_workload.py"], shared)
        profile = shared["PROFILE"]
        self.assertEqual(profile["levels"], LEVELS)
        self.assertEqual(Counter(profile["cycle"]), dict(search_hot=4, search_many=4, history=3,
                                                       locations=3, detail=3, booking=2, register=1))

        actions = Counter()

        async def request(op, *args, **kwargs):
            actions[op] += 1
            if op == "register":
                trial.mail.receipts.append((kwargs["body"]["email"], 0))

        async def cycle(i, pending, trip):
            self.assertEqual(trip, 42)
            actions["book"] += 1
            actions["cancel"] += 1

        async def load(name, vu, mixed):
            # Exercise one rotation using fakes. No clock, network or load generator.
            for k in range(20):
                await mixed(3, k)
            trial.runs = [dict(op=op, ok=n) for op, n in actions.items()]

        trial = SimpleNamespace(hot=[42], detail=123, search=str, load=load, request=request, cycle=cycle,
                                outbox=False, mail=SimpleNamespace(sent={}, receipts=[]), audit=lambda: 0,
                                record=lambda key, **values: self.assertTrue(values["verified"]),
                                rows=lambda sql, args: [(a,) for a in trial.mail.sent] if "email" in sql else [(2, 2)])
        asyncio.run(shared["common"](trial, LEVELS[0]))
        self.assertEqual(sum(actions.values()), 22)

        manifest = dict(config=dict(item="B2", pairs=[("principal", "a", "a")], repeat=3),
                        protocol="test", anchor="test", cpu_model="test", cpus=4)
        runs, checks = [], []
        for vu in LEVELS:
            for side in ("before", "after"):
                checks.append(dict(pair="principal", side=side, check=f"common_{vu}", verified=True))
                for index, number in enumerate([999, 1, 2, 3]):
                    runs.append(dict(pair="principal", side=side, vu=vu, scenario=profile["id"], op="ALL",
                                     run=index, network_errors=0, ok=1, **dict.fromkeys(shared["METRICS"], number)))
        runs[1]["p95_ok_ms"] = None
        rows = shared["common_rows"](manifest, runs, checks)
        self.assertEqual(len(rows), len(LEVELS))
        self.assertEqual(rows[0]["before_rps"], 2)
        self.assertIsNone(rows[0]["before_p95_ok_ms"])
        self.assertIn("missing_p95_ok_ms", rows[0]["warnings"])
        self.assertEqual(rows[0]["after_p95_ok_ms"], 2)


if __name__ == "__main__":
    unittest.main()

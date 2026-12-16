"""Ghép ZIP từ các notebook A1–B3. Chỉ đọc kết quả đã có, không chạy benchmark."""

import argparse
import csv
import hashlib
import io
import json
from pathlib import Path
from zipfile import ZipFile

PAIRS = {
    "A1": ("catalog", "history"),
    "A2": ("cache",),
    "A3": ("contention",),
    "B1": ("outbox",),
    "B2": ("principal",),
    "B3": ("redis_read_breaker",),
}
LEVELS = [20, 100, 400]


def load_zip(path):
    with ZipFile(path) as archive:
        manifest = json.loads(archive.read("manifest.json"))
        rows = list(csv.DictReader(io.StringIO(archive.read("common.csv").decode())))
    cfg = manifest["config"]
    item = cfg["item"]
    if not manifest["complete"] or item not in PAIRS:
        raise ValueError(f"{path}: kết quả chưa hoàn chỉnh hoặc sai mục")
    if (cfg["workload"]["levels"] != LEVELS or cfg["workload"]["id"] != "bus-mixed-v1"
            or (cfg["warmup"], cfg["repeat"], cfg["seconds"]) != (15, 3, 60)):
        raise ValueError(f"{path}: cấu hình tải không đúng bản đo chính thức")
    versions = {pair: (a, b) for pair, a, b in cfg["pairs"]}
    expected = {(pair, vu) for pair in PAIRS[item] for vu in LEVELS}
    actual = {(r["pair"], int(r["vu"])) for r in rows}
    if actual != expected or len(rows) != len(expected):
        raise ValueError(f"{path}: thiếu hoặc trùng cặp và mức tải")
    arms = manifest["arms"]
    if item == "B3":
        patch = cfg.get("patch_sha256")
        if (not patch or manifest["hashes"].get("b3.patch") != patch
                or any(a.get("patch_sha256") != (patch if a["side"] == "after" else None) for a in arms)):
            raise ValueError(f"{path}: không xác minh được bản vá B3")
    fixture = arms[0]["fixture"]
    if any(a["fixture"] != fixture or a["counts"] != arms[0]["counts"] for a in arms):
        raise ValueError(f"{path}: dữ liệu giữa các lần đo không khớp")
    # Keep results from different environments identifiable even in a single table.
    env = {k: manifest[k] for k in ("cpu_model", "cpus", "ram_gb", "java", "python", "redis", "dependencies")}
    env["postgres"] = arms[0]["postgres"]
    machine = hashlib.sha256(json.dumps(env, sort_keys=True).encode()).hexdigest()[:10]
    for r in rows:
        if (r["item"] != item or r["protocol"] != manifest["protocol"]
                or r["workload"] != cfg["workload"]["id"] or r["anchor"] != manifest["anchor"]
                or (r["before_sha"], r["after_sha"]) != versions[r["pair"]]
                or r["after_patch_sha256"] != cfg.get("patch_sha256", "")
                or r["before_runs"] != "3" or r["after_runs"] != "3"):
            raise ValueError(f"{path}: common.csv không khớp manifest")
        r.update(machine=machine, fixture=fixture, source=path.name)
    return rows


def combine(paths):
    items = set()
    result = []
    for path in paths:
        rows = load_zip(path)
        item = rows[0]["item"]
        if item in items:
            raise ValueError(f"{item}: chỉ chọn một ZIP cho mỗi mục")
        if result and rows[0]["protocol"] != result[0]["protocol"]:
            raise ValueError(f"{path}: khác mã hoặc thông số workload, không thể ghép")
        items.add(item)
        result.extend(rows)
    return sorted(result, key=lambda r: (int(r["vu"]), r["item"], r["pair"]))


def render(rows):
    def value(r, side, metric):
        raw = r[side + "_" + metric]
        return f"{float(raw):.2f}" if raw else "—"

    lines = [
        "# Tổng hợp cải tiến hệ thống đặt vé",
        "",
        "Mỗi ô ghi **trước → sau**, trung vị 3 lượt đo khi Redis và SMTP hoạt động bình thường. "
        "p95 thành công tính trên các phản hồi đạt kỳ vọng. Tỷ lệ lỗi đã gồm 503. "
        "Dấu — biểu thị thiếu số liệu.",
        "",
        "So sánh hai vế của từng dòng. Xem riêng các ca sự cố, tranh ghế và kiểm tra nghiệp vụ trong ZIP. "
        "B2 dùng cùng JAR với TTL 0 và 60 giây.",
    ]
    missing = sorted(set(PAIRS) - {r["item"] for r in rows})
    if missing:
        lines += ["", "**Chưa có kết quả** cho " + ", ".join(missing) + "."]
    if len({(r["machine"], r["fixture"], r["anchor"]) for r in rows}) > 1:
        lines += ["", "**Khác môi trường hoặc dữ liệu giữa các phiên.** "
                  "Kiểm tra machine, fixture và anchor trong CSV trước khi so sánh số tuyệt đối."]
    for vu in LEVELS:
        lines += ["", f"## {vu} VU", "",
                  "| Mục | Phiên bản | RPS | RPS thành công | p95 (ms) | p95 thành công (ms) | Lỗi (%) | 503 (%) | SELECT/req | Kiểm tra |",
                  "|---|---|---:|---:|---:|---:|---:|---:|---:|---|"]
        for r in rows:
            if int(r["vu"]) != vu:
                continue
            version = r["before_sha"][:7] + " → " + r["after_sha"][:7]
            if r["item"] == "B2":
                version += " (TTL 0 → 60s)"
            if r["after_patch_sha256"]:
                version += " + B3 " + r["after_patch_sha256"][:12]
            fields = [r["item"] + " · " + r["pair"], version]
            for metric in ("rps", "ok_rps", "p95_ms", "p95_ok_ms", "error_pct", "http_503_pct", "selects_per_req"):
                fields.append(" → ".join(value(r, s, metric) for s in ("before", "after")))
            fields.append(r["warnings"] or "Đạt")
            lines.append("| " + " | ".join(fields) + " |")
    return "\n".join(lines) + "\n"


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("zip", type=Path, nargs="+", help="ZIP kết quả, mỗi mục một file")
    parser.add_argument("--out", type=Path, default=Path("phase2-summary"))
    args = parser.parse_args()
    rows = combine(args.zip)
    args.out.mkdir(parents=True, exist_ok=True)
    with (args.out / "summary.csv").open("w", encoding="utf-8-sig", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=rows[0])
        writer.writeheader()
        writer.writerows(rows)
    (args.out / "summary.md").write_text(render(rows), encoding="utf-8")
    print(f"Đã ghi {len(rows)} dòng vào {args.out}/summary.csv và {args.out}/summary.md")

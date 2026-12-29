"""Compare two CampusLatencyProbe JSON files after checking inputs and response fingerprints."""
import argparse
import json
import math
from pathlib import Path
from statistics import median


SCENARIOS = ("workspace", "preflight-1", "preflight-25", "preflight-100")


def samples(data, scenario):
    rows = [r for r in data["runs"] if r["scenario"] == scenario]
    if len(rows) < 2 or [r["sample"] for r in rows] != list(range(len(rows))):
        raise ValueError(f"{scenario} has missing samples")
    if any(r["statements"] < 1 or r["ms"] <= 0 for r in rows):
        raise ValueError("Check performance_schema statement digests and request timing")
    return [r["ms"] for r in rows], [r["statements"] for r in rows]


def stats(timings):
    series = sorted(timings[1:])  # First request is reported separately.
    return median(series), series[math.ceil(len(series) * 0.95) - 1]


def compare(before, after):
    for key in ("rows", "logicalCPUs", "maxHeap", "mysql", "bufferPool", "checksums"):
        if before[key] != after[key]:
            raise ValueError(f"Mismatch in {key} between runs")
    if set(before["checksums"]) != set(SCENARIOS):
        raise ValueError("Missing business result checksums")
    data = {}
    for key in SCENARIOS:
        a, b = samples(before, key), samples(after, key)
        data[key] = (a, b)
    if "navigation" in before or "navigation" in after:
        if before["navigation"]["chromium"] != after["navigation"]["chromium"]:
            raise ValueError("Different Chromium builds")
        data["navigation"] = tuple((arm["navigation"]["ms"], []) for arm in (before, after))
    count = len(data["workspace"][0][0])
    if any(len(times) != count for pair in data.values() for times, _ in pair):
        raise ValueError("Different sample counts or incomplete run")
    print(f"{count - 1} warm samples per arm. Times in ms. All business fingerprints match.")
    print("| Scenario | First | Median | P95 | Median ratio | SQL median |")
    print("| --- | ---: | ---: | ---: | ---: | ---: |")
    for key, ((old, old_sql), (new, new_sql)) in data.items():
        m0, p0 = stats(old)
        m1, p1 = stats(new)
        sql = f"{median(old_sql[1:]):g} → {median(new_sql[1:]):g}" if old_sql else "—"
        print(f"| {key} | {old[0]:.2f} → {new[0]:.2f} | {m0:.2f} → {m1:.2f} | "
              f"{p0:.2f} → {p1:.2f} | {m0/m1:.2f}× | {sql} |")
    for key in ("workspaceBurst", "preflightBurst", "workspaceStress"):
        for label, arm in (("before", before), ("after", after)):
            if key not in arm:
                continue
            result = arm[key]
            n = result["parallel"]
            if len(result["ms"]) != n or result["reports"] != result["size"] * n:
                raise ValueError(f"Incomplete {key} in {label}")
            print(f"{label} {key} · {n} requests · last completion {max(result['ms']):.2f} ms "
                  f"· {result['reports']} reports · {result['notices']} notices")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("before", type=Path)
    parser.add_argument("after", type=Path)
    args = parser.parse_args()
    compare(json.loads(args.before.read_text(encoding="utf-8")), json.loads(args.after.read_text(encoding="utf-8")))

"""Validate aggregate CampusHttpIT results and optionally render the per-minute trend. No dependencies."""
import argparse
import json
import math
from pathlib import Path


def require(condition, message):
    if not condition:
        raise ValueError(message)


def validate(phase):
    c, s, v = phase["client"], phase["server"], phase["verified"]
    name, n, wins = c["phase"], c["iterations"], c["enrolled"]
    require(10 <= c["seconds"] <= 3600 and c["elapsedMs"] >= c["seconds"] * 1000, f"{name}: duration")
    require(c["checks"]["fails"] == c["failureRate"] == 0, f"{name}: client errors")
    require(n >= c["users"] and wins > 0 and n == wins+c["full"] and wins == c["released"], f"{name}: writes")
    # Successful cycles make 7 requests, full courses only 4. Retries never create a second receipt.
    require(c["requests"] == c["checks"]["passes"] == 4*n+3*wins, f"{name}: request count")
    for key, expected in (("enrollMs", n), ("dropMs", wins), ("retryMs", n+wins),
                          ("readMs", 2*n+wins), ("latencyMs", c["requests"])):
        require(c[key]["count"] == expected, f"{name}: missing {key} samples")
    require(v["receipts"] == {"participants": c["users"], "wins": wins, "drops": wins,
                               "total": n+wins, "refused": c["full"]}, f"{name}: database receipts")
    require(v["newNotices"] == 2*wins and v["remaining"] == 0, f"{name}: notifications or residual seats")
    require(s["invalidSeatSamples"] == 0 and s["peakSeatsPerCourse"] <= c["capacityPerCourse"],
            f"{name}: inconsistent seats")
    require(s["peakActive"] <= s["poolLimit"] and s["samples"] >= c["seconds"], f"{name}: sampling coverage")
    require(sum(w["count"] for w in c["minutes"]) + c["drainRequests"] == c["requests"], f"{name}: time buckets")
    require([w["seconds"] for w in c["minutes"]] == [min(60,c["seconds"]-i) for i in range(0,c["seconds"],60)],
            f"{name}: missing windows")
    for w in [*c["minutes"], c["latencyMs"]]:
        require(w["count"] > 0 and 0 <= w["med"] <= w["p(95)"] <= w["p(99)"] <= w["max"] < math.inf,
                f"{name}: invalid latency distribution")
    locks = s["innodb"]
    require(locks["lock_deadlocks"] == locks["lock_timeouts"] == 0, f"{name}: lock errors")
    snapshots = s["checkpoints"]
    require(len(snapshots) >= 2 and snapshots[0]["elapsedMs"] == 0 and
            snapshots[-1]["elapsedMs"] >= c["seconds"] * 1000, f"{name}: incomplete observer")
    for a, b in zip(snapshots, snapshots[1:]):
        require(all(b[k] >= a[k] for k in a), f"{name}: counters reset")
    for key, expected in (("samples",s["samples"]), ("lockQueueSum",sum(s["waitingTransactionSamples"].values())),
                          ("waitCount",locks["lock_row_lock_waits"]), ("waitMs",locks["lock_row_lock_time"])):
        require(snapshots[-1][key]-snapshots[0][key] == expected, f"{name}: {key} mismatch")


def summarize(report):
    rows = report["phases"]
    controls = ["hot1","spread1","spread2","hot2"]
    names = [row["client"]["phase"] for row in rows]
    require(names in (["soak"],controls,["soak"]+controls), "Expected soak and/or both pairs of lock controls")
    for row in rows:
        validate(row)
    if "hot1" in names:
        stages = [row["client"] for row in rows[-4:]]
        require(len({(p["users"],p["seconds"]) for p in stages}) == 1, "Different control settings")
        for stage, width in zip(stages,(1,8,8,1)):
            require(stage["courses"] == width and stage["users"] == stage["capacityPerCourse"] and stage["full"] == 0,
                    "Control should be capacity-independent")
    print("Phase       requests    req/s  P95(ms)   pairs  waits/1k writes   ms/wait  JDBC peak")
    for row in rows:
        c, s = row["client"], row["server"]
        waits = s["innodb"]["lock_row_lock_waits"]
        delay = s["innodb"]["lock_row_lock_time"]
        mean = f"{delay/waits:.2f}" if waits else "n/a"
        print(f"{c['phase']:<10} {c['requests']:>9} {c['requestsPerSecond']:>8.2f} {c['latencyMs']['p(95)']:>8.2f}"
              f" {c['enrolled']:>7} {waits*1000/(c['iterations']+c['released']):>16.2f} {mean:>9} {s['peakJdbcQueue']:>10}")


def chart(phase, path):
    c = phase["client"]
    windows = c["minutes"]
    require(c["phase"] == "soak" and len(windows) >= 2, "Trend chart needs more than one minute")
    require(all(w["seconds"] == 60 for w in windows), "Use whole minutes for the chart")
    svg = ['<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1000 485" role="img" aria-labelledby="title desc">',
           '<title id="title">持续选退课测试的吞吐与延迟</title>',
           '<desc id="desc">每分钟完成请求数除以 60，及该分钟内完成请求的第 95 百分位耗时。两图均从零起算。</desc>',
           '<rect width="1000" height="485" fill="#f7f9fc" rx="14"/>',
           '<g font-family="Segoe UI,Microsoft YaHei,PingFang SC,sans-serif" fill="#203650">']
    def text(x, y, label, size=16, anchor="start", color="#203650"):
        svg.append(f'<text x="{x}" y="{y}" text-anchor="{anchor}" font-size="{size}" fill="{color}">{label}</text>')
    text(32, 40, f"持续选退课　{c['users']} 个学生会话，{c['capacityPerCourse']} 个名额", 23)
    text(965, 40, f"每点 1 分钟　共 {len(windows)} 分钟", 17, "end", "#526378")
    panels = [(100, "每秒完成请求数", "#1252bd", [w["count"]/60 for w in windows]),
              (300, "请求耗时 P95（毫秒）", "#087966", [w["p(95)"] for w in windows])]
    for top, title, color, values in panels:
        top_value = max(1, max(values))
        unit = 10**math.floor(math.log10(top_value))
        ceiling = math.ceil(top_value*2/unit)*unit/2
        text(32, top-24, title, 18, color=color)
        text(960, top-24, f"最低 {min(values):,.1f}　最高 {max(values):,.1f}", 16, "end", color)
        for frac in (0,0.5,1):
            y = top+118*(1-frac)
            svg.append(f'<path stroke="#cbd7e7" d="M92 {y}H953"/>')
            text(82, y+5, f"{ceiling*frac:g}", 15, "end")
        points = []
        for i, value in enumerate(values):
            x = round(92+861*i/(len(values)-1),1)
            y = round(top+118*(1-value/ceiling),1)
            points.append(f"{x},{y}")
            svg.append(f'<circle cx="{x}" cy="{y}" r="3.5" fill="{color}"/>')
            if i in (0,len(values)-1) or ((i+1)%5==0 and i<len(values)-2):
                text(x,top+141,i+1,15,"middle")
        svg.append(f'<polyline points="{" ".join(points)}" stroke="{color}" stroke-width="2.8" fill="none"/>')
    text(500, 471, "测试时间（分钟）", 16, "middle", "#526378")
    path.write_text("\n".join(svg+["</g></svg>"])+"\n", encoding="utf-8", newline="\n")


def main():
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument("report",type=Path)
    cli.add_argument("--chart",type=Path)
    args=cli.parse_args()
    report=json.loads(args.report.read_text(encoding="utf-8"))
    summarize(report)
    if args.chart:
        chart(report["phases"][0],args.chart)


if __name__ == "__main__":
    main()

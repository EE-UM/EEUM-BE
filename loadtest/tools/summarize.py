#!/usr/bin/env python3
"""측정 1회 결과 디렉터리를 읽어 results.md 에 옮길 한 줄 요약과 유효성 검사를 출력한다.

사용: summarize.py loadtest/results/<라벨>
"""
import csv
import json
import re
import sys
from datetime import datetime
from pathlib import Path


def metric(m, name, scenario):
    return m.get(f"{name}{{scenario:{scenario}}}", {})


def main():
    out = Path(sys.argv[1])
    m = json.loads((out / "summary.json").read_text())["metrics"]
    gc = json.loads((out / "gc.json").read_text())
    meta = json.loads((out / "meta.json").read_text())
    ms = datetime.fromisoformat(meta["measure_start"].replace("Z", "+00:00"))
    me = datetime.fromisoformat(meta["measure_end"].replace("Z", "+00:00"))

    # 앱 CPU (측정 구간만)
    cpus = []
    for row in csv.reader((out / "docker-stats.csv").open()):
        if len(row) < 2 or not row[1].endswith("%"):
            continue
        ts = datetime.fromisoformat(row[0].replace("Z", "+00:00"))
        if ms <= ts < me:
            cpus.append(float(row[1].rstrip("%")))

    # k6 프로세스 CPU = (user + sys) / real  (macOS /usr/bin/time -l)
    t = (out / "k6-time.txt").read_text()
    real, user, sys_ = (float(x) for x in re.search(r"([\d.]+) real\s+([\d.]+) user\s+([\d.]+) sys", t).groups())
    k6_cpu = (user + sys_) / real * 100

    result = {"label": out.name, "paths": {}}
    for path in ("web", "api"):
        sc = f"{path}_measure"
        d = metric(m, "http_req_duration", sc)
        if not d:
            continue
        reqs = metric(m, "http_reqs", sc).get("count", 0)
        result["paths"][path] = {
            "rps_actual": round(reqs / gc["window_minutes"] / 60, 2),
            "p50_ms": round(d["med"], 1),
            "p95_ms": round(d["p(95)"], 1),
            "p99_ms": round(d["p(99)"], 1),
            "max_ms": round(d["max"], 1),
            "failed_rate": metric(m, "http_req_failed", sc).get("value"),
            "dropped": metric(m, "dropped_iterations", sc).get("count", 0),
            "bytes_per_req": round(metric(m, "data_received", sc).get("count", 0) / reqs) if reqs else None,
        }
    jvm = json.loads((out / "jvm.json").read_text())
    result["oom"] = not jvm["running_after"]
    result["oom_at_uptime_s"] = jvm["last_gc_uptime_s"] if result["oom"] else None
    result["gc"] = gc
    result["app_cpu_pct"] = {"avg": round(sum(cpus) / len(cpus), 1) if cpus else None, "max": max(cpus, default=None)}
    result["k6_cpu_pct_avg"] = round(k6_cpu, 1)

    # 유효성: dropped 0, 실패율 0, k6 CPU 여유 (호스트 10코어 기준 100% = 1코어)
    problems = []
    for path, r in result["paths"].items():
        if r["dropped"]:
            problems.append(f"{path}: dropped_iterations={r['dropped']}")
        if r["failed_rate"]:
            problems.append(f"{path}: http_req_failed={r['failed_rate']}")
    if result["oom"]:
        problems.append(f"OOM: JVM 종료 (마지막 GC 업타임 {jvm['last_gc_uptime_s']}s)")
    # 호스트 절전 등으로 k6 실행 시간이 계획(워밍업+측정)보다 30초 이상 길면 무효
    planned = meta.get("planned_s", 300)
    if real > planned + 30:
        problems.append(f"k6 실행 {real:.0f}s > 계획 {planned}s — 호스트 절전/정지 의심")
    if k6_cpu > 300:
        problems.append(f"k6 CPU {k6_cpu:.0f}% — 부하 발생기 포화 의심")
    result["valid"] = not problems
    result["problems"] = problems

    (out / "result.json").write_text(json.dumps(result, ensure_ascii=False, indent=2))
    print(json.dumps(result, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()

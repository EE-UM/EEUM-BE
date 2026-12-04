#!/usr/bin/env python3
"""G1 GC 로그(-Xlog:gc*:...:time,uptime,level,tags)에서 측정 구간만 잘라 집계한다.

사용: gc_summary.py <gc.log> <구간 시작 UTC ISO> <구간 끝 UTC ISO>
출력: JSON (분당 GC 횟수, 분당 pause 합, pause 종류별 횟수, GC 후 힙 최소/최대, 휴몽거스 원인 횟수)

읽는 줄 예시
  [2026-11-23T07:08:24.120+0000][1.234s][info][gc       ] GC(3) Pause Young (Normal) (G1 Evacuation Pause) 40M->12M(64M) 3.456ms
  [ ... ][gc] GC(9) Pause Young (Concurrent Start) (G1 Humongous Allocation) 90M->70M(128M) 5.1ms
  [ ... ][gc] GC(12) Pause Full (G1 Compaction Pause) 127M->100M(128M) 210.3ms
"""
import json
import re
import sys
from datetime import datetime, timezone

LINE = re.compile(
    r"^\[(?P<ts>[^\]]+)\]\[[\d.]+s\]\[info\]\[gc\s*\] GC\(\d+\) (?P<kind>Pause \w+)(?P<rest>.*?)"
    r" (?P<before>\d+)M->(?P<after>\d+)M\((?P<cap>\d+)M\) (?P<ms>[\d.]+)ms$"
)


def parse_ts(s):
    # 2026-11-23T07:08:24.120+0000
    return datetime.strptime(s, "%Y-%m-%dT%H:%M:%S.%f%z")


def main():
    path, start_s, end_s = sys.argv[1:4]
    start = datetime.fromisoformat(start_s.replace("Z", "+00:00"))
    end = datetime.fromisoformat(end_s.replace("Z", "+00:00"))
    minutes = (end - start).total_seconds() / 60

    pauses = []
    with open(path, encoding="utf-8", errors="replace") as f:
        for line in f:
            m = LINE.match(line.rstrip())
            if not m:
                continue
            ts = parse_ts(m["ts"])
            if start <= ts < end:
                pauses.append(m)

    by_kind = {}
    for m in pauses:
        by_kind.setdefault(m["kind"], []).append(float(m["ms"]))
    total_ms = sum(float(m["ms"]) for m in pauses)
    afters = [int(m["after"]) for m in pauses]
    out = {
        "window_minutes": round(minutes, 2),
        "gc_count": len(pauses),
        "gc_per_min": round(len(pauses) / minutes, 2) if minutes else None,
        "pause_ms_sum": round(total_ms, 2),
        "pause_ms_per_min": round(total_ms / minutes, 2) if minutes else None,
        "pause_ms_max": max((float(m["ms"]) for m in pauses), default=0),
        "by_kind": {k: {"count": len(v), "ms_sum": round(sum(v), 2), "ms_max": max(v)} for k, v in by_kind.items()},
        "humongous_triggered": sum(1 for m in pauses if "Humongous" in m["rest"]),
        "heap_after_gc_mb_min": min(afters, default=None),
        "heap_after_gc_mb_max": max(afters, default=None),
    }
    print(json.dumps(out, ensure_ascii=False))


if __name__ == "__main__":
    main()

#!/usr/bin/env python3
"""results/<접두어>-*-<회차>/result.json 을 조건별로 묶어 평균(최소~최대) 마크다운 표를 만든다.

사용: aggregate.py <접두어> [<접두어> ...]     예) aggregate.py base imp
- 라벨 끝의 "-<숫자>" 또는 "-<숫자>b" 를 회차로 보고 떼어 조건으로 묶는다.
- 유효(valid) 회차만 평균에 넣는다. OOM 회차 수는 따로 센다.
"""
import json
import re
import sys
from pathlib import Path

RESULTS = Path(__file__).resolve().parent.parent / "results"


def fmt(values, digits=1):
    if not values:
        return "미측정"
    avg = sum(values) / len(values)
    if len(values) == 1:
        return f"{avg:.{digits}f}"
    return f"{avg:.{digits}f} ({min(values):.{digits}f}~{max(values):.{digits}f})"


def main():
    groups = {}
    for prefix in sys.argv[1:]:
        for f in sorted(RESULTS.glob(f"{prefix}-*/result.json")):
            label = f.parent.name
            cond = re.sub(r"-\d+b?$", "", label)
            groups.setdefault(cond, []).append(json.loads(f.read_text()))

    print("| 조건 | 경로 | 유효/전체 | OOM | p50 ms | p95 ms | GC 횟수/분 | GC pause ms/분 | GC 후 힙 MB (최소~최대) | 앱 CPU % | 요청당 바이트 |")
    print("|---|---|---|---|---|---|---|---|---|---|---|")
    for cond, runs in groups.items():
        valid = [r for r in runs if r["valid"]]
        ooms = [r for r in runs if r.get("oom")]
        oom_txt = f"{len(ooms)} (" + ", ".join(f"{r['oom_at_uptime_s']:.0f}s" for r in ooms) + ")" if ooms else "0"
        paths = sorted({p for r in runs for p in r["paths"]})
        for path in paths:
            v = [r["paths"][path] for r in valid if path in r["paths"]]
            heap = [r["gc"] for r in valid if r["gc"]["heap_after_gc_mb_min"] is not None]
            heap_txt = (f"{min(g['heap_after_gc_mb_min'] for g in heap)}~{max(g['heap_after_gc_mb_max'] for g in heap)}"
                        if heap else "미측정")
            print(f"| {cond} | {path} | {len(valid)}/{len(runs)} | {oom_txt} "
                  f"| {fmt([x['p50_ms'] for x in v])} | {fmt([x['p95_ms'] for x in v])} "
                  f"| {fmt([r['gc']['gc_per_min'] for r in valid])} | {fmt([r['gc']['pause_ms_per_min'] for r in valid], 0)} "
                  f"| {heap_txt} | {fmt([r['app_cpu_pct']['avg'] for r in valid if r['app_cpu_pct']['avg'] is not None])} "
                  f"| {fmt([x['bytes_per_req'] for x in v if x['bytes_per_req']], 0)} |")


if __name__ == "__main__":
    main()

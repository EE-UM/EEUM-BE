#!/bin/bash
# S0: 부하 없는 상태의 힙 기본 사용량 (= 애플리케이션이 항상 들고 있는 live data)
# 앱 재시작 → 5분 대기(스케줄러·워밍업 안정화) → Full GC 강제 → 힙 사용량 기록
# 사용: loadtest/s0.sh <라벨>   결과: loadtest/results/<라벨>/
set -euo pipefail
cd "$(dirname "$0")"
OUT=results/${1:-s0}; rm -rf "$OUT"; mkdir -p "$OUT"
JCMD="docker exec eeum-loadtest-app jcmd 1"

docker restart eeum-loadtest-app > /dev/null
until [ "$(curl -s -o /dev/null -w '%{http_code}' localhost:18080/actuator/health)" = "200" ]; do sleep 1; done
sleep 300

$JCMD GC.heap_info 2>/dev/null | grep -v Picked > "$OUT/before-fullgc.txt"
$JCMD GC.run > /dev/null 2>&1
$JCMD GC.heap_info 2>/dev/null | grep -v Picked > "$OUT/after-fullgc.txt"
cp logs/gc-1.log "$OUT/gc.log"
# 마지막 Full GC 줄: "Pause Full (System.gc()) 70M->45M(128M)" 의 -> 뒤 값이 live data
grep -E "\[gc +\] .*Pause Full" "$OUT/gc.log" | tail -1 | tee "$OUT/fullgc-line.txt"
# 유휴 중(Full GC 전) GC 원인별 횟수
grep -E "\[gc +\] GC" "$OUT/gc.log" | grep -v "Pause Full" | sed -E 's/.*GC\([0-9]+\) //; s/ [0-9]+M->.*//; s/ [0-9.]+ms$//' \
    | sort | uniq -c | sort -rn > "$OUT/idle-gc-causes.txt"
cat "$OUT/idle-gc-causes.txt"

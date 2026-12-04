#!/bin/bash
# 측정 1회 실행: 앱 재시작(새 JVM) → k6 → GC 로그·CPU 수집 → 요약 출력
#
# 사용: loadtest/run.sh <라벨> [KEY=VALUE ...]
#   예) loadtest/run.sh web-n2000-r10-1 WEB_POST=1002000 WEB_RPS=10
#       loadtest/run.sh mixed-r10-1     API_RPS=20 WEB_POST=1002000 WEB_RPS=10
# 기본값: WARMUP=2m DURATION=3m (load.js 참고)
# 결과: loadtest/results/<라벨>/ (summary.json, k6.log, gc.log, gc.json, docker-stats.csv, k6-time.txt)
set -euo pipefail
cd "$(dirname "$0")"

LABEL=$1; shift
export WARMUP=2m DURATION=3m
for kv in "$@"; do export "$kv"; done

OUT=results/$LABEL
rm -rf "$OUT"; mkdir -p "$OUT"
to_sec() { case $1 in *m) echo $(( ${1%m} * 60 ));; *s) echo ${1%s};; *) echo "$1";; esac; }
W=$(to_sec "$WARMUP"); D=$(to_sec "$DURATION")

# 1) 새 JVM 으로 시작 — 이전 실행의 JIT·힙 상태가 섞이지 않게
docker restart eeum-loadtest-app > /dev/null
until [ "$(curl -s -o /dev/null -w '%{http_code}' localhost:18080/actuator/health)" = "200" ]; do sleep 1; done

# 2) 앱 CPU·메모리 2초 간격 기록 (앱 CPU 200% = 코어 2개 포화)
( while true; do
    echo "$(date -u +%Y-%m-%dT%H:%M:%SZ),$(docker stats --no-stream --format '{{.CPUPerc}},{{.MemUsage}}' eeum-loadtest-app)"
    sleep 2
  done ) > "$OUT/docker-stats.csv" &
STATS_PID=$!
# MySQL 컨테이너 CPU (DB 계층 포화 여부 판정용)
( while true; do
    echo "$(date -u +%Y-%m-%dT%H:%M:%SZ),$(docker stats --no-stream --format '{{.CPUPerc}}' eeum-loadtest-mysql-1)"
    sleep 2
  done ) > "$OUT/mysql-stats.csv" &
MYSQL_STATS_PID=$!
trap 'kill $STATS_PID $MYSQL_STATS_PID 2>/dev/null || true' EXIT

# 3) k6 실행. 측정 구간 = 시작 + WARMUP ~ + DURATION
T0=$(date -u +%s)
# 측정 종료 10초 전 스레드 덤프 (요청이 멈춘 원인 확인용: GC 정지인지, 커넥션 풀 대기인지)
( sleep $((W + D - 10)); docker exec eeum-loadtest-app jcmd 1 Thread.print > "$OUT/threads.txt" 2>&1 || true ) &
/usr/bin/time -l -o "$OUT/k6-time.txt" \
    k6 run --quiet --summary-export "$OUT/summary.json" k6/load.js > "$OUT/k6.log" 2>&1 || true
kill $STATS_PID $MYSQL_STATS_PID 2>/dev/null || true

iso() { date -u -r "$1" +%Y-%m-%dT%H:%M:%SZ; }
MS=$(iso $((T0 + W))); ME=$(iso $((T0 + W + D)))
echo "{\"measure_start\":\"$MS\",\"measure_end\":\"$ME\",\"planned_s\":$((W + D)),\"env\":\"$*\"}" > "$OUT/meta.json"

# 4) OOM 여부: JVM 이 ExitOnOutOfMemoryError 로 종료되면 컨테이너가 멈추고 /logs 에 힙 덤프가 남는다
RUNNING=$(docker inspect -f '{{.State.Running}}' eeum-loadtest-app)
OOM_AT=$(grep -E "\[gc +\] GC" logs/gc-1.log | tail -1 | sed -E 's/^\[[^]]+\]\[([0-9.]+)s\].*/\1/')
if [ -f logs/java_pid1.hprof ]; then
    echo "heap dump $(wc -c < logs/java_pid1.hprof) bytes (deleted; first dump kept in results/probe-web-n2000-r10/)" > "$OUT/heapdump.txt"
    rm -f logs/java_pid1.hprof
fi
echo "{\"running_after\": $RUNNING, \"last_gc_uptime_s\": $OOM_AT}" > "$OUT/jvm.json"
# 5) GC 로그에서 측정 구간만 집계
cp logs/gc-1.log "$OUT/gc.log"
# GC 로그를 복사한 뒤에 재기동한다 (재기동하면 같은 PID 1 로그가 로테이션된다)
[ "$RUNNING" = "true" ] || docker start eeum-loadtest-app > /dev/null
python3 tools/gc_summary.py "$OUT/gc.log" "$MS" "$ME" > "$OUT/gc.json"

# 6) 요약
python3 tools/summarize.py "$OUT"

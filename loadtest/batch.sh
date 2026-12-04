#!/bin/bash
# 여러 측정을 순서대로 실행한다. 각 줄: <라벨> [KEY=VALUE ...]
# 사용: loadtest/batch.sh <계획 파일>     (이미 result.json 이 있는 라벨은 건너뛴다 → 중단 후 재개 가능)
set -uo pipefail
cd "$(dirname "$0")"
while read -r label rest; do
    [ -z "$label" ] || [ "${label:0:1}" = "#" ] && continue
    if [ -f "results/$label/result.json" ]; then echo "skip $label"; continue; fi
    echo "=== $(date +%T) $label $rest"
    # shellcheck disable=SC2086
    ./run.sh "$label" $rest > /dev/null 2>&1 || echo "FAILED $label"
    python3 -c "
import json,sys
r=json.load(open('results/$label/result.json'))
p=' '.join(f\"{k}: p50={v['p50_ms']} p95={v['p95_ms']} rps={v['rps_actual']} drop={v['dropped']}\" for k,v in r['paths'].items())
g=r['gc']; o=' OOM@'+str(r['oom_at_uptime_s'])+'s' if r.get('oom') else ''; print(f\"    {p}{o} | gc/min={g['gc_per_min']} pause/min={g['pause_ms_per_min']}ms | cpu={r['app_cpu_pct']['avg']}% | valid={r['valid']}\")
" 2>/dev/null || echo "    (no result)"
done < "$1"
echo "=== done $(date +%T)"

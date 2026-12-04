#!/bin/bash
# 요청 1건당 실행되는 SQL 문 수와 읽은 행 수 (performance_schema 다이제스트 기준)
# 사용: tools/query_count.sh <URL 경로> [반복=10]
set -euo pipefail
P=$1; N=${2:-10}
q() { docker exec -i -e MYSQL_PWD=loadtest eeum-loadtest-mysql-1 mysql -uroot -N -e "$1"; }
curl -s -o /dev/null "localhost:18080$P"   # 캐시·JIT 워밍 1회
q "TRUNCATE performance_schema.events_statements_summary_by_digest"
for _ in $(seq "$N"); do curl -s -o /dev/null "localhost:18080$P"; done
echo "# $P x$N (eeum 스키마 문만, 요청당)"
q "SELECT ROUND(COUNT_STAR/$N,1) AS per_req, ROUND(SUM_TIMER_WAIT/1e9/$N,2) AS db_ms, ROUND(SUM_ROWS_EXAMINED/$N) AS rows_examined, ROUND(SUM_ROWS_SENT/$N) AS rows_sent, LEFT(DIGEST_TEXT,110)
   FROM performance_schema.events_statements_summary_by_digest WHERE SCHEMA_NAME='eeum' ORDER BY COUNT_STAR DESC"

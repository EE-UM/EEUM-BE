#!/bin/bash
# 1) comments 를 30만 행 늘려 규모 탐색 → 시드 원복  2) 100 RPS 확정 (축소)
set -uo pipefail
cd "$(dirname "$0")"
m() { docker exec -i -e MYSQL_PWD=loadtest eeum-loadtest-mysql-1 mysql --default-character-set=utf8mb4 -uroot eeum "$@"; }
echo "=== $(date +%T) scale seed"; time m < seed/scale-comments.sql
m -N -e "select round((data_length+index_length)/1024/1024) as comments_mb from information_schema.tables where table_schema='eeum' and table_name='comments'"
./batch.sh plans/scale-idx.txt
./run-noidx.sh plans/scale-noidx.txt
echo "=== $(date +%T) restore seed"; ./seed/run-seed.sh restore
until [ "$(curl -s -o /dev/null -w '%{http_code}' localhost:18080/actuator/health)" = "200" ]; do sleep 1; done
m -N -e "select count(*) from comments"
./batch.sh plans/db100-idx.txt
./run-noidx.sh plans/db100-noidx.txt
echo "=== $(date +%T) all done"

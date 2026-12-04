#!/bin/sh
# 시드 적용 → 덤프 저장 → 앱 재시작(Redis 랜덤 풀 워밍업을 새 데이터로 다시 하도록)
# 사용: loadtest/seed/run-seed.sh          (시드 새로 생성 + dump.sql 저장)
#       loadtest/seed/run-seed.sh restore  (dump.sql 로 되돌리기 — 매 측정 전 같은 상태에서 시작)
set -eu
cd "$(dirname "$0")"
MYSQL="docker exec -i -e MYSQL_PWD=loadtest eeum-loadtest-mysql-1 mysql --default-character-set=utf8mb4 -uroot eeum"

if [ "${1:-}" = "restore" ]; then
    $MYSQL < dump.sql
    echo "restored from dump.sql"
else
    $MYSQL < seed.sql
    docker exec -e MYSQL_PWD=loadtest eeum-loadtest-mysql-1 mysqldump --default-character-set=utf8mb4 -uroot \
        --skip-dump-date eeum users posts comments comment_count posts_comment_count likes like_count block \
        > dump.sql
    echo "seeded, dump.sql saved ($(wc -c < dump.sql) bytes)"
fi

docker restart eeum-loadtest-app > /dev/null
echo "app restarting (warm-up reloads random pool)"

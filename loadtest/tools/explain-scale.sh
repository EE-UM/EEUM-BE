#!/bin/bash
# 31만 행에서 인덱스 3조건(켬 / created_at만 끔 / 둘 다 끔)의 실행 계획·읽은 행 수
set -uo pipefail
cd "$(dirname "$0")/.."
m() { docker exec -i -e MYSQL_PWD=loadtest eeum-loadtest-mysql-1 mysql -uroot eeum "$@"; }
restore() {
  m -e "ALTER TABLE comments ALTER INDEX idx_post_id_is_deleted_created_at VISIBLE; ALTER TABLE comments ALTER INDEX idx_post_id_is_deleted_user_id VISIBLE; DELETE FROM comments WHERE id >= 90000000000; ANALYZE TABLE comments;" >/dev/null
  echo "[restore] comments=$(m -N -e 'select count(*) from comments') block=$(m -N -e 'select count(*) from block')"
  m -N -e "select index_name, is_visible from information_schema.statistics where table_schema='eeum' and table_name='comments' and seq_in_index=1"
}
trap restore EXIT
echo "before: comments=$(m -N -e 'select count(*) from comments') block=$(m -N -e 'select count(*) from block')"
time m < seed/scale-comments.sql > /dev/null
echo "after seed: comments=$(m -N -e 'select count(*) from comments')"
Q="select c.* from comments c where c.post_id = 1001000 and c.deleted is null and not exists (select 1 from block b where b.blocker_user_id = 1 and b.blocked_user_id = c.user_id and b.deleted is null) order by c.created_at asc"
run() { # $1 라벨, $2 created_at 인덱스, $3 user_id 인덱스, $4 반복 횟수
  m -e "ALTER TABLE comments ALTER INDEX idx_post_id_is_deleted_created_at $2; ALTER TABLE comments ALTER INDEX idx_post_id_is_deleted_user_id $3;"
  echo "===== $1"
  m -N -e "EXPLAIN ANALYZE $Q" | sed 's/\\n/\n/g' | head -8
  m -e "TRUNCATE performance_schema.events_statements_summary_by_digest;"
  for i in $(seq $4); do echo "$Q;"; done | m > /dev/null
  m -e "select COUNT_STAR n, round(AVG_TIMER_WAIT/1e9,2) avg_ms, round(SUM_ROWS_EXAMINED/COUNT_STAR) rows_exam, SUM_SORT_ROWS/COUNT_STAR sort_rows, SUM_SORT_MERGE_PASSES/COUNT_STAR merge_passes from performance_schema.events_statements_summary_by_digest where DIGEST_TEXT like 'SELECT \`c\`%' order by COUNT_STAR desc limit 1;"
}
run "both-on" VISIBLE VISIBLE 100
run "created_at-off (user_id idx 유지)" INVISIBLE VISIBLE 100
run "both-off" INVISIBLE INVISIBLE 10

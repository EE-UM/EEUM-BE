#!/bin/bash
# filesort 단독 비용 측정: (post_id, created_at) 인덱스만 끄고 (post_id, user_id) 는 유지
set -uo pipefail
m() { docker exec -i -e MYSQL_PWD=loadtest eeum-loadtest-mysql-1 mysql -uroot eeum "$@"; }
until m -e "select 1" >/dev/null 2>&1; do sleep 1; done
restore() {
  m -e "ALTER TABLE comments ALTER INDEX idx_post_id_is_deleted_created_at VISIBLE; ALTER TABLE comments ALTER INDEX idx_post_id_is_deleted_user_id VISIBLE; DELETE FROM block WHERE id >= 80000000000; ANALYZE TABLE block;" >/dev/null
  echo "[restore] done: block=$(m -N -e 'select count(*) from block')"
}
trap restore EXIT
echo "block before: $(m -N -e 'select count(*) from block')"
# block 1만 행 (blocker 1~1000, 각 10명) → nested loop 실행 계획 고정
m -e "SET SESSION cte_max_recursion_depth=20000;
INSERT INTO block (id, blocker_user_id, blocked_user_id, created_at, updated_at, deleted)
WITH RECURSIVE s(n) AS (SELECT 1 UNION ALL SELECT n+1 FROM s WHERE n < 10000)
SELECT 80000000000+n, (n % 1000)+1, 70000000000+n, now(6), now(6), NULL FROM s;
ANALYZE TABLE block;" >/dev/null
Q() { echo "select c.* from comments c where c.post_id = $1 and c.deleted is null and not exists (select 1 from block b where b.blocker_user_id = 1 and b.blocked_user_id = c.user_id and b.deleted is null) order by c.created_at asc"; }
for post in 1001000 1002000; do
  for cond in on ctoff; do
    if [ $cond = on ]; then v=VISIBLE; else v=INVISIBLE; fi
    m -e "ALTER TABLE comments ALTER INDEX idx_post_id_is_deleted_created_at $v;"
    echo "===== post=$post cond=$cond"
    m -N -e "EXPLAIN ANALYZE $(Q $post)" | sed 's/\\n/\n/g' | head -12
    # 200회 실행 → performance_schema 다이제스트로 서버 측 평균 시간·정렬 지표
    m -e "TRUNCATE performance_schema.events_statements_summary_by_digest;"
    for i in $(seq 200); do echo "$(Q $post);"; done | m > /dev/null
    m -e "select COUNT_STAR n, round(AVG_TIMER_WAIT/1e9,3) avg_ms, round(SUM_ROWS_EXAMINED/COUNT_STAR) rows_exam, SUM_SORT_ROWS/COUNT_STAR sort_rows, SUM_SORT_MERGE_PASSES/COUNT_STAR merge_passes, SUM_CREATED_TMP_TABLES/COUNT_STAR tmp from performance_schema.events_statements_summary_by_digest where DIGEST_TEXT like 'SELECT \`c\`%' order by COUNT_STAR desc limit 1;"
  done
done

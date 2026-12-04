#!/bin/bash
# 인덱스 대조군 실행: comments 의 post_id 선두 인덱스 2개를 INVISIBLE 로 끄고 계획을 돌린 뒤 반드시 다시 켠다
set -uo pipefail
cd "$(dirname "$0")"
m() { docker exec -i -e MYSQL_PWD=loadtest eeum-loadtest-mysql-1 mysql -uroot eeum "$@"; }
set_idx() { m -e "ALTER TABLE comments ALTER INDEX idx_post_id_is_deleted_created_at $1; ALTER TABLE comments ALTER INDEX idx_post_id_is_deleted_user_id $1;"; }
trap 'set_idx VISIBLE; echo "indexes VISIBLE again"' EXIT
set_idx INVISIBLE
m -N -e "select group_concat(concat(index_name,'=',is_visible)) from information_schema.statistics where table_schema='eeum' and table_name='comments' and seq_in_index=1"
./batch.sh "$1"

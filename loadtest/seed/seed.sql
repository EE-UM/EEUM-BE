-- =====================================================================================
-- 부하 실험 시드 (재실행 가능: 매번 비우고 같은 데이터로 다시 채운다)
-- 실행: loadtest/seed/run-seed.sh  (mysql 클라이언트는 반드시 --default-character-set=utf8mb4)
--
-- 결정적(deterministic) 데이터: RAND() 대신 CRC32(행 id + 소금값)로 "무작위처럼 보이는" 값을 만든다.
--   → 몇 번을 다시 돌려도 같은 행에 같은 본문·곡이 들어가므로 실행 간 비교가 공정하다.
--
-- 구성
--   사용자      1 ~ 1,000 (id 1..1000)
--   실험 글     1000000 (댓글 0), 1000050 (댓글 50), 1001000 (댓글 1,000), 1002000 (댓글 2,000)
--               → id 끝자리가 댓글 수라 k6·로그에서 바로 알아볼 수 있다
--   배경 글     2000001 ~ 2001000 (1,000개, 각 0~20개 댓글)
--   삭제 댓글   실험 글은 11번째마다 1개를 deleted 처리 → 활성 댓글 수는 정확히 N, 삭제 행은 N/10
-- =====================================================================================

SET SESSION cte_max_recursion_depth = 100000;
SET @now = TIMESTAMP('2026-11-01 12:00:00');

SET FOREIGN_KEY_CHECKS = 0;
TRUNCATE TABLE comments;
TRUNCATE TABLE comment_count;
TRUNCATE TABLE posts_comment_count;
TRUNCATE TABLE posts;
TRUNCATE TABLE likes;
TRUNCATE TABLE like_count;
TRUNCATE TABLE block;
TRUNCATE TABLE users;
SET FOREIGN_KEY_CHECKS = 1;

-- -------------------------------------------------------------------------------------
-- 0. 숫자 테이블 (1..20000) — 반복문 없이 집합으로 행을 만들기 위한 도구
-- -------------------------------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS seq;
CREATE TEMPORARY TABLE seq (n INT PRIMARY KEY);
INSERT INTO seq (n)
WITH RECURSIVE s(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM s WHERE n < 20000)
SELECT n FROM s;

-- -------------------------------------------------------------------------------------
-- 1. 사용자 1,000명 (닉네임 "음악친구0001" 형식)
-- -------------------------------------------------------------------------------------
INSERT INTO users (id, created_at, email, is_registered, nickname, provider, provider_id,
                   role, updated_at, username, status)
SELECT n,
       @now - INTERVAL (1000 - n) HOUR,
       CONCAT('loadtest', n, '@example.com'),
       1,
       CONCAT('음악친구', LPAD(n, 4, '0')),
       'kakao',
       CONCAT('lt-', n),
       'ROLE_USER',
       @now,
       CONCAT('kakao_lt', n),
       'ACTIVE'
FROM seq WHERE n <= 1000;

-- -------------------------------------------------------------------------------------
-- 2. 게시글: 실험 글 3개 + 배경 글 1,000개
--    앱 API 로 만든 글 형식: 수동 마감, 상한 5,000 (CreatePostRequest 에 상한 검증 없음)
-- -------------------------------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS post_plan;
CREATE TEMPORARY TABLE post_plan (id BIGINT PRIMARY KEY, n_comments INT, n_deleted INT, author BIGINT);
INSERT INTO post_plan VALUES (1000000, 0, 0, 1), (1000050, 50, 5, 2), (1001000, 1000, 100, 4), (1002000, 2000, 200, 3);
INSERT INTO post_plan
SELECT 2000000 + n, CRC32(CONCAT('pc', n)) % 21, 0, 1 + CRC32(CONCAT('pa', n)) % 1000
FROM seq WHERE n <= 1000;

INSERT INTO posts (id, album_name, apple_music_url, artist_name, artwork_url, song_name, completion_type,
                   content, created_at, is_completed, title, updated_at, user_id)
SELECT p.id,
       CONCAT('앨범 ', p.id),
       CONCAT('https://audio-ssl.itunes.apple.com/itunes-assets/AudioPreview126/v4/',
              SUBSTR(MD5(p.id), 1, 2), '/', SUBSTR(MD5(p.id), 3, 2), '/', SUBSTR(MD5(p.id), 5, 2), '/',
              MD5(p.id), '/mzaf_', CRC32(p.id), '.plus.aac.p.m4a'),
       ELT(1 + CRC32(CONCAT('pa', p.id)) % 8, '아이유', '검정치마', 'NewJeans', '혁오', '잔나비', 'DAY6', '백예린', 'Coldplay'),
       CONCAT('https://is1-ssl.mzstatic.com/image/thumb/Music126/v4/',
              SUBSTR(MD5(p.id), 1, 2), '/', SUBSTR(MD5(p.id), 3, 2), '/', SUBSTR(MD5(p.id), 5, 2), '/',
              MD5(p.id), '/', CRC32(p.id), '.jpg/300x300bb.jpg'),
       ELT(1 + CRC32(CONCAT('ps', p.id)) % 8, '밤편지', '기다린 만큼, 더', 'Ditto', 'TOMBOY', '주저하는 연인들을 위해', '한 페이지가 될 수 있게', '산책', 'Yellow'),
       'MANUAL_COMPLETION',
       CONCAT('사연 ', p.id, ' — 요즘 퇴근길마다 듣고 싶은 노래를 찾고 있어요. 비 오는 날 창밖 보면서 들을 만한 곡 추천해 주세요.'),
       @now - INTERVAL (p.id % 100000) MINUTE,
       0,
       CASE p.id
           WHEN 1000000 THEN '부하실험 댓글 0개'
           WHEN 1000050 THEN '부하실험 댓글 50개'
           WHEN 1001000 THEN '부하실험 댓글 1000개'
           WHEN 1002000 THEN '부하실험 댓글 2000개'
           ELSE CONCAT('오늘 같은 날 듣고 싶은 노래 ', p.id) END,
       @now,
       p.author
FROM post_plan p;

-- 댓글 작성 흐름(CommentService)이 쓰는 카운터 테이블도 실제와 같게 채운다
INSERT INTO comment_count (post_id, comment_count, comment_count_limit, version)
SELECT id, n_comments, 5000, 0 FROM post_plan;
INSERT INTO posts_comment_count (post_id, current_comment_count, target_comment_count)
SELECT id, n_comments, 5000 FROM post_plan;

-- -------------------------------------------------------------------------------------
-- 3. 댓글
--    행 수 = 활성 N + 삭제 N/10. 실험 글은 k % 11 = 0 인 행을 삭제 → 시간 순서 사이사이에 섞인다.
--    작성자는 1~1000 에 고르게 분산 (닉네임 IN 조회 크기가 현실적이도록)
--    본문은 한국어 어구 2~15개 (어구 경계에서 자름. 구분자 '|' → 공백)
-- -------------------------------------------------------------------------------------
INSERT INTO comments (id, album_name, apple_music_url, artist_name, artwork_url, song_name, content,
                      created_at, post_id, user_id, username, modified_at, deleted)
SELECT c.cid,
       CONCAT('앨범 ', c.cid % 997),
       CONCAT('https://audio-ssl.itunes.apple.com/itunes-assets/AudioPreview126/v4/',
              SUBSTR(MD5(c.cid), 1, 2), '/', SUBSTR(MD5(c.cid), 3, 2), '/', SUBSTR(MD5(c.cid), 5, 2), '/',
              MD5(c.cid), '/mzaf_', CRC32(c.cid), '.plus.aac.p.m4a'),
       ELT(1 + CRC32(CONCAT('ca', c.cid)) % 12, '아이유', '검정치마', 'NewJeans', '혁오', '잔나비', 'DAY6',
           '백예린', 'Coldplay', '성시경', 'Radiohead', '볼빨간사춘기', 'AKMU'),
       CONCAT('https://is1-ssl.mzstatic.com/image/thumb/Music126/v4/',
              SUBSTR(MD5(c.cid), 1, 2), '/', SUBSTR(MD5(c.cid), 3, 2), '/', SUBSTR(MD5(c.cid), 5, 2), '/',
              MD5(c.cid), '/', CRC32(c.cid), '.jpg/300x300bb.jpg'),
       ELT(1 + CRC32(CONCAT('cs', c.cid)) % 12, '밤편지', '그때 그 아인', 'Hype Boy', '위잉위잉', '꿈과 책과 힘과 벽',
           'Time of Our Life', '우주를 건너', 'Fix You', '거리에서', 'Creep', '우주를 줄게', '어떻게 이별까지 사랑하겠어, 널 사랑하는 거지'),
       REPLACE(SUBSTRING_INDEX(CONCAT_WS('|',
           ELT(1 + CRC32(CONCAT(c.cid, 'w1')) % 20, '이 노래', '진짜', '들으면', '그날이', '생각나요', '비 오는 날', '꼭', '들어보세요', '위로가', '됐어요', '퇴근길에', '딱이에요', '가사가', '너무 좋아서', '추천해요', '오늘도', '반복재생', '중이에요', '마음이', '편해져요'),
           ELT(1 + CRC32(CONCAT(c.cid, 'w2')) % 20, '이 노래', '진짜', '들으면', '그날이', '생각나요', '비 오는 날', '꼭', '들어보세요', '위로가', '됐어요', '퇴근길에', '딱이에요', '가사가', '너무 좋아서', '추천해요', '오늘도', '반복재생', '중이에요', '마음이', '편해져요'),
           ELT(1 + CRC32(CONCAT(c.cid, 'w3')) % 20, '이 노래', '진짜', '들으면', '그날이', '생각나요', '비 오는 날', '꼭', '들어보세요', '위로가', '됐어요', '퇴근길에', '딱이에요', '가사가', '너무 좋아서', '추천해요', '오늘도', '반복재생', '중이에요', '마음이', '편해져요'),
           ELT(1 + CRC32(CONCAT(c.cid, 'w4')) % 20, '이 노래', '진짜', '들으면', '그날이', '생각나요', '비 오는 날', '꼭', '들어보세요', '위로가', '됐어요', '퇴근길에', '딱이에요', '가사가', '너무 좋아서', '추천해요', '오늘도', '반복재생', '중이에요', '마음이', '편해져요'),
           ELT(1 + CRC32(CONCAT(c.cid, 'w5')) % 20, '이 노래', '진짜', '들으면', '그날이', '생각나요', '비 오는 날', '꼭', '들어보세요', '위로가', '됐어요', '퇴근길에', '딱이에요', '가사가', '너무 좋아서', '추천해요', '오늘도', '반복재생', '중이에요', '마음이', '편해져요'),
           ELT(1 + CRC32(CONCAT(c.cid, 'w6')) % 20, '이 노래', '진짜', '들으면', '그날이', '생각나요', '비 오는 날', '꼭', '들어보세요', '위로가', '됐어요', '퇴근길에', '딱이에요', '가사가', '너무 좋아서', '추천해요', '오늘도', '반복재생', '중이에요', '마음이', '편해져요'),
           ELT(1 + CRC32(CONCAT(c.cid, 'w7')) % 20, '이 노래', '진짜', '들으면', '그날이', '생각나요', '비 오는 날', '꼭', '들어보세요', '위로가', '됐어요', '퇴근길에', '딱이에요', '가사가', '너무 좋아서', '추천해요', '오늘도', '반복재생', '중이에요', '마음이', '편해져요'),
           ELT(1 + CRC32(CONCAT(c.cid, 'w8')) % 20, '이 노래', '진짜', '들으면', '그날이', '생각나요', '비 오는 날', '꼭', '들어보세요', '위로가', '됐어요', '퇴근길에', '딱이에요', '가사가', '너무 좋아서', '추천해요', '오늘도', '반복재생', '중이에요', '마음이', '편해져요'),
           ELT(1 + CRC32(CONCAT(c.cid, 'w9')) % 20, '이 노래', '진짜', '들으면', '그날이', '생각나요', '비 오는 날', '꼭', '들어보세요', '위로가', '됐어요', '퇴근길에', '딱이에요', '가사가', '너무 좋아서', '추천해요', '오늘도', '반복재생', '중이에요', '마음이', '편해져요'),
           ELT(1 + CRC32(CONCAT(c.cid, 'w10')) % 20, '이 노래', '진짜', '들으면', '그날이', '생각나요', '비 오는 날', '꼭', '들어보세요', '위로가', '됐어요', '퇴근길에', '딱이에요', '가사가', '너무 좋아서', '추천해요', '오늘도', '반복재생', '중이에요', '마음이', '편해져요'),
           ELT(1 + CRC32(CONCAT(c.cid, 'w11')) % 20, '이 노래', '진짜', '들으면', '그날이', '생각나요', '비 오는 날', '꼭', '들어보세요', '위로가', '됐어요', '퇴근길에', '딱이에요', '가사가', '너무 좋아서', '추천해요', '오늘도', '반복재생', '중이에요', '마음이', '편해져요'),
           ELT(1 + CRC32(CONCAT(c.cid, 'w12')) % 20, '이 노래', '진짜', '들으면', '그날이', '생각나요', '비 오는 날', '꼭', '들어보세요', '위로가', '됐어요', '퇴근길에', '딱이에요', '가사가', '너무 좋아서', '추천해요', '오늘도', '반복재생', '중이에요', '마음이', '편해져요'),
           ELT(1 + CRC32(CONCAT(c.cid, 'w13')) % 20, '이 노래', '진짜', '들으면', '그날이', '생각나요', '비 오는 날', '꼭', '들어보세요', '위로가', '됐어요', '퇴근길에', '딱이에요', '가사가', '너무 좋아서', '추천해요', '오늘도', '반복재생', '중이에요', '마음이', '편해져요'),
           ELT(1 + CRC32(CONCAT(c.cid, 'w14')) % 20, '이 노래', '진짜', '들으면', '그날이', '생각나요', '비 오는 날', '꼭', '들어보세요', '위로가', '됐어요', '퇴근길에', '딱이에요', '가사가', '너무 좋아서', '추천해요', '오늘도', '반복재생', '중이에요', '마음이', '편해져요'),
           ELT(1 + CRC32(CONCAT(c.cid, 'w15')) % 20, '이 노래', '진짜', '들으면', '그날이', '생각나요', '비 오는 날', '꼭', '들어보세요', '위로가', '됐어요', '퇴근길에', '딱이에요', '가사가', '너무 좋아서', '추천해요', '오늘도', '반복재생', '중이에요', '마음이', '편해져요')
       ), '|', 2 + CRC32(CONCAT(c.cid, 'len')) % 14), '|', ' '),
       @now + INTERVAL c.k MINUTE,
       c.post_id,
       c.user_id,
       CONCAT('kakao_lt', c.user_id),
       @now + INTERVAL c.k MINUTE,
       CASE WHEN c.is_deleted THEN @now + INTERVAL (c.k + 1) MINUTE END
FROM (
    SELECT p.id * 10000 + s.n                               AS cid,     -- 글마다 겹치지 않는 id
           s.n                                              AS k,       -- 글 안에서의 작성 순서
           p.id                                             AS post_id,
           1 + CRC32(CONCAT('cu', p.id, '-', s.n)) % 1000   AS user_id,
           (p.n_deleted > 0 AND s.n % 11 = 0)               AS is_deleted
    FROM post_plan p
    JOIN seq s ON s.n <= p.n_comments + p.n_deleted
) c;

DROP TEMPORARY TABLE IF EXISTS post_plan;
DROP TEMPORARY TABLE IF EXISTS seq;

-- 통계 갱신: 옵티마이저가 실제 분포로 실행 계획을 고르게 한다
ANALYZE TABLE posts, comments, users, block, likes;

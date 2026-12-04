-- 규모 실험: 배경 글 1,000개에 댓글 300개씩(30만 행)을 더해 comments 를 버퍼 풀(128MB)보다 크게 만든다.
-- 실험 글(1000000~1002000)은 건드리지 않는다. 되돌리기: seed/run-seed.sh restore
SET SESSION cte_max_recursion_depth = 100000;
SET @now = TIMESTAMP('2026-11-01 12:00:00');
DROP TEMPORARY TABLE IF EXISTS seq300;
CREATE TEMPORARY TABLE seq300 (n INT PRIMARY KEY);
INSERT INTO seq300 WITH RECURSIVE s(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM s WHERE n < 300) SELECT n FROM s;
INSERT INTO comments (id, album_name, apple_music_url, artist_name, artwork_url, song_name, content,
                      created_at, post_id, user_id, username, modified_at, deleted)
SELECT 90000000000 + (p.id - 2000000) * 1000 + s.n,
       CONCAT('앨범 ', s.n % 997),
       CONCAT('https://audio-ssl.itunes.apple.com/itunes-assets/AudioPreview126/v4/', MD5(p.id * 1000 + s.n), '/mzaf_', CRC32(p.id * 1000 + s.n), '.plus.aac.p.m4a'),
       ELT(1 + CRC32(CONCAT('ca', p.id, s.n)) % 6, '아이유', '검정치마', 'NewJeans', '혁오', '잔나비', 'DAY6'),
       CONCAT('https://is1-ssl.mzstatic.com/image/thumb/Music126/v4/', MD5(p.id * 1000 + s.n), '/', CRC32(p.id * 1000 + s.n), '.jpg/300x300bb.jpg'),
       ELT(1 + CRC32(CONCAT('cs', p.id, s.n)) % 6, '밤편지', '그때 그 아인', 'Hype Boy', '위잉위잉', 'Fix You', 'Creep'),
       ELT(1 + CRC32(CONCAT('ct', p.id, s.n)) % 4, '이 노래 진짜 들으면 그날이 생각나요 꼭 들어보세요',
           '퇴근길에 딱이에요 가사가 너무 좋아서 추천해요', '비 오는 날 반복재생 중이에요 마음이 편해져요', '위로가 됐어요 오늘도'),
       @now + INTERVAL s.n MINUTE, p.id, 1 + CRC32(CONCAT('cu', p.id, s.n)) % 1000,
       CONCAT('kakao_lt', 1 + CRC32(CONCAT('cu', p.id, s.n)) % 1000), @now + INTERVAL s.n MINUTE, NULL
FROM posts p JOIN seq300 s WHERE p.id BETWEEN 2000001 AND 2001000;
DROP TEMPORARY TABLE IF EXISTS seq300;
ANALYZE TABLE comments;
SELECT COUNT(*) AS comments_rows FROM comments;

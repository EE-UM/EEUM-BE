-- 연말 프로모션 '올해의 노래' 카드. 프로모션 웹(EEUM-PROMOTION)에서 남기고, 공유 링크·홈 랜덤 노출에 쓴다.
CREATE TABLE `campaign_card`
(
    `id`                bigint       NOT NULL,
    `song_name`         varchar(255) NOT NULL,
    `artist_name`       varchar(255) NOT NULL,
    `album_name`        varchar(255) NOT NULL,
    `artwork_url`       varchar(512) NOT NULL,
    `preview_music_url` varchar(512) NOT NULL,
    `message`           varchar(50)  NOT NULL,
    `hidden`            bit(1)       NOT NULL,
    `created_at`        datetime(6)  NOT NULL,
    PRIMARY KEY (`id`),
    KEY `idx_campaign_card_hidden_id` (`hidden`, `id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

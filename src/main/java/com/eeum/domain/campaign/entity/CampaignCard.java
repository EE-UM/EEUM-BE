package com.eeum.domain.campaign.entity;

import io.hypersistence.utils.hibernate.id.Tsid;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 연말 프로모션 '올해의 노래' 카드 — 곡 1개 + 한 줄. 로그인 없이 남기므로 작성자 정보가 없다.
 * 부적절한 카드는 hidden 으로 숨긴다 (공유 링크·랜덤 노출 모두 제외).
 */
@Table(name = "campaign_card")
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CampaignCard {

    public static final int MESSAGE_MAX_LENGTH = 50;

    @Id
    @Tsid
    private Long id;

    private String songName;

    private String artistName;

    private String albumName;

    private String artworkUrl;

    private String previewMusicUrl;

    private String message;

    private boolean hidden;

    private LocalDateTime createdAt;

    @Builder
    private CampaignCard(String songName, String artistName, String albumName, String artworkUrl,
        String previewMusicUrl, String message) {
        this.songName = songName;
        this.artistName = artistName;
        this.albumName = albumName;
        this.artworkUrl = artworkUrl;
        this.previewMusicUrl = previewMusicUrl;
        this.message = message;
        this.hidden = false;
        this.createdAt = LocalDateTime.now();
    }

    public void hide() {
        this.hidden = true;
    }
}

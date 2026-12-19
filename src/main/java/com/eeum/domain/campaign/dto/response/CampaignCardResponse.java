package com.eeum.domain.campaign.dto.response;

import com.eeum.domain.campaign.entity.CampaignCard;

/**
 * id 는 문자열로 내려준다 — TSID(64bit)는 JavaScript Number 정밀도(2^53)를 넘는다.
 */
public record CampaignCardResponse(
    String cardId,
    String songName,
    String artistName,
    String albumName,
    String artworkUrl,
    String previewMusicUrl,
    String message
) {

    public static CampaignCardResponse from(CampaignCard card) {
        return new CampaignCardResponse(String.valueOf(card.getId()), card.getSongName(),
            card.getArtistName(), card.getAlbumName(), card.getArtworkUrl(),
            card.getPreviewMusicUrl(), card.getMessage());
    }
}

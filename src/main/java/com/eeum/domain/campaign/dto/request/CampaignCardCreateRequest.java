package com.eeum.domain.campaign.dto.request;

import com.eeum.domain.campaign.entity.CampaignCard;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 프로모션 웹에서 남기는 카드. 곡 정보는 GET /apple-music/search 결과를 그대로 넘긴다.
 */
public record CampaignCardCreateRequest(
    @NotBlank @Size(max = 255) String songName,
    @NotBlank @Size(max = 255) String artistName,
    @NotBlank @Size(max = 255) String albumName,
    @NotBlank @Size(max = 512) @Pattern(regexp = "^https://.+") String artworkUrl,
    @NotBlank @Size(max = 512) @Pattern(regexp = "^https://.+") String previewMusicUrl,
    @NotBlank(message = "한 줄을 남겨 주세요.")
    @Size(max = CampaignCard.MESSAGE_MAX_LENGTH, message = "한 줄은 50자까지 쓸 수 있어요.")
    String message
) {

    public CampaignCard toEntity() {
        return CampaignCard.builder()
            .songName(songName.strip())
            .artistName(artistName.strip())
            .albumName(albumName.strip())
            .artworkUrl(artworkUrl.strip())
            .previewMusicUrl(previewMusicUrl.strip())
            .message(message.strip())
            .build();
    }
}

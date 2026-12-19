package com.eeum.domain.campaign.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.eeum.domain.campaign.dto.request.CampaignCardCreateRequest;
import com.eeum.domain.campaign.dto.response.CampaignCardResponse;
import com.eeum.domain.campaign.entity.CampaignCard;
import com.eeum.domain.campaign.exception.CampaignCardNotFoundException;
import com.eeum.domain.campaign.exception.ForbiddenCampaignMessageException;
import com.eeum.domain.campaign.repository.CampaignCardRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CampaignCardServiceTest {

    @Mock
    private CampaignCardRepository campaignCardRepository;
    @InjectMocks
    private CampaignCardService campaignCardService;

    private static CampaignCardCreateRequest request(String message) {
        return new CampaignCardCreateRequest(" Last Christmas ", "Wham!", "Last Christmas",
            "https://a/1.jpg", "https://p/1.m4a", message);
    }

    private static CampaignCard card(long id) {
        CampaignCard card = request("첫눈 오던 날").toEntity();
        ReflectionTestUtils.setField(card, "id", id);
        return card;
    }

    @Test
    @DisplayName("카드를 저장하고 id 를 문자열로 돌려준다 (JS 정밀도)")
    void create() {
        given(campaignCardRepository.countForbiddenWordsIn("첫눈 오던 날")).willReturn(0L);
        given(campaignCardRepository.save(any())).willAnswer(inv -> {
            CampaignCard saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 1234567890123456789L);
            return saved;
        });

        CampaignCardResponse response = campaignCardService.create(request("  첫눈 오던 날 "));

        assertThat(response.cardId()).isEqualTo("1234567890123456789");
        assertThat(response.songName()).isEqualTo("Last Christmas");
        assertThat(response.message()).isEqualTo("첫눈 오던 날");
    }

    @Test
    @DisplayName("금칙어가 들어간 한 줄은 저장하지 않는다")
    void create_rejectsForbiddenWord() {
        given(campaignCardRepository.countForbiddenWordsIn("나쁜말")).willReturn(1L);

        assertThatThrownBy(() -> campaignCardService.create(request("나쁜말")))
            .isInstanceOf(ForbiddenCampaignMessageException.class);
        verify(campaignCardRepository, never()).save(any());
    }

    @Test
    @DisplayName("숨겨졌거나 없는 카드는 찾을 수 없다")
    void read_notFound() {
        given(campaignCardRepository.findByIdAndHiddenFalse(1L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> campaignCardService.read(1L))
            .isInstanceOf(CampaignCardNotFoundException.class);
    }

    @Test
    @DisplayName("본 카드를 빼고 랜덤으로 고른다")
    void pickRandom_excludesSeen() {
        given(campaignCardRepository.countVisibleExcluding(argThat(ids -> ids.contains(1L))))
            .willReturn(1L);
        given(campaignCardRepository.findVisibleExcluding(argThat(ids -> ids.contains(1L)),
            any(Pageable.class))).willReturn(List.of(card(2L)));

        assertThat(campaignCardService.pickRandom(List.of(1L)))
            .map(CampaignCardResponse::cardId).contains("2");
    }

    @Test
    @DisplayName("모두 봤으면 처음부터 다시 고르고, 카드가 하나도 없으면 비어 있다")
    void pickRandom_fallsBackWhenAllSeen() {
        given(campaignCardRepository.countVisibleExcluding(argThat(ids -> ids.contains(1L))))
            .willReturn(0L);
        given(campaignCardRepository.countVisibleExcluding(List.of(0L))).willReturn(1L);
        given(campaignCardRepository.findVisibleExcluding(any(), any(Pageable.class)))
            .willReturn(List.of(card(1L)));

        assertThat(campaignCardService.pickRandom(List.of(1L)))
            .map(CampaignCardResponse::cardId).contains("1");
    }

    @Test
    @DisplayName("카드가 하나도 없으면 비어 있다")
    void pickRandom_empty() {
        given(campaignCardRepository.countVisibleExcluding(anyCollection())).willReturn(0L);

        assertThat(campaignCardService.pickRandom(null)).isEmpty();
    }
}

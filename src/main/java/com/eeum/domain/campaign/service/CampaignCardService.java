package com.eeum.domain.campaign.service;

import com.eeum.domain.campaign.dto.request.CampaignCardCreateRequest;
import com.eeum.domain.campaign.dto.response.CampaignCardResponse;
import com.eeum.domain.campaign.entity.CampaignCard;
import com.eeum.domain.campaign.exception.CampaignCardNotFoundException;
import com.eeum.domain.campaign.exception.ForbiddenCampaignMessageException;
import com.eeum.domain.campaign.repository.CampaignCardRepository;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CampaignCardService {

    /**
     * 랜덤 노출에서 이미 본 카드로 제외하는 최대 개수.
     */
    public static final int EXCLUDE_LIMIT = 50;

    private final CampaignCardRepository campaignCardRepository;

    /**
     * 금칙어가 들어간 한 줄은 저장하지 않는다 (로그인 없는 공개 작성이라 사후 삭제보다 사전 거절).
     */
    @Transactional
    public CampaignCardResponse create(CampaignCardCreateRequest request) {
        if (campaignCardRepository.countForbiddenWordsIn(request.message().strip()) > 0) {
            throw new ForbiddenCampaignMessageException();
        }
        CampaignCard saved = campaignCardRepository.save(request.toEntity());
        return CampaignCardResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public CampaignCardResponse read(Long cardId) {
        return findVisible(cardId)
            .map(CampaignCardResponse::from)
            .orElseThrow(CampaignCardNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public Optional<CampaignCard> findVisible(Long cardId) {
        return campaignCardRepository.findByIdAndHiddenFalse(cardId);
    }

    /**
     * 숨기지 않은 카드 하나를 고른다. 이미 본 카드(최대 {@link #EXCLUDE_LIMIT}개)는 빼되, 다 봤으면 처음부터 다시 고른다.
     * 캠페인 규모(수천 건)에서는 COUNT + OFFSET 으로 충분하다.
     */
    @Transactional(readOnly = true)
    public Optional<CampaignCardResponse> pickRandom(Collection<Long> seenCardIds) {
        Set<Long> seen = seenCardIds == null ? Set.of() : seenCardIds.stream()
            .filter(Objects::nonNull)
            .limit(EXCLUDE_LIMIT)
            .collect(Collectors.toUnmodifiableSet());

        return pickRandomExcluding(seen)
            .or(() -> seen.isEmpty() ? Optional.empty() : pickRandomExcluding(Set.of()))
            .map(CampaignCardResponse::from);
    }

    private Optional<CampaignCard> pickRandomExcluding(Set<Long> excludeIds) {
        // NOT IN 빈 목록 회피: 존재하지 않는 0 을 넘긴다
        Collection<Long> exclude = excludeIds.isEmpty() ? List.of(0L) : excludeIds;
        long count = campaignCardRepository.countVisibleExcluding(exclude);
        if (count == 0) {
            return Optional.empty();
        }
        int offset = (int) ThreadLocalRandom.current().nextLong(count);
        return campaignCardRepository.findVisibleExcluding(exclude, PageRequest.of(offset, 1))
            .stream()
            .findFirst();
    }
}

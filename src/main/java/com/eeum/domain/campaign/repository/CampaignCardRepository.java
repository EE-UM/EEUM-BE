package com.eeum.domain.campaign.repository;

import com.eeum.domain.campaign.entity.CampaignCard;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CampaignCardRepository extends JpaRepository<CampaignCard, Long> {

    Optional<CampaignCard> findByIdAndHiddenFalse(Long id);

    @Query("select count(c) from CampaignCard c where c.hidden = false and c.id not in :excludeIds")
    long countVisibleExcluding(@Param("excludeIds") Collection<Long> excludeIds);

    @Query("select c from CampaignCard c where c.hidden = false and c.id not in :excludeIds order by c.id")
    List<CampaignCard> findVisibleExcluding(@Param("excludeIds") Collection<Long> excludeIds,
        Pageable pageable);

    /**
     * 한 줄에 들어 있는 금칙어 수 (부분 일치). 금칙어 목록은 사연 스팸 필터와 같은 forbidden_words 를 쓴다.
     */
    @Query(value = "select count(*) from forbidden_words f "
        + "where :text like concat('%', f.word, '%')", nativeQuery = true)
    long countForbiddenWordsIn(@Param("text") String text);
}

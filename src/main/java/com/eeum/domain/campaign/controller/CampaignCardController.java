package com.eeum.domain.campaign.controller;

import com.eeum.domain.campaign.dto.request.CampaignCardCreateRequest;
import com.eeum.domain.campaign.dto.response.CampaignCardResponse;
import com.eeum.domain.campaign.service.CampaignCardService;
import com.eeum.global.support.response.ApiResponse;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 연말 프로모션 웹(EEUM-PROMOTION)용 공개 API. 로그인 없이 호출하며, 프로모션 웹 서버가 대신 호출한다(브라우저 직접 호출 아님 → CORS 불필요).
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/campaign/cards")
public class CampaignCardController {

    private final CampaignCardService campaignCardService;

    @PostMapping
    public ApiResponse<CampaignCardResponse> create(
        @Valid @RequestBody CampaignCardCreateRequest request) {
        return ApiResponse.success(campaignCardService.create(request));
    }

    /**
     * 남은 카드가 없으면 204.
     */
    @GetMapping("/random")
    public ResponseEntity<ApiResponse<CampaignCardResponse>> random(
        @RequestParam(value = "exclude", required = false) List<Long> exclude) {
        return campaignCardService.pickRandom(exclude)
            .map(card -> ResponseEntity.ok(ApiResponse.success(card)))
            .orElseGet(() -> ResponseEntity.status(HttpStatus.NO_CONTENT).build());
    }

    @GetMapping("/{cardId}")
    public ApiResponse<CampaignCardResponse> read(@PathVariable("cardId") Long cardId) {
        return ApiResponse.success(campaignCardService.read(cardId));
    }
}

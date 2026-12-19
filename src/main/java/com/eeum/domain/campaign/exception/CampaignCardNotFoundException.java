package com.eeum.domain.campaign.exception;

public class CampaignCardNotFoundException extends RuntimeException {

    public CampaignCardNotFoundException() {
        super("캠페인 카드를 찾을 수 없습니다.");
    }
}

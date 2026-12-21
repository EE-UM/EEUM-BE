package com.eeum.domain.campaign.exception;

public class ForbiddenCampaignMessageException extends RuntimeException {

    public static final String CODE = "FORBIDDEN_WORD";

    public ForbiddenCampaignMessageException() {
        super("한 줄에 금칙어가 포함되어 있습니다.");
    }
}

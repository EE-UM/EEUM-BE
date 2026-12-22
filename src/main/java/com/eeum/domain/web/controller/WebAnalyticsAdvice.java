package com.eeum.domain.web.controller;

import com.eeum.domain.web.dto.WebAnalytics;
import com.eeum.global.infrastructure.posthog.PostHogClientConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * 공개 웹 모든 화면의 모델에 PostHog 설정을 넣는다. 토큰이 없으면 null 이라 스크립트를 내려보내지 않는다.
 */
@ControllerAdvice(basePackageClasses = WebPostController.class)
public class WebAnalyticsAdvice {

    private final WebAnalytics analytics;

    public WebAnalyticsAdvice(
        @Value("${posthog.project-token:}") String projectToken,
        @Value("${posthog.host:" + PostHogClientConfig.DEFAULT_HOST + "}") String host,
        @Value("${posthog.session-replay:true}") boolean sessionReplay) {
        this.analytics = StringUtils.hasText(projectToken)
            ? new WebAnalytics(projectToken, host, sessionReplay) : null;
    }

    @ModelAttribute("analytics")
    public WebAnalytics analytics() {
        return analytics;
    }
}

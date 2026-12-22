package com.eeum.global.infrastructure.posthog;

import com.eeum.global.analytics.AnalyticsSender;
import com.posthog.server.PostHog;
import com.posthog.server.PostHogConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

/**
 * {@code posthog.project-token} 이 비어 있으면(local 기본값) 아무 것도 전송하지 않는다.
 */
@Slf4j
@Configuration
public class PostHogClientConfig {

    public static final String DEFAULT_HOST = "https://us.i.posthog.com";

    @Bean
    public AnalyticsSender analyticsSender(
        @Value("${posthog.project-token:}") String projectToken,
        @Value("${posthog.host:" + DEFAULT_HOST + "}") String host) {
        if (!StringUtils.hasText(projectToken)) {
            log.info("[PostHog] posthog.project-token 미설정 - 분석 이벤트를 전송하지 않습니다.");
            return (distinctId, name, properties) -> {
            };
        }
        return new PostHogAnalyticsSender(
            PostHog.with(PostHogConfig.builder(projectToken).host(host).build()));
    }
}

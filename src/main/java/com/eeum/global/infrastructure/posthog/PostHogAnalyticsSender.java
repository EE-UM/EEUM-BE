package com.eeum.global.infrastructure.posthog;

import com.eeum.global.analytics.AnalyticsSender;
import com.posthog.server.PostHogCaptureOptions;
import com.posthog.server.PostHogInterface;
import java.util.Map;

/**
 * SDK 가 내부 큐에 모았다가 별도 스레드에서 묶어 전송하므로 호출 스레드는 막히지 않는다.
 */
public class PostHogAnalyticsSender implements AnalyticsSender, AutoCloseable {

    private final PostHogInterface postHog;

    public PostHogAnalyticsSender(PostHogInterface postHog) {
        this.postHog = postHog;
    }

    @Override
    public void send(String distinctId, String name, Map<String, Object> properties) {
        PostHogCaptureOptions.Builder options = PostHogCaptureOptions.builder();
        properties.forEach(options::property);
        // 서버 IP 가 사용자 위치로 기록되지 않게 한다
        options.property("$geoip_disable", true);
        postHog.capture(distinctId, name, options.build());
    }

    /**
     * 종료 시(블루/그린 전환 포함) 큐에 남은 이벤트를 전송한다.
     */
    @Override
    public void close() {
        postHog.close();
    }
}

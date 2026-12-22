package com.eeum.global.analytics;

import com.eeum.global.securitycore.web.WebSecurityConfig;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 커밋된 작업만 분석 서비스로 보낸다. 분석 실패가 요청에 영향을 주지 않도록 예외는 로그만 남긴다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnalyticsEventListener {

    private final AnalyticsSender analyticsSender;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(AnalyticsEvent event) {
        if (event.userId() == null) {
            return;
        }
        try {
            Map<String, Object> properties = new HashMap<>(event.properties());
            properties.put("platform", currentPlatform());
            analyticsSender.send(String.valueOf(event.userId()), event.name(), properties);
        } catch (Exception e) {
            log.warn("[Analytics] 이벤트 전송 실패 - name={}", event.name(), e);
        }
    }

    /**
     * 앱과 공개 웹이 같은 서비스를 쓰므로 요청 경로로 구분한다. 웹의 쓰기 요청은 모두 /w/** 다.
     */
    private static String currentPlatform() {
        if (RequestContextHolder.getRequestAttributes()
            instanceof ServletRequestAttributes attributes) {
            String path = WebSecurityConfig.pathWithinApplication(attributes.getRequest());
            return path.startsWith("/w/") ? "web" : "app";
        }
        return "server";
    }
}

package com.eeum.global.analytics;

import java.util.Map;

/**
 * 제품 분석 서비스로 이벤트를 보내는 포트. 호출 스레드를 막지 않아야 한다.
 */
public interface AnalyticsSender {

    void send(String distinctId, String name, Map<String, Object> properties);
}

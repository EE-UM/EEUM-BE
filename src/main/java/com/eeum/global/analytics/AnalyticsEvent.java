package com.eeum.global.analytics;

import java.util.Map;

/**
 * 제품 분석 이벤트. 외부 서비스로 나가므로 properties 에 이메일·닉네임·사연/댓글 본문을 넣지 않는다.
 */
public record AnalyticsEvent(Long userId, String name, Map<String, Object> properties) {

}

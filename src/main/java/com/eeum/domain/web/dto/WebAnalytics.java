package com.eeum.domain.web.dto;

/**
 * 공개 웹 템플릿이 analytics.js 에 넘기는 PostHog 설정. 프로젝트 토큰은 브라우저에 노출되는 공개 값이다.
 */
public record WebAnalytics(String projectToken, String host, boolean sessionReplay) {

}

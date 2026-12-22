package com.eeum.global.analytics;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@ExtendWith(MockitoExtension.class)
class AnalyticsEventListenerTest {

    private static final long USER_ID = 850040857869472723L;

    @Mock
    private AnalyticsSender analyticsSender;
    @InjectMocks
    private AnalyticsEventListener listener;

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void 사용자_ID를_문자열로_보내고_앱_요청을_구분한다() {
        request("", "/posts");

        listener.on(new AnalyticsEvent(USER_ID, "post created", Map.of("post_id", "1")));

        verify(analyticsSender).send("850040857869472723", "post created",
            Map.of("post_id", "1", "platform", "app"));
    }

    @Test
    void dev_접두어가_있어도_웹_요청을_구분한다() {
        request("/dev", "/dev/w/p/1/comments");

        listener.on(new AnalyticsEvent(USER_ID, "comment created", Map.of()));

        verify(analyticsSender).send("850040857869472723", "comment created",
            Map.of("platform", "web"));
    }

    @Test
    void 사용자가_없으면_보내지_않는다() {
        listener.on(new AnalyticsEvent(null, "post shaken", Map.of()));

        verify(analyticsSender, never()).send(any(), any(), any());
    }

    @Test
    void 전송이_실패해도_예외를_던지지_않는다() {
        willThrow(new IllegalStateException("down")).given(analyticsSender).send(any(), any(), any());

        assertThatCode(() -> listener.on(new AnalyticsEvent(USER_ID, "post liked", Map.of())))
            .doesNotThrowAnyException();
    }

    private static void request(String contextPath, String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", uri);
        request.setContextPath(contextPath);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }
}

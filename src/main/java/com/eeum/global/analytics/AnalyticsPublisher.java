package com.eeum.global.analytics;

import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * 서비스에서 분석 이벤트를 남기는 진입점. 전송은 {@link AnalyticsEventListener}가 커밋 이후에 하므로 롤백된 작업은 집계되지 않는다.
 * <p>
 * TSID 는 JavaScript·JSON 숫자의 안전 범위(2^53)를 넘으므로 ID 는 문자열로 보낸다.
 */
@Component
@RequiredArgsConstructor
public class AnalyticsPublisher {

    private final ApplicationEventPublisher eventPublisher;

    public void userSignedUp(Long userId, String provider) {
        publish(userId, "user signed up", Map.of("provider", String.valueOf(provider)));
    }

    public void accountClosed(Long userId) {
        publish(userId, "account closed", Map.of());
    }

    public void postCreated(Long userId, Long postId, String completionType) {
        publish(userId, "post created",
            Map.of("post_id", String.valueOf(postId), "completion_type", completionType));
    }

    /**
     * 사연 작성자의 이벤트로 남긴다 (작성 → 완성 퍼널).
     */
    public void postCompleted(Long authorId, Long postId, boolean auto) {
        publish(authorId, "post completed",
            Map.of("post_id", String.valueOf(postId), "auto", auto));
    }

    public void postShaken(Long userId, Long postId) {
        publish(userId, "post shaken", Map.of("post_id", String.valueOf(postId)));
    }

    public void postLiked(Long userId, Long postId) {
        publish(userId, "post liked", Map.of("post_id", String.valueOf(postId)));
    }

    public void commentCreated(Long userId, Long postId, long commentCount, boolean ownPost) {
        publish(userId, "comment created", Map.of("post_id", String.valueOf(postId),
            "comment_count", commentCount, "own_post", ownPost));
    }

    private void publish(Long userId, String name, Map<String, Object> properties) {
        eventPublisher.publishEvent(new AnalyticsEvent(userId, name, properties));
    }
}

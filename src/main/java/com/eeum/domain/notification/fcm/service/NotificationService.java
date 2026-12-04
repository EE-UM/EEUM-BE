package com.eeum.domain.notification.fcm.service;

import com.eeum.domain.comment.event.CommentLimitReachedEvent;
import com.eeum.domain.comment.event.FirstCommentCreatedEvent;
import com.eeum.domain.comment.event.HalfCommentReachedEvent;
import com.eeum.domain.notification.fcm.entity.NotificationSetting;
import com.eeum.domain.notification.fcm.entity.NotificationType;
import com.eeum.domain.notification.fcm.entity.TargetType;
import com.eeum.domain.notification.fcm.event.NotificationCreatedEvent;
import com.eeum.domain.notification.fcm.repository.NotificationRepository;
import com.eeum.domain.notification.fcm.repository.NotificationSettingRepository;
import io.hypersistence.tsid.TSID.Factory;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final NotificationSettingRepository notificationSettingRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(propagation = Propagation.MANDATORY)
    public void createFirstComment(FirstCommentCreatedEvent event) {
        createPostNotification(NotificationType.FIRST_COMMENT, event.postAuthorId(), event.postId(),
            "첫 댓글이 달렸어요",
            "'" + event.postTitle() + "'에 첫 번째 음악 댓글이 도착했어요.");
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void createHalfComment(HalfCommentReachedEvent event) {
        createPostNotification(NotificationType.HALF_COMMENT, event.postAuthorId(), event.postId(),
            "목표의 절반을 넘었어요",
            "'" + event.postTitle() + "'에 음악 댓글이 벌써 절반이나 모였어요.");
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void createPostCompleted(CommentLimitReachedEvent event) {
        createPostNotification(NotificationType.POST_COMPLETED, event.postAuthorId(),
            event.postId(),
            "목표를 달성했어요",
            "'" + event.postTitle() + "'에 목표한 음악 댓글이 모두 모였어요.");
    }

    private void createPostNotification(NotificationType type, Long receiverId, Long postId,
        String title, String body) {
        if (!isEnabled(receiverId, type)) {
            return;
        }

        long id = Factory.getTsid().toLong();
        int inserted = notificationRepository.insertIgnore(id, receiverId, type.name(), title, body,
            TargetType.POST.name(), postId,
            LocalDateTime.now());

        eventPublisher.publishEvent(new NotificationCreatedEvent(id));
    }

    private boolean isEnabled(Long userId, NotificationType type) {
        return notificationSettingRepository.findByUserIdAndType(userId, type)
            .map(NotificationSetting::isEnabled)
            .orElse(true);
    }
}

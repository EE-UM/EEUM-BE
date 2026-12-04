package com.eeum.domain.notification.fcm.service;

import com.eeum.domain.notification.fcm.repository.DeviceTokenRepository;
import com.eeum.domain.notification.fcm.repository.NotificationBulkRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AnnouncementService {

    private final DeviceTokenRepository deviceTokenRepository;
    private final NotificationBulkRepository notificationBulkRepository;

    @Transactional
    public int create(long announcementId, String title, String body) {
        List<Long> userIds = deviceTokenRepository.findAnnouncementTargetUserIds();
        notificationBulkRepository.insertIgnoreAnnouncements(userIds, announcementId, title, body);

        log.info("[Announcement] 공지 알림 생성 요청 - announcementId: {}, 대상 {}건 생성", announcementId,
            userIds.size());
        return userIds.size();
    }
}

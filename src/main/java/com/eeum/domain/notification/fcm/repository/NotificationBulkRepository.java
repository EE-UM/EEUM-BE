package com.eeum.domain.notification.fcm.repository;

import com.eeum.domain.notification.fcm.entity.NotificationType;
import com.eeum.domain.notification.fcm.entity.TargetType;
import io.hypersistence.tsid.TSID;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class NotificationBulkRepository {

    private static final int BATCH_SIZE = 500;

    private static final String INSERT_IGNORE_SQL = """
        INSERT IGNORE INTO notification
            (id, user_id, type, title, body, target_type, target_id, status, is_read, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', false, ?)
        """;

    private final JdbcTemplate jdbcTemplate;

    // 공지 알림을 BATCH_SIZE 단위로 묶어서 저장한다. 같은 공지(announcementId)를 다시 저장하면 유니크 키에 걸려 이미 받은 사용자는 건너뛴다.
    public void insertIgnoreAnnouncements(List<Long> userIds, long announcementId, String title,
        String body) {
        LocalDateTime now = LocalDateTime.now();

        jdbcTemplate.batchUpdate(INSERT_IGNORE_SQL, userIds, BATCH_SIZE, (ps, userId) -> {
            ps.setLong(1, TSID.Factory.getTsid().toLong());
            ps.setLong(2, userId);
            ps.setString(3, NotificationType.ANNOUNCEMENT.name());
            ps.setString(4, title);
            ps.setString(5, body);
            ps.setString(6, TargetType.ANNOUNCEMENT.name());
            ps.setLong(7, announcementId);
            ps.setObject(8, now);
        });
    }
}

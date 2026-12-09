package com.bluemoon.repository;

import com.bluemoon.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    @Query("""
            SELECT n FROM Notification n
            WHERE (:accountId IS NULL OR n.accountId = :accountId)
              AND (:notificationType IS NULL OR n.notificationType = :notificationType)
              AND (:isRead IS NULL
                   OR (:isRead = true AND n.readAt IS NOT NULL)
                   OR (:isRead = false AND n.readAt IS NULL))
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(n.title) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(n.content) LIKE LOWER(CONCAT('%', :keyword, '%')))
            ORDER BY n.sentAt DESC, n.id DESC
            """)
    Page<Notification> searchNotifications(@Param("accountId") Long accountId,
                                           @Param("notificationType") Notification.NotificationType notificationType,
                                           @Param("isRead") Boolean isRead,
                                           @Param("keyword") String keyword,
                                           Pageable pageable);

    long countByAccountIdAndReadAtIsNull(Long accountId);

    List<Notification> findByAccountIdAndReadAtIsNull(Long accountId);

    long countByObligationIdAndAccountIdAndNotificationType(
            Long obligationId,
            Long accountId,
            Notification.NotificationType notificationType);

    Optional<Notification> findTopByObligationIdAndAccountIdAndNotificationTypeOrderBySentAtDesc(
            Long obligationId,
            Long accountId,
            Notification.NotificationType notificationType);
}

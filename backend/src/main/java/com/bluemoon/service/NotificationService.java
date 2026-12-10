package com.bluemoon.service;

import com.bluemoon.dto.notification.CreateNotificationRequest;
import com.bluemoon.dto.notification.FeeReminderRunResponse;
import com.bluemoon.dto.notification.NotificationBatchResponse;
import com.bluemoon.dto.notification.NotificationResponse;
import com.bluemoon.dto.notification.NotificationSettingDto;
import com.bluemoon.dto.notification.UnreadCountResponse;
import com.bluemoon.dto.notification.UpdateNotificationSettingRequest;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.entity.Notification;
import com.bluemoon.security.UserPrincipal;

public interface NotificationService {

    PageResponse<NotificationResponse> getNotifications(UserPrincipal viewer,
                                                        Long accountId,
                                                        Notification.NotificationType notificationType,
                                                        Boolean isRead,
                                                        String keyword,
                                                        int page,
                                                        int size);

    NotificationResponse getNotificationById(UserPrincipal viewer, Long notificationId);

    UnreadCountResponse getUnreadCount(UserPrincipal viewer);

    NotificationBatchResponse createAndSendNotifications(UserPrincipal sender, CreateNotificationRequest request);

    NotificationResponse markAsRead(UserPrincipal viewer, Long notificationId);

    int markAllAsRead(UserPrincipal viewer);

    void deleteNotification(Long notificationId);

    NotificationSettingDto getNotificationSetting();

    NotificationSettingDto updateNotificationSetting(Long updatedByAccountId, UpdateNotificationSettingRequest request);

    FeeReminderRunResponse sendFeeReminders(UserPrincipal operator);
}

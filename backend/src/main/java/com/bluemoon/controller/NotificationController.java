package com.bluemoon.controller;

import com.bluemoon.dto.notification.CreateNotificationRequest;
import com.bluemoon.dto.notification.FeeReminderRunResponse;
import com.bluemoon.dto.notification.NotificationBatchResponse;
import com.bluemoon.dto.notification.NotificationResponse;
import com.bluemoon.dto.notification.NotificationSettingDto;
import com.bluemoon.dto.notification.UnreadCountResponse;
import com.bluemoon.dto.notification.UpdateNotificationSettingRequest;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.entity.Notification;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.NotificationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Controller quản lý thông báo và cài đặt nhắc phí (F08 - Nguyên).
 */
@RestController
@RequestMapping("/api/v1")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping("/notifications")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<PageResponse<NotificationResponse>>> getNotifications(
            @AuthenticationPrincipal UserPrincipal viewer,
            @RequestParam(required = false) Long accountId,
            @RequestParam(required = false) Notification.NotificationType notificationType,
            @RequestParam(required = false) Boolean isRead,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(
                notificationService.getNotifications(viewer, accountId, notificationType, isRead, keyword, page, size)));
    }

    @GetMapping("/notifications/unread-count")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<UnreadCountResponse>> getUnreadCount(
            @AuthenticationPrincipal UserPrincipal viewer) {
        return ResponseEntity.ok(ApiResponse.success(notificationService.getUnreadCount(viewer)));
    }

    @GetMapping("/notifications/{notificationId}")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<NotificationResponse>> getNotificationById(
            @PathVariable Long notificationId,
            @AuthenticationPrincipal UserPrincipal viewer) {
        return ResponseEntity.ok(ApiResponse.success(notificationService.getNotificationById(viewer, notificationId)));
    }

    @PostMapping("/notifications")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<NotificationBatchResponse>> createNotifications(
            @Valid @RequestBody CreateNotificationRequest request,
            @AuthenticationPrincipal UserPrincipal sender) {
        NotificationBatchResponse response = notificationService.createAndSendNotifications(sender, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(response));
    }

    @PostMapping("/notifications/{notificationId}/read")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<NotificationResponse>> markAsRead(
            @PathVariable Long notificationId,
            @AuthenticationPrincipal UserPrincipal viewer) {
        return ResponseEntity.ok(ApiResponse.success(notificationService.markAsRead(viewer, notificationId)));
    }

    @PostMapping("/notifications/read-all")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> markAllAsRead(
            @AuthenticationPrincipal UserPrincipal viewer) {
        int updatedCount = notificationService.markAllAsRead(viewer);
        return ResponseEntity.ok(ApiResponse.success(
                "Đã đánh dấu tất cả thông báo là đã đọc",
                Map.of("updatedCount", updatedCount)
        ));
    }

    @DeleteMapping("/notifications/{notificationId}")
    @PreAuthorize("hasRole('BQT')")
    public ResponseEntity<ApiResponse<Void>> deleteNotification(@PathVariable Long notificationId) {
        notificationService.deleteNotification(notificationId);
        return ResponseEntity.ok(ApiResponse.success("Đã xóa thông báo", null));
    }

    @GetMapping("/notification-settings")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<NotificationSettingDto>> getNotificationSetting() {
        return ResponseEntity.ok(ApiResponse.success(notificationService.getNotificationSetting()));
    }

    @PutMapping("/notification-settings")
    @PreAuthorize("hasRole('BQT')")
    public ResponseEntity<ApiResponse<NotificationSettingDto>> updateNotificationSetting(
            @Valid @RequestBody UpdateNotificationSettingRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        NotificationSettingDto updated = notificationService.updateNotificationSetting(
                currentUser.getAccountId(), request);
        return ResponseEntity.ok(ApiResponse.success("Cập nhật cài đặt nhắc phí thành công", updated));
    }

    @PostMapping("/notifications/send-fee-reminders")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<FeeReminderRunResponse>> sendFeeReminders(
            @AuthenticationPrincipal UserPrincipal operator) {
        return ResponseEntity.ok(ApiResponse.success(notificationService.sendFeeReminders(operator)));
    }
}

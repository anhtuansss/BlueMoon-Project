package com.bluemoon.scheduler;

import com.bluemoon.dto.notification.FeeReminderRunResponse;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Tự động gửi nhắc phí theo lịch (SRS F08, UC006). Mỗi ngày chạy một lần theo cron cấu hình;
 * việc có gửi hay không, khoảng cách giữa các lần nhắc và số lần tối đa do BQT cấu hình ở
 * {@code notification-settings}, và {@link NotificationService#sendFeeReminders} không gửi trùng
 * khi chạy lại trong cùng ngày. Tắt hẳn bằng {@code app.reminders.enabled=false}.
 */
@Component
@ConditionalOnProperty(name = "app.reminders.enabled", havingValue = "true", matchIfMissing = true)
public class FeeReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(FeeReminderScheduler.class);

    /** Tác nhân hệ thống: có quyền xem mọi nghĩa vụ phí để tính ai cần nhắc. */
    private static final UserPrincipal SYSTEM = new UserPrincipal(0L, null, "system-scheduler", "", "BQT");

    private final NotificationService notificationService;

    public FeeReminderScheduler(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Scheduled(cron = "${app.reminders.cron:0 0 8 * * *}", zone = "${app.reminders.zone:Asia/Ho_Chi_Minh}")
    public void sendDailyFeeReminders() {
        try {
            FeeReminderRunResponse result = notificationService.sendFeeReminders(SYSTEM);
            log.info("Nhắc phí tự động: {}", result.getMessage());
        } catch (RuntimeException ex) {
            // Một lần chạy lỗi không được làm dừng lịch những ngày sau
            log.error("Nhắc phí tự động thất bại", ex);
        }
    }
}

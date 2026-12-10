package com.bluemoon.controller;

import com.bluemoon.config.SecurityConfig;
import com.bluemoon.dto.notification.FeeReminderRunResponse;
import com.bluemoon.dto.notification.NotificationBatchResponse;
import com.bluemoon.dto.notification.NotificationResponse;
import com.bluemoon.dto.notification.NotificationSettingDto;
import com.bluemoon.dto.notification.UnreadCountResponse;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.exception.GlobalExceptionHandler;
import com.bluemoon.security.JwtAuthenticationFilter;
import com.bluemoon.security.JwtTokenProvider;
import com.bluemoon.security.TokenBlacklistService;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.NotificationService;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtTokenProvider.class,
        TokenBlacklistService.class,
        GlobalExceptionHandler.class
})
class NotificationControllerWebTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private NotificationService notificationService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
    }

    private String tokenFor(Long id, String role) {
        return jwtTokenProvider.generateToken(new UserPrincipal(id, id * 10, role.toLowerCase(), "", role));
    }

    @Test
    void rbac_shouldRestrictCreationSettingsDeletionAndRemindersByRole() throws Exception {
        String residentToken = tokenFor(3L, "RESIDENT");
        String nvToken = tokenFor(2L, "NV");
        String bqtToken = tokenFor(1L, "BQT");

        mockMvc.perform(get("/api/v1/notifications"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code", is("UNAUTHORIZED")));

        String createBody = """
                {
                  "title": "Thông báo họp cư dân",
                  "content": "Mời quý cư dân tham dự họp vào 19h Chủ nhật.",
                  "notificationType": "SYSTEM",
                  "targetMode": "ALL_RESIDENTS"
                }
                """;

        // RESIDENT không được tạo thông báo, xem/sửa setting, xóa, chạy nhắc phí
        mockMvc.perform(post("/api/v1/notifications")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/notification-settings")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/notifications/send-fee-reminders")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/notifications/10")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isForbidden());

        // NV được tạo thông báo, xem setting, chạy nhắc phí; nhưng KHÔNG được xóa thông báo hoặc sửa setting
        NotificationResponse n = new NotificationResponse();
        n.setId(10L);
        n.setAccountId(3L);
        n.setTitle("Thông báo họp cư dân");
        n.setNotificationType("SYSTEM");
        n.setIsRead(false);
        n.setSentAt(LocalDateTime.now().withNano(0));

        when(notificationService.createAndSendNotifications(any(), any()))
                .thenReturn(new NotificationBatchResponse(1, List.of(n)));
        when(notificationService.getNotificationSetting()).thenReturn(new NotificationSettingDto());
        when(notificationService.sendFeeReminders(any()))
                .thenReturn(new FeeReminderRunResponse(true, 1, 1, "OK"));

        mockMvc.perform(post("/api/v1/notifications")
                        .header("Authorization", "Bearer " + nvToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.recipientCount", is(1)))
                .andExpect(jsonPath("$.data.notifications[0].id", is("10")));

        mockMvc.perform(get("/api/v1/notification-settings")
                        .header("Authorization", "Bearer " + nvToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/notifications/send-fee-reminders")
                        .header("Authorization", "Bearer " + nvToken))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/notifications/10")
                        .header("Authorization", "Bearer " + nvToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code", is("FORBIDDEN")));

        String settingBody = """
                {
                  "daysBeforeDue": 3,
                  "firstReminderAfterDue": 1,
                  "reminderInterval": 3,
                  "maxReminders": 3,
                  "isEnabled": true
                }
                """;

        mockMvc.perform(put("/api/v1/notification-settings")
                        .header("Authorization", "Bearer " + nvToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(settingBody))
                .andExpect(status().isForbidden());

        // Chỉ BQT được xóa và cập nhật cài đặt
        NotificationSettingDto settingDto = new NotificationSettingDto();
        settingDto.setId(1L);
        settingDto.setDaysBeforeDue(3);
        when(notificationService.updateNotificationSetting(eq(1L), any())).thenReturn(settingDto);
        doNothing().when(notificationService).deleteNotification(10L);

        mockMvc.perform(put("/api/v1/notification-settings")
                        .header("Authorization", "Bearer " + bqtToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(settingBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id", is("1")));

        mockMvc.perform(delete("/api/v1/notifications/10")
                        .header("Authorization", "Bearer " + bqtToken))
                .andExpect(status().isOk());
    }

    @Test
    void residentCanViewAndMarkRead_andInvalidSettingShouldReturn400() throws Exception {
        String residentToken = tokenFor(3L, "RESIDENT");
        String bqtToken = tokenFor(1L, "BQT");

        NotificationResponse n = new NotificationResponse();
        n.setId(20L);
        n.setAccountId(3L);
        n.setTitle("Nhắc phí");
        n.setIsRead(true);

        when(notificationService.getNotifications(any(), any(), any(), any(), any(), eq(0), eq(20)))
                .thenReturn(new PageResponse<>(List.of(n), 0, 20, 1L, 1));
        when(notificationService.getUnreadCount(any())).thenReturn(new UnreadCountResponse(2L));
        when(notificationService.markAsRead(any(), eq(20L))).thenReturn(n);
        when(notificationService.markAllAsRead(any())).thenReturn(2);

        mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id", is("20")));

        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount", is(2)));

        mockMvc.perform(post("/api/v1/notifications/20/read")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isRead", is(true)));

        mockMvc.perform(post("/api/v1/notifications/read-all")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updatedCount", is(2)));

        // reminderInterval = 0 vi phạm @Min(1) -> 400
        mockMvc.perform(put("/api/v1/notification-settings")
                        .header("Authorization", "Bearer " + bqtToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "daysBeforeDue": 3,
                                  "firstReminderAfterDue": 1,
                                  "reminderInterval": 0,
                                  "maxReminders": 3,
                                  "isEnabled": true
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code", is("VALIDATION_FAILED")));
    }
}

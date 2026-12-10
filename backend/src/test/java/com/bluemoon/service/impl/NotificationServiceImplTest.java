package com.bluemoon.service.impl;

import com.bluemoon.dto.fee.FeeObligationDto;
import com.bluemoon.dto.notification.CreateNotificationRequest;
import com.bluemoon.dto.notification.FeeReminderRunResponse;
import com.bluemoon.dto.notification.NotificationBatchResponse;
import com.bluemoon.dto.notification.NotificationResponse;
import com.bluemoon.dto.notification.NotificationSettingDto;
import com.bluemoon.dto.notification.UpdateNotificationSettingRequest;
import com.bluemoon.dto.response.ApartmentDto;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.dto.response.ResidentDto;
import com.bluemoon.entity.Account;
import com.bluemoon.entity.AccountRole;
import com.bluemoon.entity.Notification;
import com.bluemoon.entity.NotificationSetting;
import com.bluemoon.entity.Person;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.AccountRepository;
import com.bluemoon.repository.NotificationRepository;
import com.bluemoon.repository.NotificationSettingRepository;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ApartmentService;
import com.bluemoon.service.FeeObligationQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceImplTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private NotificationSettingRepository notificationSettingRepository;

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private ApartmentService apartmentService;

    @Mock
    private FeeObligationQueryService feeObligationQueryService;

    private NotificationServiceImpl notificationService;

    private UserPrincipal bqtUser;
    private UserPrincipal residentUser;

    @BeforeEach
    void setUp() {
        notificationService = new NotificationServiceImpl(
                notificationRepository,
                notificationSettingRepository,
                accountRepository,
                apartmentService,
                feeObligationQueryService
        );
        bqtUser = new UserPrincipal(1L, 1L, "bqt.nguyenvan", "", "BQT");
        residentUser = new UserPrincipal(3L, 30L, "resident.lehoa", "", "RESIDENT");
    }

    private Account buildAccount(Long accountId, Long personId, String username, String fullName, AccountRole role) {
        Person person = new Person(fullName, "0901234567", username + "@bluemoon.vn", null);
        person.setPersonId(personId);
        Account account = new Account();
        account.setAccountId(accountId);
        account.setPerson(person);
        account.setUsername(username);
        account.setRole(role);
        account.setIsActive(true);
        return account;
    }

    @Test
    void getNotifications_residentShouldAlwaysBeScopedToOwnAccount() {
        Notification n = new Notification();
        n.setId(11L);
        n.setAccountId(3L);
        n.setTitle("Thông báo bảo trì");
        n.setContent("Nội dung");
        n.setNotificationType(Notification.NotificationType.SYSTEM);
        n.setSentAt(LocalDateTime.now().withNano(0));

        when(notificationRepository.searchNotifications(eq(3L), eq(null), eq(null), eq(""), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(n)));
        when(accountRepository.findAllById(Set.of(3L)))
                .thenReturn(List.of(buildAccount(3L, 30L, "resident.lehoa", "Lê Hoa", AccountRole.RESIDENT)));

        PageResponse<NotificationResponse> result = notificationService.getNotifications(
                residentUser, 999L, null, null, "", 0, 20);

        assertEquals(1, result.items().size());
        assertEquals(3L, result.items().get(0).getAccountId());
        assertEquals("Lê Hoa", result.items().get(0).getRecipientName());
    }

    @Test
    void getNotificationById_residentCannotViewAnotherUsersNotification() {
        Notification n = new Notification();
        n.setId(12L);
        n.setAccountId(4L);
        n.setTitle("Riêng tư");
        n.setContent("Nội dung");
        n.setNotificationType(Notification.NotificationType.SYSTEM);
        n.setSentAt(LocalDateTime.now().withNano(0));

        when(notificationRepository.findById(12L)).thenReturn(Optional.of(n));

        AppException ex = assertThrows(AppException.class, () ->
                notificationService.getNotificationById(residentUser, 12L));
        assertEquals("FORBIDDEN", ex.getErrorCode());
    }

    @Test
    void createAndSendNotifications_apartments_shouldResolveActiveResidentAccountsWithoutDuplicates() {
        CreateNotificationRequest req = new CreateNotificationRequest();
        req.setTitle("Thông báo cúp nước");
        req.setContent("Bảo trì đường ống từ 8h đến 11h.");
        req.setNotificationType(Notification.NotificationType.SYSTEM);
        req.setTargetMode(CreateNotificationRequest.TargetMode.APARTMENTS);
        req.setApartmentIds(List.of(101L, 102L));

        when(apartmentService.getApartmentById(bqtUser, 101L)).thenReturn(new ApartmentDto());
        when(apartmentService.getApartmentById(bqtUser, 102L)).thenReturn(new ApartmentDto());
        when(apartmentService.getCurrentResidents(bqtUser, 101L, 0, 100))
                .thenReturn(new PageResponse<>(List.of(
                        new ResidentDto("30", "Lê Hoa", "090", null, null),
                        new ResidentDto("31", "Nguyễn An", "091", null, null)
                ), 0, 100, 2, 1));
        when(apartmentService.getCurrentResidents(bqtUser, 102L, 0, 100))
                .thenReturn(new PageResponse<>(List.of(
                        new ResidentDto("30", "Lê Hoa", "090", null, null)
                ), 0, 100, 1, 1));

        Account acc1 = buildAccount(3L, 30L, "resident.lehoa", "Lê Hoa", AccountRole.RESIDENT);
        when(accountRepository.findByPerson_PersonIdInAndIsActiveTrue(Set.of(30L, 31L))).thenReturn(List.of(acc1));
        when(accountRepository.findByPerson_PersonIdInAndIsActiveTrue(Set.of(30L))).thenReturn(List.of(acc1));
        when(notificationRepository.saveAll(any())).thenAnswer(invocation -> {
            List<Notification> list = invocation.getArgument(0);
            long id = 100L;
            for (Notification item : list) {
                item.setId(id++);
            }
            return list;
        });

        NotificationBatchResponse response = notificationService.createAndSendNotifications(bqtUser, req);

        assertEquals(1, response.getRecipientCount());
        assertEquals(1, response.getNotifications().size());
        assertEquals(3L, response.getNotifications().get(0).getAccountId());
    }

    @Test
    void createAndSendNotifications_shouldFailWhenNoRecipientsFound() {
        CreateNotificationRequest req = new CreateNotificationRequest();
        req.setTitle("Thông báo");
        req.setContent("Nội dung");
        req.setNotificationType(Notification.NotificationType.SYSTEM);
        req.setTargetMode(CreateNotificationRequest.TargetMode.ALL_RESIDENTS);

        when(accountRepository.findByRoleAndIsActiveTrue(AccountRole.RESIDENT)).thenReturn(List.of());

        AppException ex = assertThrows(AppException.class, () ->
                notificationService.createAndSendNotifications(bqtUser, req));
        assertEquals("NO_TARGET_RECIPIENTS", ex.getErrorCode());
        verify(notificationRepository, never()).saveAll(any());
    }

    @Test
    void markAsRead_shouldRejectNonOwnerAndKeepReadAtNotBeforeSentAt() {
        LocalDateTime futureSentAt = LocalDateTime.now().plusMinutes(5).withNano(0);
        Notification n = new Notification();
        n.setId(20L);
        n.setAccountId(3L);
        n.setTitle("Nhắc phí");
        n.setContent("Vui lòng nộp phí");
        n.setNotificationType(Notification.NotificationType.FEE_REMINDER);
        n.setSentAt(futureSentAt);

        when(notificationRepository.findById(20L)).thenReturn(Optional.of(n));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(i -> i.getArgument(0));
        when(accountRepository.findById(3L)).thenReturn(Optional.of(
                buildAccount(3L, 30L, "resident.lehoa", "Lê Hoa", AccountRole.RESIDENT)));

        AppException forbidden = assertThrows(AppException.class, () ->
                notificationService.markAsRead(bqtUser, 20L));
        assertEquals("FORBIDDEN", forbidden.getErrorCode());

        NotificationResponse read = notificationService.markAsRead(residentUser, 20L);
        assertTrue(read.getIsRead());
        assertNotNull(read.getReadAt());
        assertFalse(read.getReadAt().isBefore(futureSentAt));
    }

    @Test
    void notificationSetting_shouldReturnDefaultsAndSaveGlobalChanges() {
        when(notificationSettingRepository.findBySettingKey(NotificationSetting.SettingKey.GLOBAL))
                .thenReturn(Optional.empty());

        NotificationSettingDto defaults = notificationService.getNotificationSetting();
        assertEquals("GLOBAL", defaults.getSettingKey());
        assertEquals(3, defaults.getDaysBeforeDue());
        assertTrue(defaults.getIsEnabled());

        UpdateNotificationSettingRequest update = new UpdateNotificationSettingRequest();
        update.setDaysBeforeDue(5);
        update.setFirstReminderAfterDue(2);
        update.setReminderInterval(4);
        update.setMaxReminders(2);
        update.setIsEnabled(false);

        when(notificationSettingRepository.save(any(NotificationSetting.class))).thenAnswer(i -> {
            NotificationSetting saved = i.getArgument(0);
            saved.setId(1L);
            return saved;
        });

        NotificationSettingDto updated = notificationService.updateNotificationSetting(1L, update);
        assertEquals(5, updated.getDaysBeforeDue());
        assertEquals(4, updated.getReminderInterval());
        assertFalse(updated.getIsEnabled());
        assertEquals(1L, updated.getUpdatedBy());
    }

    @Test
    void sendFeeReminders_shouldRespectDisabledAndMaxReminders() {
        NotificationSetting disabled = new NotificationSetting();
        disabled.setId(1L);
        disabled.setIsEnabled(false);
        when(notificationSettingRepository.findBySettingKey(NotificationSetting.SettingKey.GLOBAL))
                .thenReturn(Optional.of(disabled));

        FeeReminderRunResponse disabledRes = notificationService.sendFeeReminders(bqtUser);
        assertFalse(disabledRes.isSettingEnabled());
        assertEquals(0, disabledRes.getNotificationsSent());

        NotificationSetting enabled = new NotificationSetting();
        enabled.setId(1L);
        enabled.setDaysBeforeDue(3);
        enabled.setFirstReminderAfterDue(1);
        enabled.setReminderInterval(3);
        enabled.setMaxReminders(2);
        enabled.setIsEnabled(true);
        when(notificationSettingRepository.findBySettingKey(NotificationSetting.SettingKey.GLOBAL))
                .thenReturn(Optional.of(enabled));

        FeeObligationDto ob = new FeeObligationDto();
        ob.setId(50L);
        ob.setApartmentId(101L);
        ob.setApartmentNumber("A-101");
        ob.setCampaignTitle("Phí quản lý T12");
        ob.setFeePeriod("2026-12");
        ob.setAmountDue(new BigDecimal("493500"));
        ob.setPaymentStatus("UNPAID");
        ob.setDueDate(LocalDate.now().plusDays(2));

        when(feeObligationQueryService.getObligationsForViewer(bqtUser, null, null)).thenReturn(List.of(ob));
        when(apartmentService.getCurrentResidents(bqtUser, 101L, 0, 100))
                .thenReturn(new PageResponse<>(List.of(new ResidentDto("30", "Lê Hoa", "090", null, null)), 0, 100, 1, 1));
        when(accountRepository.findByPerson_PersonIdInAndIsActiveTrue(Set.of(30L)))
                .thenReturn(List.of(buildAccount(3L, 30L, "resident.lehoa", "Lê Hoa", AccountRole.RESIDENT)));
        when(notificationRepository.countByObligationIdAndAccountIdAndNotificationType(
                50L, 3L, Notification.NotificationType.FEE_REMINDER)).thenReturn(0L);
        when(notificationRepository.findTopByObligationIdAndAccountIdAndNotificationTypeOrderBySentAtDesc(
                50L, 3L, Notification.NotificationType.FEE_REMINDER)).thenReturn(Optional.empty());

        FeeReminderRunResponse sentRes = notificationService.sendFeeReminders(bqtUser);
        assertTrue(sentRes.isSettingEnabled());
        assertEquals(1, sentRes.getCheckedObligations());
        assertEquals(1, sentRes.getNotificationsSent());
        verify(notificationRepository).saveAll(any());
    }
}

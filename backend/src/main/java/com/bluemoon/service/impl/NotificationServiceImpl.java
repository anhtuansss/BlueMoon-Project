package com.bluemoon.service.impl;

import com.bluemoon.dto.fee.FeeObligationDto;
import com.bluemoon.dto.notification.CreateNotificationRequest;
import com.bluemoon.dto.notification.FeeReminderRunResponse;
import com.bluemoon.dto.notification.NotificationBatchResponse;
import com.bluemoon.dto.notification.NotificationResponse;
import com.bluemoon.dto.notification.NotificationSettingDto;
import com.bluemoon.dto.notification.UnreadCountResponse;
import com.bluemoon.dto.notification.UpdateNotificationSettingRequest;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.dto.response.ResidentDto;
import com.bluemoon.entity.Account;
import com.bluemoon.entity.AccountRole;
import com.bluemoon.entity.Notification;
import com.bluemoon.entity.NotificationSetting;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.AccountRepository;
import com.bluemoon.repository.NotificationRepository;
import com.bluemoon.repository.NotificationSettingRepository;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ApartmentService;
import com.bluemoon.service.FeeObligationQueryService;
import com.bluemoon.service.NotificationService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class NotificationServiceImpl implements NotificationService {

    private static final int DEFAULT_DAYS_BEFORE_DUE = 3;
    private static final int DEFAULT_FIRST_REMINDER_AFTER_DUE = 1;
    private static final int DEFAULT_REMINDER_INTERVAL = 3;
    private static final int DEFAULT_MAX_REMINDERS = 3;

    private final NotificationRepository notificationRepository;
    private final NotificationSettingRepository notificationSettingRepository;
    private final AccountRepository accountRepository;
    private final ApartmentService apartmentService;
    private final FeeObligationQueryService feeObligationQueryService;

    public NotificationServiceImpl(NotificationRepository notificationRepository,
                                   NotificationSettingRepository notificationSettingRepository,
                                   AccountRepository accountRepository,
                                   ApartmentService apartmentService,
                                   FeeObligationQueryService feeObligationQueryService) {
        this.notificationRepository = notificationRepository;
        this.notificationSettingRepository = notificationSettingRepository;
        this.accountRepository = accountRepository;
        this.apartmentService = apartmentService;
        this.feeObligationQueryService = feeObligationQueryService;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> getNotifications(UserPrincipal viewer,
                                                               Long accountId,
                                                               Notification.NotificationType notificationType,
                                                               Boolean isRead,
                                                               String keyword,
                                                               int page,
                                                               int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        Long targetAccountId = isResident(viewer) ? viewer.getAccountId() : accountId;
        String term = keyword != null ? keyword.trim() : "";

        Page<Notification> result = notificationRepository.searchNotifications(
                targetAccountId,
                notificationType,
                isRead,
                term,
                PageRequest.of(safePage, safeSize)
        );

        Map<Long, Account> accountMap = loadAccountMap(
                result.getContent().stream().map(Notification::getAccountId).collect(Collectors.toSet())
        );

        return PageResponse.from(result.map(n -> toResponse(n, accountMap.get(n.getAccountId()))));
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationResponse getNotificationById(UserPrincipal viewer, Long notificationId) {
        Notification notification = findNotificationOrThrow(notificationId);
        if (isResident(viewer) && !notification.getAccountId().equals(viewer.getAccountId())) {
            throw new AppException("FORBIDDEN", "Bạn không có quyền xem thông báo này", HttpStatus.FORBIDDEN);
        }
        Account recipient = accountRepository.findById(notification.getAccountId()).orElse(null);
        return toResponse(notification, recipient);
    }

    @Override
    @Transactional(readOnly = true)
    public UnreadCountResponse getUnreadCount(UserPrincipal viewer) {
        long count = notificationRepository.countByAccountIdAndReadAtIsNull(viewer.getAccountId());
        return new UnreadCountResponse(count);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public NotificationBatchResponse createAndSendNotifications(UserPrincipal sender, CreateNotificationRequest request) {
        if (request.getObligationId() != null) {
            feeObligationQueryService.getObligationById(sender, request.getObligationId());
        }

        List<Account> recipients = resolveRecipients(sender, request);
        if (recipients.isEmpty()) {
            throw new AppException(
                    "NO_TARGET_RECIPIENTS",
                    "Không tìm thấy tài khoản người nhận đang hoạt động phù hợp",
                    HttpStatus.UNPROCESSABLE_ENTITY
            );
        }

        LocalDateTime sentAt = LocalDateTime.now().withNano(0);
        String title = request.getTitle().trim();
        String content = request.getContent().trim();

        List<Notification> toSave = new ArrayList<>();
        for (Account recipient : recipients) {
            Notification notification = new Notification();
            notification.setAccountId(recipient.getAccountId());
            notification.setObligationId(request.getObligationId());
            notification.setCreatedBy(sender.getAccountId());
            notification.setTitle(title);
            notification.setContent(content);
            notification.setNotificationType(request.getNotificationType());
            notification.setSentAt(sentAt);
            toSave.add(notification);
        }

        List<Notification> saved = notificationRepository.saveAll(toSave);
        Map<Long, Account> accountMap = recipients.stream()
                .collect(Collectors.toMap(Account::getAccountId, Function.identity(), (a, b) -> a));

        List<NotificationResponse> items = saved.stream()
                .map(n -> toResponse(n, accountMap.get(n.getAccountId())))
                .toList();

        return new NotificationBatchResponse(items.size(), items);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public NotificationResponse markAsRead(UserPrincipal viewer, Long notificationId) {
        Notification notification = findNotificationOrThrow(notificationId);
        if (!notification.getAccountId().equals(viewer.getAccountId())) {
            throw new AppException(
                    "FORBIDDEN",
                    "Bạn chỉ có thể đánh dấu đã đọc thông báo gửi đến tài khoản của mình",
                    HttpStatus.FORBIDDEN
            );
        }

        if (notification.getReadAt() == null) {
            notification.setReadAt(safeReadAt(notification.getSentAt()));
            notification = notificationRepository.save(notification);
        }

        Account recipient = accountRepository.findById(notification.getAccountId()).orElse(null);
        return toResponse(notification, recipient);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int markAllAsRead(UserPrincipal viewer) {
        List<Notification> unread = notificationRepository.findByAccountIdAndReadAtIsNull(viewer.getAccountId());
        if (unread.isEmpty()) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now().withNano(0);
        for (Notification notification : unread) {
            LocalDateTime sentAt = notification.getSentAt();
            notification.setReadAt(sentAt != null && now.isBefore(sentAt) ? sentAt : now);
        }
        notificationRepository.saveAll(unread);
        return unread.size();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteNotification(Long notificationId) {
        Notification notification = findNotificationOrThrow(notificationId);
        notificationRepository.delete(notification);
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationSettingDto getNotificationSetting() {
        return notificationSettingRepository.findBySettingKey(NotificationSetting.SettingKey.GLOBAL)
                .map(this::toSettingDto)
                .orElseGet(this::defaultSettingDto);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public NotificationSettingDto updateNotificationSetting(Long updatedByAccountId, UpdateNotificationSettingRequest request) {
        NotificationSetting setting = notificationSettingRepository
                .findBySettingKey(NotificationSetting.SettingKey.GLOBAL)
                .orElseGet(NotificationSetting::new);

        setting.setSettingKey(NotificationSetting.SettingKey.GLOBAL);
        setting.setDaysBeforeDue(request.getDaysBeforeDue());
        setting.setFirstReminderAfterDue(request.getFirstReminderAfterDue());
        setting.setReminderInterval(request.getReminderInterval());
        setting.setMaxReminders(request.getMaxReminders());
        setting.setIsEnabled(request.getIsEnabled());
        setting.setUpdatedBy(updatedByAccountId);

        return toSettingDto(notificationSettingRepository.save(setting));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FeeReminderRunResponse sendFeeReminders(UserPrincipal operator) {
        NotificationSettingDto setting = getNotificationSetting();
        if (!Boolean.TRUE.equals(setting.getIsEnabled())) {
            return new FeeReminderRunResponse(
                    false,
                    0,
                    0,
                    "Chức năng nhắc phí tự động hiện đang tắt."
            );
        }

        List<FeeObligationDto> allObligations = feeObligationQueryService.getObligationsForViewer(operator, null, null);
        List<FeeObligationDto> payableObligations = allObligations.stream()
                .filter(o -> "UNPAID".equals(o.getPaymentStatus()) || "OVERDUE".equals(o.getPaymentStatus()))
                .filter(o -> o.getDueDate() != null && o.getApartmentId() != null)
                .toList();

        LocalDate today = LocalDate.now();
        LocalDateTime now = LocalDateTime.now().withNano(0);
        Map<Long, List<Account>> apartmentAccountsCache = new HashMap<>();
        List<Notification> notificationsToSave = new ArrayList<>();

        for (FeeObligationDto obligation : payableObligations) {
            if (!isEligibleForReminder(obligation.getDueDate(), today, setting)) {
                continue;
            }

            List<Account> residentAccounts = apartmentAccountsCache.computeIfAbsent(
                    obligation.getApartmentId(),
                    apartmentId -> resolveActiveResidentAccountsForApartment(operator, apartmentId)
            );

            for (Account account : residentAccounts) {
                long sentCount = notificationRepository.countByObligationIdAndAccountIdAndNotificationType(
                        obligation.getId(),
                        account.getAccountId(),
                        Notification.NotificationType.FEE_REMINDER
                );
                if (sentCount >= setting.getMaxReminders()) {
                    continue;
                }

                Optional<Notification> latest = notificationRepository
                        .findTopByObligationIdAndAccountIdAndNotificationTypeOrderBySentAtDesc(
                                obligation.getId(),
                                account.getAccountId(),
                                Notification.NotificationType.FEE_REMINDER
                        );
                if (latest.isPresent()) {
                    LocalDate lastSentDate = latest.get().getSentAt().toLocalDate();
                    if (lastSentDate.plusDays(setting.getReminderInterval()).isAfter(today)) {
                        continue;
                    }
                }

                Notification reminder = new Notification();
                reminder.setAccountId(account.getAccountId());
                reminder.setObligationId(obligation.getId());
                reminder.setNotificationType(Notification.NotificationType.FEE_REMINDER);
                reminder.setTitle(buildReminderTitle(obligation));
                reminder.setContent(buildReminderContent(obligation, today));
                reminder.setSentAt(now);
                notificationsToSave.add(reminder);
            }
        }

        if (!notificationsToSave.isEmpty()) {
            notificationRepository.saveAll(notificationsToSave);
        }

        String summary = String.format(
                "Đã kiểm tra %d nghĩa vụ chưa thanh toán và gửi %d thông báo nhắc phí.",
                payableObligations.size(),
                notificationsToSave.size()
        );
        return new FeeReminderRunResponse(true, payableObligations.size(), notificationsToSave.size(), summary);
    }

    private List<Account> resolveRecipients(UserPrincipal sender, CreateNotificationRequest request) {
        Map<Long, Account> uniqueAccounts = new LinkedHashMap<>();

        switch (request.getTargetMode()) {
            case ALL_RESIDENTS -> {
                for (Account acc : accountRepository.findByRoleAndIsActiveTrue(AccountRole.RESIDENT)) {
                    uniqueAccounts.put(acc.getAccountId(), acc);
                }
            }
            case APARTMENTS -> {
                if (request.getApartmentIds() == null || request.getApartmentIds().isEmpty()) {
                    throw new AppException("VALIDATION_FAILED", "Vui lòng chọn ít nhất một căn hộ nhận thông báo", HttpStatus.BAD_REQUEST);
                }
                for (Long apartmentId : request.getApartmentIds()) {
                    if (apartmentId == null) {
                        continue;
                    }
                    apartmentService.getApartmentById(sender, apartmentId);
                    for (Account acc : resolveActiveResidentAccountsForApartment(sender, apartmentId)) {
                        uniqueAccounts.put(acc.getAccountId(), acc);
                    }
                }
            }
            case ACCOUNTS -> {
                if (request.getAccountIds() == null || request.getAccountIds().isEmpty()) {
                    throw new AppException("VALIDATION_FAILED", "Vui lòng chọn ít nhất một tài khoản nhận thông báo", HttpStatus.BAD_REQUEST);
                }
                for (Account acc : accountRepository.findAllById(request.getAccountIds())) {
                    if (Boolean.TRUE.equals(acc.getIsActive())) {
                        uniqueAccounts.put(acc.getAccountId(), acc);
                    }
                }
            }
        }

        return new ArrayList<>(uniqueAccounts.values());
    }

    private List<Account> resolveActiveResidentAccountsForApartment(UserPrincipal viewer, Long apartmentId) {
        PageResponse<ResidentDto> residents = apartmentService.getCurrentResidents(viewer, apartmentId, 0, 100);
        if (residents == null || residents.items() == null || residents.items().isEmpty()) {
            return List.of();
        }
        Set<Long> personIds = residents.items().stream()
                .map(ResidentDto::getPersonId)
                .filter(Objects::nonNull)
                .map(Long::valueOf)
                .collect(Collectors.toSet());
        if (personIds.isEmpty()) {
            return List.of();
        }
        return accountRepository.findByPerson_PersonIdInAndIsActiveTrue(personIds).stream()
                .filter(acc -> acc.getRole() == AccountRole.RESIDENT)
                .toList();
    }

    private boolean isEligibleForReminder(LocalDate dueDate, LocalDate today, NotificationSettingDto setting) {
        if (!today.isAfter(dueDate)) {
            long daysUntilDue = ChronoUnit.DAYS.between(today, dueDate);
            return daysUntilDue <= setting.getDaysBeforeDue();
        }
        long daysPastDue = ChronoUnit.DAYS.between(dueDate, today);
        return daysPastDue >= setting.getFirstReminderAfterDue();
    }

    private String buildReminderTitle(FeeObligationDto obligation) {
        String campaign = obligation.getCampaignTitle() != null ? obligation.getCampaignTitle() : "Khoản thu phí";
        String apartment = obligation.getApartmentNumber() != null ? obligation.getApartmentNumber() : "";
        String title = apartment.isEmpty()
                ? "Nhắc nộp phí: " + campaign
                : "Nhắc nộp phí căn hộ " + apartment + ": " + campaign;
        return title.length() > 200 ? title.substring(0, 200) : title;
    }

    private String buildReminderContent(FeeObligationDto obligation, LocalDate today) {
        String amountText = formatVnd(obligation.getAmountDue());
        boolean overdue = today.isAfter(obligation.getDueDate());
        String statusText = overdue ? "đã quá hạn nộp" : "sắp đến hạn nộp";
        return String.format(
                "Căn hộ %s có khoản thu \"%s\" (%s) với số tiền %s %s (hạn nộp %s). Quý cư dân vui lòng kiểm tra và thanh toán đúng hạn.",
                obligation.getApartmentNumber() != null ? obligation.getApartmentNumber() : "#" + obligation.getApartmentId(),
                obligation.getCampaignTitle() != null ? obligation.getCampaignTitle() : "Phí chung cư",
                obligation.getFeePeriod() != null ? obligation.getFeePeriod() : "",
                amountText,
                statusText,
                obligation.getDueDate()
        );
    }

    private String formatVnd(BigDecimal amount) {
        if (amount == null) {
            return "0 VND";
        }
        NumberFormat nf = NumberFormat.getInstance(Locale.forLanguageTag("vi-VN"));
        return nf.format(amount) + " VND";
    }

    private Map<Long, Account> loadAccountMap(Set<Long> accountIds) {
        if (accountIds.isEmpty()) {
            return Map.of();
        }
        return accountRepository.findAllById(accountIds).stream()
                .collect(Collectors.toMap(Account::getAccountId, Function.identity(), (a, b) -> a));
    }

    private Notification findNotificationOrThrow(Long notificationId) {
        return notificationRepository.findById(notificationId)
                .orElseThrow(() -> new AppException("NOTIFICATION_NOT_FOUND", "Không tìm thấy thông báo", HttpStatus.NOT_FOUND));
    }

    private LocalDateTime safeReadAt(LocalDateTime sentAt) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        return sentAt != null && now.isBefore(sentAt) ? sentAt : now;
    }

    private boolean isResident(UserPrincipal viewer) {
        return viewer != null && "RESIDENT".equals(viewer.getRole());
    }

    private NotificationResponse toResponse(Notification notification, Account recipient) {
        NotificationResponse dto = new NotificationResponse();
        dto.setId(notification.getId());
        dto.setAccountId(notification.getAccountId());
        if (recipient != null) {
            dto.setRecipientUsername(recipient.getUsername());
            if (recipient.getPerson() != null) {
                dto.setRecipientName(recipient.getPerson().getFullName());
            }
        }
        dto.setObligationId(notification.getObligationId());
        dto.setTitle(notification.getTitle());
        dto.setContent(notification.getContent());
        dto.setNotificationType(notification.getNotificationType() != null ? notification.getNotificationType().name() : null);
        dto.setSentAt(notification.getSentAt());
        dto.setReadAt(notification.getReadAt());
        dto.setIsRead(notification.getReadAt() != null);
        return dto;
    }

    private NotificationSettingDto toSettingDto(NotificationSetting setting) {
        NotificationSettingDto dto = new NotificationSettingDto();
        dto.setId(setting.getId());
        dto.setSettingKey(setting.getSettingKey() != null ? setting.getSettingKey().name() : "GLOBAL");
        dto.setDaysBeforeDue(setting.getDaysBeforeDue());
        dto.setFirstReminderAfterDue(setting.getFirstReminderAfterDue());
        dto.setReminderInterval(setting.getReminderInterval());
        dto.setMaxReminders(setting.getMaxReminders());
        dto.setIsEnabled(setting.getIsEnabled());
        dto.setUpdatedBy(setting.getUpdatedBy());
        dto.setUpdatedAt(setting.getUpdatedAt());
        return dto;
    }

    private NotificationSettingDto defaultSettingDto() {
        NotificationSettingDto dto = new NotificationSettingDto();
        dto.setSettingKey("GLOBAL");
        dto.setDaysBeforeDue(DEFAULT_DAYS_BEFORE_DUE);
        dto.setFirstReminderAfterDue(DEFAULT_FIRST_REMINDER_AFTER_DUE);
        dto.setReminderInterval(DEFAULT_REMINDER_INTERVAL);
        dto.setMaxReminders(DEFAULT_MAX_REMINDERS);
        dto.setIsEnabled(true);
        return dto;
    }
}

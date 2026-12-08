package com.bluemoon.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "NotificationSetting", uniqueConstraints = {
        @UniqueConstraint(name = "uq_notification_setting_key", columnNames = "setting_key")
})
public class NotificationSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "setting_id")
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "setting_key", nullable = false, unique = true, length = 20)
    private SettingKey settingKey = SettingKey.GLOBAL;

    @Column(name = "days_before_due", nullable = false)
    private Integer daysBeforeDue = 3;

    @Column(name = "first_reminder_after_due", nullable = false)
    private Integer firstReminderAfterDue = 1;

    @Column(name = "reminder_interval", nullable = false)
    private Integer reminderInterval = 3;

    @Column(name = "max_reminders", nullable = false)
    private Integer maxReminders = 3;

    @Column(name = "is_enabled", nullable = false)
    private Boolean isEnabled = true;

    @Column(name = "updated_by", nullable = false)
    private Long updatedBy;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public enum SettingKey {
        GLOBAL
    }

    @PrePersist
    protected void onCreate() {
        if (this.settingKey == null) {
            this.settingKey = SettingKey.GLOBAL;
        }
        if (this.isEnabled == null) {
            this.isEnabled = true;
        }
        this.updatedAt = LocalDateTime.now().withNano(0);
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now().withNano(0);
    }

    public NotificationSetting() {}

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public SettingKey getSettingKey() {
        return settingKey;
    }

    public void setSettingKey(SettingKey settingKey) {
        this.settingKey = settingKey;
    }

    public Integer getDaysBeforeDue() {
        return daysBeforeDue;
    }

    public void setDaysBeforeDue(Integer daysBeforeDue) {
        this.daysBeforeDue = daysBeforeDue;
    }

    public Integer getFirstReminderAfterDue() {
        return firstReminderAfterDue;
    }

    public void setFirstReminderAfterDue(Integer firstReminderAfterDue) {
        this.firstReminderAfterDue = firstReminderAfterDue;
    }

    public Integer getReminderInterval() {
        return reminderInterval;
    }

    public void setReminderInterval(Integer reminderInterval) {
        this.reminderInterval = reminderInterval;
    }

    public Integer getMaxReminders() {
        return maxReminders;
    }

    public void setMaxReminders(Integer maxReminders) {
        this.maxReminders = maxReminders;
    }

    public Boolean getIsEnabled() {
        return isEnabled;
    }

    public void setIsEnabled(Boolean enabled) {
        isEnabled = enabled;
    }

    public Long getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(Long updatedBy) {
        this.updatedBy = updatedBy;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}

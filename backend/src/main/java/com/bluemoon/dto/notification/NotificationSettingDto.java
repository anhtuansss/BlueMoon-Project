package com.bluemoon.dto.notification;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;

public class NotificationSettingDto {

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long id;

    private String settingKey;
    private Integer daysBeforeDue;
    private Integer firstReminderAfterDue;
    private Integer reminderInterval;
    private Integer maxReminders;
    private Boolean isEnabled;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long updatedBy;

    private LocalDateTime updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getSettingKey() {
        return settingKey;
    }

    public void setSettingKey(String settingKey) {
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

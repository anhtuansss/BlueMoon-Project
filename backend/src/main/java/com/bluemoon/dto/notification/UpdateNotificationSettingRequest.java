package com.bluemoon.dto.notification;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public class UpdateNotificationSettingRequest {

    @NotNull(message = "Số ngày nhắc trước hạn không được để trống")
    @Min(value = 0, message = "Số ngày nhắc trước hạn phải lớn hơn hoặc bằng 0")
    private Integer daysBeforeDue;

    @NotNull(message = "Số ngày nhắc lần đầu sau quá hạn không được để trống")
    @Min(value = 0, message = "Số ngày nhắc lần đầu sau quá hạn phải lớn hơn hoặc bằng 0")
    private Integer firstReminderAfterDue;

    @NotNull(message = "Chu kỳ nhắc lại không được để trống")
    @Min(value = 1, message = "Chu kỳ nhắc lại phải lớn hơn hoặc bằng 1 ngày")
    private Integer reminderInterval;

    @NotNull(message = "Số lần nhắc tối đa không được để trống")
    @Min(value = 0, message = "Số lần nhắc tối đa phải lớn hơn hoặc bằng 0")
    private Integer maxReminders;

    @NotNull(message = "Trạng thái bật/tắt nhắc phí không được để trống")
    private Boolean isEnabled;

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
}

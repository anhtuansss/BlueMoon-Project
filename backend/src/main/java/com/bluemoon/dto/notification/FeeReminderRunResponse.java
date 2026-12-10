package com.bluemoon.dto.notification;

public class FeeReminderRunResponse {
    private boolean settingEnabled;
    private int checkedObligations;
    private int notificationsSent;
    private String message;

    public FeeReminderRunResponse() {}

    public FeeReminderRunResponse(boolean settingEnabled, int checkedObligations, int notificationsSent, String message) {
        this.settingEnabled = settingEnabled;
        this.checkedObligations = checkedObligations;
        this.notificationsSent = notificationsSent;
        this.message = message;
    }

    public boolean isSettingEnabled() {
        return settingEnabled;
    }

    public void setSettingEnabled(boolean settingEnabled) {
        this.settingEnabled = settingEnabled;
    }

    public int getCheckedObligations() {
        return checkedObligations;
    }

    public void setCheckedObligations(int checkedObligations) {
        this.checkedObligations = checkedObligations;
    }

    public int getNotificationsSent() {
        return notificationsSent;
    }

    public void setNotificationsSent(int notificationsSent) {
        this.notificationsSent = notificationsSent;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}

package com.bluemoon.dto.notification;

import java.util.List;

public class NotificationBatchResponse {
    private int recipientCount;
    private List<NotificationResponse> notifications;

    public NotificationBatchResponse() {}

    public NotificationBatchResponse(int recipientCount, List<NotificationResponse> notifications) {
        this.recipientCount = recipientCount;
        this.notifications = notifications;
    }

    public int getRecipientCount() {
        return recipientCount;
    }

    public void setRecipientCount(int recipientCount) {
        this.recipientCount = recipientCount;
    }

    public List<NotificationResponse> getNotifications() {
        return notifications;
    }

    public void setNotifications(List<NotificationResponse> notifications) {
        this.notifications = notifications;
    }
}

import apiClient from './apiClient';

function toQuery(params = {}) {
  const query = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') {
      query.append(key, value);
    }
  });
  const text = query.toString();
  return text ? `?${text}` : '';
}

/**
 * Service quản lý thông báo và cài đặt nhắc phí (Thành viên 1 - Nguyên - F08).
 */
export const notificationService = {
  async getNotifications(params) {
    return apiClient.get(`/notifications${toQuery(params)}`);
  },

  async getUnreadCount() {
    return apiClient.get('/notifications/unread-count');
  },

  async getNotificationById(notificationId) {
    return apiClient.get(`/notifications/${notificationId}`);
  },

  async createNotifications(data) {
    return apiClient.post('/notifications', data);
  },

  async markAsRead(notificationId) {
    const result = await apiClient.post(`/notifications/${notificationId}/read`, {});
    window.dispatchEvent(new Event('notifications-changed'));
    return result;
  },

  async markAllAsRead() {
    const result = await apiClient.post('/notifications/read-all', {});
    window.dispatchEvent(new Event('notifications-changed'));
    return result;
  },

  async deleteNotification(notificationId) {
    return apiClient.delete(`/notifications/${notificationId}`);
  },

  async getNotificationSetting() {
    return apiClient.get('/notification-settings');
  },

  async updateNotificationSetting(data) {
    return apiClient.put('/notification-settings', data);
  },

  async sendFeeReminders() {
    return apiClient.post('/notifications/send-fee-reminders', {});
  },
};

export default notificationService;

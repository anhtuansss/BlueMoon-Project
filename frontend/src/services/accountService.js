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
 * Service quản lý tài khoản (Thành viên 1 - Nguyên - F01). Chỉ BQT được phép gọi.
 */
export const accountService = {
  async getAccounts(params) {
    return apiClient.get(`/accounts${toQuery(params)}`);
  },

  async getAccountById(accountId) {
    return apiClient.get(`/accounts/${accountId}`);
  },

  async createAccount(data) {
    return apiClient.post('/accounts', data);
  },

  async updateAccountStatus(accountId, isActive) {
    return apiClient.patch(`/accounts/${accountId}/status`, { isActive });
  },

  async updateAccountRole(accountId, role) {
    return apiClient.patch(`/accounts/${accountId}/role`, { role });
  },

  async resetPassword(accountId, newPassword) {
    return apiClient.post(`/accounts/${accountId}/reset-password`, { newPassword });
  },
};

export default accountService;

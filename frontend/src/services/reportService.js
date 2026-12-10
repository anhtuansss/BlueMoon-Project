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
 * Service Tra cứu và thống kê tài chính (Thành viên 3 - Long - F07).
 * Bám sát docs/API_CONTRACT.md §4.4.
 */
export const reportService = {
  // --- 1. Báo cáo toàn chung cư (BQT / NV) ---
  async getDashboard(params = {}) {
    return apiClient.get(`/reports/dashboard${toQuery(params)}`);
  },

  async getMandatoryFeeSummary(params = {}) {
    return apiClient.get(`/reports/mandatory-fees/summary${toQuery(params)}`);
  },

  async getMandatoryFeeObligations(params = {}) {
    return apiClient.get(`/reports/mandatory-fees/obligations${toQuery(params)}`);
  },

  async getPaymentsReport(params = {}) {
    return apiClient.get(`/reports/payments${toQuery(params)}`);
  },

  async getDonationSummary(params = {}) {
    return apiClient.get(`/reports/donations/summary${toQuery(params)}`);
  },

  async getDonationCampaignPayments(donationCampaignId, params = {}) {
    return apiClient.get(`/reports/donations/${donationCampaignId}/payments${toQuery(params)}`);
  },

  /** format: 'xlsx' | 'pdf'; params cùng bộ lọc với getMandatoryFeeSummary. Trả về Blob. */
  async exportFeeReport(format, params = {}) {
    return apiClient.get(`/reports/fees/export${toQuery({ ...params, format })}`, { blob: true });
  },

  // --- 2. Tự tra cứu tài chính của Cư dân (RESIDENT) ---
  async getMyFinancialSummary() {
    return apiClient.get('/me/financial-summary');
  },

  async getMyFeeObligations(params = {}) {
    return apiClient.get(`/me/fee-obligations${toQuery(params)}`);
  },

  async getMyPayments(params = {}) {
    return apiClient.get(`/me/payments${toQuery(params)}`);
  },

  async getMyDonations(params = {}) {
    return apiClient.get(`/me/donations${toQuery(params)}`);
  },
};

export default reportService;

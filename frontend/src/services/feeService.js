import apiClient from './apiClient';

/**
 * Service cho Khoản thu, Đợt thu phí, Nghĩa vụ phí & Đóng góp tự nguyện (Thành viên 3 - Long - F05).
 */
export const feeService = {
  // --- 1. Loại phí bắt buộc & Đơn giá mặc định ---
  async getFeeTypes(includeInactive = false) {
    const query = includeInactive ? '?includeInactive=true' : '';
    return apiClient.get(`/fee-types${query}`);
  },

  async getFeeTypeById(feeTypeId) {
    return apiClient.get(`/fee-types/${feeTypeId}`);
  },

  async updateDefaultUnitPrice(feeTypeId, defaultUnitPrice) {
    return apiClient.patch(`/fee-types/${feeTypeId}/default-price`, { defaultUnitPrice });
  },

  // --- 2. Đợt thu phí bắt buộc & Nghĩa vụ phí ---
  async previewFeeCampaign(data, params = {}) {
    const query = new URLSearchParams();
    if (params.page !== undefined) query.append('page', params.page);
    if (params.size !== undefined) query.append('size', params.size);
    const queryString = query.toString() ? `?${query.toString()}` : '';
    return apiClient.post(`/fee-campaigns/preview${queryString}`, data);
  },

  async createFeeCampaign(data) {
    return apiClient.post('/fee-campaigns', data);
  },

  async getFeeCampaigns(params = {}) {
    const query = new URLSearchParams();
    if (params.feeTypeId) query.append('feeTypeId', params.feeTypeId);
    if (params.feePeriod) query.append('feePeriod', params.feePeriod);
    if (params.status) query.append('status', params.status);
    if (params.page !== undefined) query.append('page', params.page);
    if (params.size !== undefined) query.append('size', params.size);
    const queryString = query.toString() ? `?${query.toString()}` : '';
    return apiClient.get(`/fee-campaigns${queryString}`);
  },

  async getFeeCampaignById(campaignId) {
    return apiClient.get(`/fee-campaigns/${campaignId}`);
  },

  async updateFeeCampaign(campaignId, data) {
    return apiClient.patch(`/fee-campaigns/${campaignId}`, data);
  },

  async cancelFeeCampaign(campaignId) {
    return apiClient.post(`/fee-campaigns/${campaignId}/cancel`, {});
  },

  async getFeeObligations(params = {}) {
    const query = new URLSearchParams();
    if (params.campaignId) query.append('campaignId', params.campaignId);
    if (params.apartmentId) query.append('apartmentId', params.apartmentId);
    if (params.paymentStatus) query.append('paymentStatus', params.paymentStatus);
    if (params.page !== undefined) query.append('page', params.page);
    if (params.size !== undefined) query.append('size', params.size);
    const queryString = query.toString() ? `?${query.toString()}` : '';
    return apiClient.get(`/fee-obligations${queryString}`);
  },

  async getFeeObligationById(obligationId) {
    return apiClient.get(`/fee-obligations/${obligationId}`);
  },

  async adjustFeeObligationAmount(obligationId, data) {
    return apiClient.patch(`/fee-obligations/${obligationId}/amount`, data);
  },

  async getFeeObligationHistory(obligationId) {
    return apiClient.get(`/fee-obligations/${obligationId}/history`);
  },

  // --- 3. Chiến dịch Đóng góp tự nguyện (Không sinh công nợ) ---
  async createDonationCampaign(data) {
    return apiClient.post('/donation-campaigns', data);
  },

  async getDonationCampaigns(params = {}) {
    const query = new URLSearchParams();
    if (params.status) query.append('status', params.status);
    if (params.page !== undefined) query.append('page', params.page);
    if (params.size !== undefined) query.append('size', params.size);
    const queryString = query.toString() ? `?${query.toString()}` : '';
    return apiClient.get(`/donation-campaigns${queryString}`);
  },

  async getDonationCampaignById(donationCampaignId) {
    return apiClient.get(`/donation-campaigns/${donationCampaignId}`);
  },

  async updateDonationCampaign(donationCampaignId, data) {
    return apiClient.patch(`/donation-campaigns/${donationCampaignId}`, data);
  },

  async activateDonationCampaign(donationCampaignId) {
    return apiClient.post(`/donation-campaigns/${donationCampaignId}/activate`, {});
  },

  async closeDonationCampaign(donationCampaignId) {
    return apiClient.post(`/donation-campaigns/${donationCampaignId}/close`, {});
  },

  async cancelDonationCampaign(donationCampaignId) {
    return apiClient.post(`/donation-campaigns/${donationCampaignId}/cancel`, {});
  },
};

export default feeService;

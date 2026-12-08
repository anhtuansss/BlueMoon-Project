import apiClient from './apiClient';

/** Service khiếu nại (F09 - Tuấn). */
export const complaintService = {
  // { status, keyword, page, size } -> { items, page, size, totalElements, totalPages }
  async getComplaints(params = {}) {
    const query = new URLSearchParams();
    Object.entries(params).forEach(([key, value]) => {
      if (value !== undefined && value !== null && value !== '') query.append(key, value);
    });
    const text = query.toString();
    return apiClient.get(`/complaints${text ? `?${text}` : ''}`);
  },

  async createComplaint(data) {
    return apiClient.post('/complaints', data);
  },

  // { status: 'IN_PROGRESS' | 'RESOLVED', responseContent }
  async updateComplaint(id, data) {
    return apiClient.patch(`/complaints/${id}`, data);
  },
};

export default complaintService;

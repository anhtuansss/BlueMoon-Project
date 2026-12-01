import apiClient from './apiClient';

/** Ghép query string, bỏ qua tham số rỗng. */
function toQuery(params = {}) {
  const query = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') query.append(key, value);
  });
  const text = query.toString();
  return text ? `?${text}` : '';
}

/**
 * Service cho Căn hộ, Hộ gia đình và Cư dân (Thành viên 2 - Thành - F02, F03).
 * Các hàm danh sách nhận { keyword, page, size } và trả về { items, page, size, totalElements, totalPages }.
 */
export const apartmentService = {
  // Căn hộ (Apartments)
  async getApartments(params) {
    return apiClient.get(`/apartments${toQuery(params)}`);
  },

  async getApartmentById(id) {
    return apiClient.get(`/apartments/${id}`);
  },

  async getApartmentResidents(id, params) {
    return apiClient.get(`/apartments/${id}/residents${toQuery(params)}`);
  },

  async getApartmentHouseholds(id) {
    return apiClient.get(`/apartments/${id}/households`);
  },

  async createApartment(data) {
    return apiClient.post('/apartments', data);
  },

  async updateApartment(id, data) {
    return apiClient.put(`/apartments/${id}`, data);
  },

  async deactivateApartment(id) {
    return apiClient.delete(`/apartments/${id}`);
  },

  async activateApartment(id) {
    return apiClient.post(`/apartments/${id}/activate`);
  },

  // Cư dân (Residents)
  async getResidents(params) {
    return apiClient.get(`/residents${toQuery(params)}`);
  },

  async getResidentById(id) {
    return apiClient.get(`/residents/${id}`);
  },

  async createResident(data) {
    return apiClient.post('/residents', data);
  },

  async updateResident(id, data) {
    return apiClient.patch(`/residents/${id}`, data);
  },

  async getMyResidence() {
    return apiClient.get('/me/residence');
  },

  // Hộ gia đình (Households)
  async getHouseholds(params) {
    return apiClient.get(`/households${toQuery(params)}`);
  },

  async getHouseholdById(id) {
    return apiClient.get(`/households/${id}`);
  },

  async createHousehold(data) {
    return apiClient.post('/households', data);
  },

  async updateHousehold(id, data) {
    return apiClient.patch(`/households/${id}`, data);
  },

  async addHouseholdMember(householdId, data) {
    return apiClient.post(`/households/${householdId}/members`, data);
  },

  // Biến động cư trú (F04)
  async moveOutHousehold(householdId, data) {
    return apiClient.post(`/households/${householdId}/move-out`, data);
  },

  async removeHouseholdMember(householdId, personId, data) {
    return apiClient.post(`/households/${householdId}/members/${personId}/move-out`, data);
  },

  async getHouseholdHistory(householdId) {
    return apiClient.get(`/households/${householdId}/history`);
  },

  async getResidenceChanges(params) {
    return apiClient.get(`/residence-changes${toQuery(params)}`);
  },

  async createResidenceChange(data) {
    return apiClient.post('/residence-changes', data);
  },

  async endResidenceChange(id, data) {
    return apiClient.post(`/residence-changes/${id}/end`, data);
  },
};

export default apartmentService;

// Health check nằm ngoài /v1 nên bỏ hậu tố này khỏi địa chỉ API dùng chung
const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api').replace(/\/v1\/?$/, '');

export const healthService = {
  async getHealthStatus() {
    const response = await fetch(`${API_BASE_URL}/health`, {
      method: 'GET',
      headers: {
        'Content-Type': 'application/json',
      },
    });

    if (!response.ok) {
      throw new Error(`Health check failed with status: ${response.status}`);
    }

    return response.json();
  },
};

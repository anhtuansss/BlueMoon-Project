const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1';

function getStoredToken() {
  return localStorage.getItem('token') || sessionStorage.getItem('token');
}

function clearAuthStorage() {
  localStorage.removeItem('token');
  localStorage.removeItem('user');
  sessionStorage.removeItem('token');
  sessionStorage.removeItem('user');
}

// GET giống hệt nhau đang chạy dùng chung một kết quả: không gọi máy chủ hai lần cho cùng một dữ liệu.
// Khóa gồm cả token nên hai tài khoản không bao giờ dùng chung kết quả. Chỉ áp dụng khi không có `signal`.
const inFlightGets = new Map();

export function request(endpoint, options = {}) {
  const method = (options.method || 'GET').toUpperCase();
  if (method !== 'GET') {
    // Sau một thao tác ghi, GET đang chạy có thể chứa dữ liệu cũ nên không dùng chung nữa.
    inFlightGets.clear();
    return send(endpoint, options);
  }
  if (options.signal) return send(endpoint, options);
  const key = `${getStoredToken() || ''} ${endpoint}`;
  const running = inFlightGets.get(key);
  if (running) return running;
  const promise = send(endpoint, options).finally(() => inFlightGets.delete(key));
  inFlightGets.set(key, promise);
  return promise;
}

/**
 * apiClient - Tiện ích gửi HTTP request chuẩn hóa cho toàn dự án BlueMoon
 */
async function send(endpoint, options = {}) {
  const url = `${API_BASE_URL}${endpoint.startsWith('/') ? endpoint : `/${endpoint}`}`;
  const token = getStoredToken();

  const headers = {
    'Content-Type': 'application/json',
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...options.headers,
  };

  const config = {
    ...options,
    headers,
  };

  const response = await fetch(url, config);

  if (response.status === 401) {
    // Xử lý hết hạn token hoặc chưa đăng nhập
    clearAuthStorage();
  }

  // Tải file (options.blob): thành công trả Blob; lỗi vẫn đọc JSON bên dưới để lấy thông báo.
  if (options.blob && response.ok) return response.blob();

  const data = await response.json().catch(() => null);

  if (!response.ok) {
    const errorMessage = data?.error?.message || data?.message || `Lỗi HTTP ${response.status}`;
    const error = new Error(errorMessage);
    error.status = response.status;
    error.code = data?.error?.code;
    error.details = data?.error?.details;
    throw error;
  }

  // Chuẩn hóa trả về data từ ApiResponse envelope
  return data?.data !== undefined ? data.data : data;
}

export const apiClient = {
  get: (endpoint, options) => request(endpoint, { ...options, method: 'GET' }),
  post: (endpoint, body, options) => request(endpoint, { ...options, method: 'POST', body: JSON.stringify(body) }),
  put: (endpoint, body, options) => request(endpoint, { ...options, method: 'PUT', body: JSON.stringify(body) }),
  patch: (endpoint, body, options) => request(endpoint, { ...options, method: 'PATCH', body: JSON.stringify(body) }),
  delete: (endpoint, options) => request(endpoint, { ...options, method: 'DELETE' }),
};

export default apiClient;

import apiClient from './apiClient';

const REMEMBERED_USERNAME_KEY = 'rememberedUsername';

function clearSession() {
  localStorage.removeItem('token');
  localStorage.removeItem('user');
  sessionStorage.removeItem('token');
  sessionStorage.removeItem('user');
}

/**
 * Service xác thực & phân quyền (Thành viên 1 - Nguyên - F01).
 */
export const authService = {
  async login(username, password, rememberMe = true) {
    const data = await apiClient.post('/auth/login', { username, password });
    // Khớp LoginResponse của backend: { token, tokenType, accountId, personId, username, role, fullName }
    if (data?.token) {
      clearSession();
      const targetStorage = rememberMe ? localStorage : sessionStorage;
      const { accountId, personId, username: name, role, fullName } = data;
      targetStorage.setItem('token', data.token);
      targetStorage.setItem('user', JSON.stringify({ accountId, personId, username: name, role, fullName }));
      if (rememberMe) {
        localStorage.setItem(REMEMBERED_USERNAME_KEY, name || username);
      } else {
        localStorage.removeItem(REMEMBERED_USERNAME_KEY);
      }
    }
    return data;
  },

  async logout() {
    try {
      await apiClient.post('/auth/logout');
    } catch {
      // Ignored
    } finally {
      clearSession();
    }
  },

  async getCurrentUser() {
    return apiClient.get('/auth/me');
  },

  async changePassword(currentPassword, newPassword) {
    return apiClient.post('/auth/change-password', { currentPassword, newPassword });
  },

  getToken() {
    return localStorage.getItem('token') || sessionStorage.getItem('token');
  },

  getUser() {
    const raw = localStorage.getItem('user') || sessionStorage.getItem('user');
    if (!raw) return null;
    try {
      return JSON.parse(raw);
    } catch {
      return null;
    }
  },

  getRememberedUsername() {
    return localStorage.getItem(REMEMBERED_USERNAME_KEY) || '';
  },

  isAuthenticated() {
    return !!this.getToken();
  },

  getUserRole() {
    const user = this.getUser();
    return user?.role || null;
  },

  getHomeRoute(role = this.getUserRole()) {
    if (role === 'RESIDENT') return '/resident-portal';
    if (role === 'BQT' || role === 'NV') return '/dashboard';
    return '/login';
  },
};

export default authService;

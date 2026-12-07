import { apiRequest, refreshAccessToken } from './apiClient.js';

export const authService = {
  register: async ({ fullName, email, password, phone }) => {
    return apiRequest('/auth/register', {
      method: 'POST',
      body: JSON.stringify({
        fullName: fullName?.trim(),
        email: email?.trim().toLowerCase(),
        password,
        phone: phone?.trim()
      })
    });
  },

  login: async ({ email, password }) => {
    return apiRequest('/auth/login', {
      method: 'POST',
      body: JSON.stringify({
        email: email?.trim().toLowerCase(),
        password
      })
    });
  },

  refresh: async () => {
    return refreshAccessToken();
  },

  logout: async () => {
    return apiRequest('/auth/logout', {
      method: 'POST'
    });
  },

  logoutAll: async ({ keepCurrent = true } = {}) => {
    return apiRequest(`/auth/logout-all?keepCurrent=${keepCurrent ? 'true' : 'false'}`, {
      method: 'POST'
    });
  },

  changePassword: async ({ currentPassword, newPassword }) => {
    return apiRequest('/auth/change-password', {
      method: 'POST',
      body: JSON.stringify({ currentPassword, newPassword })
    });
  },

  forgotPassword: async ({ email }) => {
    return apiRequest('/auth/forgot-password', {
      method: 'POST',
      body: JSON.stringify({ email: email?.trim().toLowerCase() })
    });
  },

  resetPassword: async ({ token, newPassword }) => {
    return apiRequest('/auth/reset-password', {
      method: 'POST',
      body: JSON.stringify({ token: token?.trim(), newPassword })
    });
  }
};

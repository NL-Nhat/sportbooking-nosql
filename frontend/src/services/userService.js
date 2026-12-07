import { apiRequest, isAccessTokenExpired, refreshAccessToken, ApiClientError } from './apiClient.js';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8081/api/v1';

function normalizeUser(user) {
  if (!user) return null;
  const resolvedId = user.id || user._id;
  return {
    ...user,
    id: resolvedId,
    _id: resolvedId,
    roles: Array.isArray(user.roles) ? user.roles : ['CUSTOMER'],
    ownerStatus: user.ownerStatus || 'NOT_REGISTERED',
    status: user.status || 'ACTIVE'
  };
}

export const userService = {
  getMe: async () => {
    const response = await apiRequest('/users/me', { method: 'GET' });
    return normalizeUser(response?.data);
  },

  updateMe: async ({ fullName, phone, avatar, address }) => {
    const payload = {};
    if (fullName !== undefined) payload.fullName = fullName?.trim();
    if (phone !== undefined) payload.phone = phone?.trim();
    if (avatar !== undefined) payload.avatar = avatar;
    if (address !== undefined) payload.address = address;

    const response = await apiRequest('/users/me', {
      method: 'PATCH',
      body: JSON.stringify(payload)
    });
    return normalizeUser(response?.data);
  },

  uploadAvatar: async (file) => {
    if (!file) throw new Error('Vui lòng chọn file ảnh đại diện.');

    let token = localStorage.getItem('sb_access_token');
    if (token && isAccessTokenExpired(token)) {
      try {
        token = await refreshAccessToken();
      } catch {
        token = null;
      }
    }

    const formData = new FormData();
    formData.append('file', file);

    let response;
    try {
      response = await fetch(`${API_BASE_URL}/users/me/avatar`, {
        method: 'POST',
        credentials: 'include',
        headers: {
          ...(token ? { Authorization: `Bearer ${token}` } : {})
        },
        body: formData
      });
    } catch {
      throw new ApiClientError('Không thể kết nối tới máy chủ Backend để tải ảnh đại diện.', {
        status: 0,
        errorCode: 'NETWORK_ERROR'
      });
    }

    const payload = await response.json().catch(() => null);
    if (!response.ok || (payload && payload.success === false)) {
      throw new ApiClientError(payload?.message || 'Cập nhật ảnh đại diện thất bại.', {
        status: response.status,
        errorCode: payload?.error?.code || 'UPLOAD_ERROR'
      });
    }
    return normalizeUser(payload?.data);
  },

  removeAvatar: async () => {
    const response = await apiRequest('/users/me/avatar', { method: 'DELETE' });
    return normalizeUser(response?.data);
  },

  getMySessions: async () => {
    const response = await apiRequest('/users/me/sessions', { method: 'GET' });
    const list = Array.isArray(response?.data) ? response.data : [];
    return list.map((s) => ({
      ...s,
      id: s.id || s._id,
      _id: s.id || s._id
    }));
  },

  revokeSession: async (sessionId) => {
    return apiRequest(`/users/me/sessions/${encodeURIComponent(sessionId)}`, {
      method: 'DELETE'
    });
  }
};

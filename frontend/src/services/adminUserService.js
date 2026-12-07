import { apiRequest } from './apiClient.js';

function normalizeAdminUser(u) {
  if (!u) return null;
  const resolvedId = u.id || u._id;
  return {
    ...u,
    id: resolvedId,
    _id: resolvedId,
    roles: Array.isArray(u.roles) ? u.roles : []
  };
}

export const adminUserService = {
  getUsers: async ({ keyword = '', role = '', status = '', page = 0, size = 20 } = {}) => {
    const params = new URLSearchParams();
    if (keyword && keyword.trim()) params.set('keyword', keyword.trim());
    if (role && role !== 'ALL') params.set('role', role);
    if (status && status !== 'ALL') params.set('status', status);
    params.set('page', String(page));
    params.set('size', String(size));

    const response = await apiRequest(`/admin/users?${params.toString()}`, {
      method: 'GET'
    });
    const list = Array.isArray(response?.data) ? response.data : [];
    return {
      items: list.map(normalizeAdminUser),
      meta: response?.meta || null
    };
  },

  getUserById: async (id) => {
    const response = await apiRequest(`/admin/users/${encodeURIComponent(id)}`, {
      method: 'GET'
    });
    return normalizeAdminUser(response?.data);
  },

  updateUserStatus: async (id, { status, reason = '' }) => {
    const response = await apiRequest(`/admin/users/${encodeURIComponent(id)}/status`, {
      method: 'PATCH',
      body: JSON.stringify({ status, reason: reason?.trim() || '' })
    });
    return normalizeAdminUser(response?.data);
  },

  forceLogout: async (id) => {
    return apiRequest(`/admin/users/${encodeURIComponent(id)}/force-logout`, {
      method: 'POST'
    });
  }
};

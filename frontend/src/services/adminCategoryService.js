import { apiRequest } from './apiClient.js';

function normalizeCategory(cat) {
  if (!cat) return null;
  const resolvedId = cat.id || cat._id;
  const status = cat.status || 'ACTIVE';
  return {
    ...cat,
    id: resolvedId,
    _id: resolvedId,
    status,
    isActive: status === 'ACTIVE',
    icon: cat.icon || ''
  };
}

export const adminCategoryService = {
  getCategories: async ({ keyword = '', status = '' } = {}) => {
    const params = new URLSearchParams();
    if (keyword && keyword.trim()) params.set('keyword', keyword.trim());
    if (status && status !== 'ALL') params.set('status', status);
    const qs = params.toString();
    const response = await apiRequest(qs ? `/admin/categories?${qs}` : '/admin/categories', {
      method: 'GET'
    });
    const list = Array.isArray(response?.data) ? response.data : [];
    return list.map(normalizeCategory);
  },

  createCategory: async ({ code, name, description, icon, status = 'ACTIVE' }) => {
    const response = await apiRequest('/admin/categories', {
      method: 'POST',
      body: JSON.stringify({
        code: code?.trim().toUpperCase(),
        name: name?.trim(),
        description: description?.trim() || '',
        icon: icon?.trim() || '',
        status
      })
    });
    return normalizeCategory(response?.data);
  },

  updateCategory: async (id, { code, name, description, icon, status }) => {
    const payload = {};
    if (code !== undefined) payload.code = code?.trim().toUpperCase();
    if (name !== undefined) payload.name = name?.trim();
    if (description !== undefined) payload.description = description?.trim();
    if (icon !== undefined) payload.icon = icon?.trim();
    if (status !== undefined) payload.status = status;

    const response = await apiRequest(`/admin/categories/${encodeURIComponent(id)}`, {
      method: 'PATCH',
      body: JSON.stringify(payload)
    });
    return normalizeCategory(response?.data);
  },

  updateStatus: async (id, status) => {
    const response = await apiRequest(`/admin/categories/${encodeURIComponent(id)}/status`, {
      method: 'PATCH',
      body: JSON.stringify({ status })
    });
    return normalizeCategory(response?.data);
  }
};

import { apiRequest } from './apiClient.js';

function normalizeApplication(app) {
  if (!app) return null;
  const resolvedId = app.id || app._id;
  return {
    ...app,
    id: resolvedId,
    _id: resolvedId,
    documents: Array.isArray(app.documents) ? app.documents : []
  };
}

export const ownerApplicationService = {
  getMyApplication: async () => {
    const response = await apiRequest('/owner-applications/me', { method: 'GET' });
    return normalizeApplication(response?.data);
  },

  submitApplication: async ({ businessName, businessAddress, contactPhone, documents }) => {
    const response = await apiRequest('/owner-applications', {
      method: 'POST',
      body: JSON.stringify({
        businessName: businessName?.trim(),
        businessAddress,
        contactPhone: contactPhone?.trim(),
        documents: Array.isArray(documents) ? documents : []
      })
    });
    return normalizeApplication(response?.data);
  },

  getAdminApplications: async ({ status = '', keyword = '', page = 0, size = 50 } = {}) => {
    const params = new URLSearchParams();
    if (status && status !== 'ALL') params.set('status', status);
    if (keyword && keyword.trim()) params.set('keyword', keyword.trim());
    params.set('page', String(page));
    params.set('size', String(size));

    const response = await apiRequest(`/admin/owner-applications?${params.toString()}`, {
      method: 'GET'
    });
    const list = Array.isArray(response?.data) ? response.data : [];
    return {
      items: list.map(normalizeApplication),
      meta: response?.meta || null
    };
  },

  getAdminApplicationById: async (id) => {
    const response = await apiRequest(`/admin/owner-applications/${encodeURIComponent(id)}`, {
      method: 'GET'
    });
    return normalizeApplication(response?.data);
  },

  approveApplication: async (id) => {
    const response = await apiRequest(`/admin/owner-applications/${encodeURIComponent(id)}/approve`, {
      method: 'POST'
    });
    return normalizeApplication(response?.data);
  },

  rejectApplication: async (id, rejectionReason) => {
    const response = await apiRequest(`/admin/owner-applications/${encodeURIComponent(id)}/reject`, {
      method: 'POST',
      body: JSON.stringify({ rejectionReason: rejectionReason?.trim() })
    });
    return normalizeApplication(response?.data);
  }
};

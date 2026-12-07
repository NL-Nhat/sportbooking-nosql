import { apiRequest } from './apiClient.js';

function normalizeComplaint(c) {
  if (!c) return null;
  const resolvedId = c.id || c._id;
  return {
    ...c,
    id: resolvedId,
    _id: resolvedId,
    images: Array.isArray(c.images) ? c.images : []
  };
}

export const adminComplaintService = {
  getComplaints: async ({ status = '', keyword = '', page = 0, size = 50 } = {}) => {
    const params = new URLSearchParams();
    if (status && status !== 'ALL') params.set('status', status);
    if (keyword && keyword.trim()) params.set('keyword', keyword.trim());
    params.set('page', String(page));
    params.set('size', String(size));

    const response = await apiRequest(`/admin/complaints?${params.toString()}`, {
      method: 'GET'
    });
    const list = Array.isArray(response?.data) ? response.data : [];
    return {
      items: list.map(normalizeComplaint),
      meta: response?.meta || null
    };
  },

  getComplaintById: async (id) => {
    const response = await apiRequest(`/admin/complaints/${encodeURIComponent(id)}`, {
      method: 'GET'
    });
    return normalizeComplaint(response?.data);
  },

  resolveComplaint: async (id, { status, decision = '', note }) => {
    const response = await apiRequest(`/admin/complaints/${encodeURIComponent(id)}/resolve`, {
      method: 'POST',
      body: JSON.stringify({
        status,
        decision: decision?.trim() || '',
        note: note?.trim()
      })
    });
    return normalizeComplaint(response?.data);
  }
};

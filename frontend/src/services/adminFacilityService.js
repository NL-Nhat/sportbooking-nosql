import { apiRequest } from './apiClient.js';

function normalizeAdminFacility(fac) {
  if (!fac) return null;
  const resolvedId = fac.id || fac._id;
  return {
    ...fac,
    id: resolvedId,
    _id: resolvedId,
    images: Array.isArray(fac.images) ? fac.images : [],
    amenities: Array.isArray(fac.amenities) ? fac.amenities : []
  };
}

export const adminFacilityService = {
  getFacilities: async ({ status = '', keyword = '', page = 0, size = 100 } = {}) => {
    const params = new URLSearchParams();
    if (status && status !== 'ALL') params.set('status', status);
    if (keyword && keyword.trim()) params.set('keyword', keyword.trim());
    params.set('page', String(page));
    params.set('size', String(size));

    const response = await apiRequest(`/admin/facilities?${params.toString()}`, {
      method: 'GET'
    });
    const list = Array.isArray(response?.data) ? response.data : [];
    return {
      items: list.map(normalizeAdminFacility),
      meta: response?.meta || null
    };
  },

  getFacilityById: async (id) => {
    const response = await apiRequest(`/admin/facilities/${encodeURIComponent(id)}`, {
      method: 'GET'
    });
    return normalizeAdminFacility(response?.data);
  },

  approveFacility: async (id) => {
    const response = await apiRequest(`/admin/facilities/${encodeURIComponent(id)}/approve`, {
      method: 'PATCH'
    });
    return normalizeAdminFacility(response?.data);
  },

  rejectFacility: async (id, reason = '') => {
    const response = await apiRequest(`/admin/facilities/${encodeURIComponent(id)}/reject`, {
      method: 'PATCH',
      body: JSON.stringify({ rejectionReason: reason?.trim(), reason: reason?.trim() })
    });
    return normalizeAdminFacility(response?.data);
  }
};

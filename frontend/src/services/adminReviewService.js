import { apiRequest } from './apiClient.js';

function normalizeReview(rev) {
  if (!rev) return null;
  const resolvedId = rev.id || rev._id;
  return {
    ...rev,
    id: resolvedId,
    _id: resolvedId,
    images: Array.isArray(rev.images) ? rev.images : []
  };
}

export const adminReviewService = {
  getReviews: async ({ rating = '', status = '', facilityId = '', keyword = '', page = 0, size = 50 } = {}) => {
    const params = new URLSearchParams();
    if (rating && String(rating) !== 'ALL') params.set('rating', String(rating));
    if (status && status !== 'ALL') params.set('status', status);
    if (facilityId && facilityId.trim()) params.set('facilityId', facilityId.trim());
    if (keyword && keyword.trim()) params.set('keyword', keyword.trim());
    params.set('page', String(page));
    params.set('size', String(size));

    const response = await apiRequest(`/admin/reviews?${params.toString()}`, {
      method: 'GET'
    });
    const list = Array.isArray(response?.data) ? response.data : [];
    return {
      items: list.map(normalizeReview),
      meta: response?.meta || null
    };
  },

  updateStatus: async (id, status) => {
    const response = await apiRequest(`/admin/reviews/${encodeURIComponent(id)}/status`, {
      method: 'PATCH',
      body: JSON.stringify({ status })
    });
    return normalizeReview(response?.data);
  }
};

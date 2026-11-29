import { apiRequest } from './apiClient.js';

function normalizeOwnerReview(review) {
  if (!review) return null;
  const resolvedId = review.id || review._id;
  return {
    ...review,
    id: resolvedId,
    _id: resolvedId,
    images: Array.isArray(review.images) ? review.images : []
  };
}

export const ownerReviewService = {
  /**
   * Lấy danh sách đánh giá tại các cơ sở của Chủ sân
   * GET /api/v1/owner/reviews?facilityId=...&rating=...
   */
  getOwnerReviews: async ({ facilityId = '', rating = '' } = {}) => {
    const params = new URLSearchParams();
    if (facilityId && facilityId.trim()) {
      params.set('facilityId', facilityId.trim());
    }
    if (rating && String(rating).trim() && rating !== 'ALL') {
      params.set('rating', String(rating).trim());
    }
    const queryString = params.toString();
    const endpoint = queryString ? `/owner/reviews?${queryString}` : '/owner/reviews';

    const response = await apiRequest(endpoint, {
      method: 'GET'
    });
    const list = Array.isArray(response?.data) ? response.data : [];
    return list.map(normalizeOwnerReview);
  },

  /**
   * Gửi phản hồi cho đánh giá của khách hàng
   * POST /api/v1/owner/reviews/{id}/reply
   */
  replyReview: async (reviewId, content) => {
    const response = await apiRequest(`/owner/reviews/${encodeURIComponent(reviewId)}/reply`, {
      method: 'POST',
      body: JSON.stringify({ content: content?.trim() })
    });
    return normalizeOwnerReview(response?.data);
  }
};


import { apiRequest } from './apiClient.js';

export const customerReviewService = {

  // Gui danh gia san
  createReview: async ({
    bookingId,
    rating,
    content,
    images = []
  }) => {

    const response = await apiRequest('/reviews', {
      method: 'POST',
      body: JSON.stringify({
        bookingId,
        rating,
        content: content.trim(),
        images
      })
    });

    const review = response?.data;

    if (
      response?.success !== true ||
      !review?.id ||
      review.bookingId !== bookingId ||
      review.status !== 'VISIBLE'
    ) {
      throw new Error(
        'Chưa xác nhận được kết quả gửi đánh giá.'
      );
    }

    return review;
  },

  // Lay danh sach danh gia cong khai
  getPublicReviews: async ({
    facilityId,
    courtId,
    page = 0,
    size = 5
  } = {}) => {

    const params = new URLSearchParams({
      page: String(page),
      size: String(size)
    });

    if (facilityId) {
      params.set('facilityId', facilityId);
    }

    if (courtId) {
      params.set('courtId', courtId);
    }

    const response = await apiRequest(
      `/reviews?${params.toString()}`
    );

    if (
      response?.success !== true ||
      !Array.isArray(response?.data) ||
      !response?.meta ||
      !Number.isInteger(response.meta.totalPages) ||
      !Number.isInteger(response.meta.totalElements)
    ) {
      throw new Error(
        'Dữ liệu đánh giá công khai không hợp lệ.'
      );
    }

    return {
      data: response.data,
      meta: response.meta
    };
  },


  // Lay danh sach danh gia cua toi
  getMyReviews: async ({
    page = 0,
    size = 10
  } = {}) => {

    const params = new URLSearchParams({
      page: String(page),
      size: String(size)
    });

    const response = await apiRequest(
      `/reviews/me?${params.toString()}`
    );

    if (
      response?.success !== true ||
      !Array.isArray(response?.data) ||
      !response?.meta ||
      !Number.isInteger(response.meta.totalPages) ||
      !Number.isInteger(response.meta.totalElements)
    ) {
      throw new Error(
        'Dữ liệu danh sách đánh giá không hợp lệ.'
      );
    }

    return {
      data: response.data,
      meta: response.meta
    };
  }
};

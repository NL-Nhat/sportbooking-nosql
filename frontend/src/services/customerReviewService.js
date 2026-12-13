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
  }
};
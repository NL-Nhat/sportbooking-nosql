
import { apiRequest } from './apiClient.js';

// Lưu yêu cầu đang chờ xác nhận trong phiên trình duyệt
const PREFIX = 'sb_customer_booking_attempt:';

export const readBookingAttempt = (scope) => {
  try {
    const saved = sessionStorage.getItem(PREFIX + scope);

    return saved ? JSON.parse(saved) : null;
  } catch {
    return null;
  }
};

export const saveBookingAttempt = (scope, attempt) => {
  sessionStorage.setItem(
    PREFIX + scope,
    JSON.stringify(attempt)
  );
};

export const clearBookingAttempt = (scope) => {
  sessionStorage.removeItem(PREFIX + scope);
};

export const customerBookingService = {

  // Tạo booking và giữ chỗ
  createBooking: async (request, idempotencyKey) => {
    const response = await apiRequest('/bookings', {
      method: 'POST',
      headers: {
        'Idempotency-Key': idempotencyKey
      },
      body: JSON.stringify(request)
    });

    const booking = response?.data;

    if (!booking?.bookingId) {
      throw new Error(
        'Chưa xác nhận được kết quả tạo đơn đặt sân.'
      );
    }

    return booking;
  },

  // Lấy chi tiết booking
  getById: async (bookingId) => {
    const response = await apiRequest(
      `/bookings/${encodeURIComponent(bookingId)}`
    );

    if (response?.data?.bookingId !== bookingId) {
      throw new Error(
        'Dữ liệu đơn đặt sân không hợp lệ.'
      );
    }

    return response.data;
  }
};

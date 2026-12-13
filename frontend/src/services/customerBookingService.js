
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

// Huy don va hoan tien mo phong
cancelBooking: async (bookingId, reason) => {
  const response = await apiRequest(
    `/bookings/${encodeURIComponent(bookingId)}/cancel`,
    {
      method: 'POST',
      body: JSON.stringify({
        reason: reason.trim()
      })
    }
  );

  const result = response?.data;

  if (
    response?.success !== true ||
    result?.bookingId !== bookingId ||
    result?.status !== 'CANCELLED' ||
    result?.paymentStatus !== 'REFUNDED' ||
    result?.provider !== 'DEMO' ||
    !result?.refundPaymentId ||
    !Number.isFinite(Number(result.refundAmount)) ||
    Number(result.refundAmount) <= 0
  ) {
    throw new Error(
      'Chưa thể xác nhận kết quả hủy đơn và hoàn tiền.'
    );
  }

  return result;
},


// Lay lich su dat san cua khach hang
getMyBookings: async ({
  status = 'ALL',
  keyword = '',
  page = 0,
  size = 10,
  sort = 'createdAt,desc'
} = {}) => {

  const params = new URLSearchParams({
    page: String(page),
    size: String(size),
    sort
  });

  if (status !== 'ALL') {
    params.set('status', status);
  }

  if (keyword.trim()) {
    params.set('keyword', keyword.trim());
  }

  const response = await apiRequest(
    `/bookings/me?${params.toString()}`
  );

  if (
    response?.success !== true ||
    !Array.isArray(response?.data) ||
    !response?.meta ||
    !Number.isInteger(response.meta.totalPages) ||
    !Number.isInteger(response.meta.totalElements) ||
    !response.data.every(b =>
      typeof b?.bookingId === 'string' &&
      typeof b?.courtId === 'string' &&
      typeof b?.bookingCode === 'string'
    )
  ) {
    throw new Error(
      'Dữ liệu lịch sử đặt sân không hợp lệ.'
    );
  }

  return {
    data: response.data,
    meta: response.meta
  };
},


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

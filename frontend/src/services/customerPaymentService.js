import { apiRequest } from './apiClient.js';

const PREFIX = 'sb_customer_payment_attempt:';

export const readPaymentAttempt = (scope) => {
  if (!scope) return null;
  try {
    const saved = sessionStorage.getItem(PREFIX + scope);
    return saved ? JSON.parse(saved) : null;
  } catch {
    return null;
  }
};

export const savePaymentAttempt = (scope, attempt) => {
  if (!scope) return;
  sessionStorage.setItem(PREFIX + scope, JSON.stringify(attempt));
};

export const clearPaymentAttempt = (scope) => {
  if (!scope) return;
  sessionStorage.removeItem(PREFIX + scope);
};

export const customerPaymentService = {
  // Tạo yêu cầu thanh toán (PENDING) với Idempotency-Key
  createPayment: async (bookingId, request, idempotencyKey) => {
    const response = await apiRequest(
      `/bookings/${encodeURIComponent(bookingId)}/payments`,
      {
        method: 'POST',
        headers: {
          'Idempotency-Key': idempotencyKey
        },
        body: JSON.stringify({
          paymentOption: request?.paymentOption
        })
      }
    );

    const payment = response?.data;
    if (!payment?.paymentId) {
      throw new Error('Chưa xác nhận được kết quả tạo yêu cầu thanh toán.');
    }

    return payment;
  },

  // Lấy chi tiết một giao dịch thanh toán của khách hàng
  getById: async (paymentId) => {
    const response = await apiRequest(
      `/payments/${encodeURIComponent(paymentId)}`
    );

    if (response?.data?.paymentId !== paymentId) {
      throw new Error('Dữ liệu giao dịch thanh toán không hợp lệ.');
    }

    return response.data;
  },

  // Lấy danh sách giao dịch thanh toán theo bookingId
  getByBookingId: async (bookingId) => {
    const response = await apiRequest(
      `/bookings/${encodeURIComponent(bookingId)}/payments`
    );

    return Array.isArray(response?.data) ? response.data : [];
  }
};

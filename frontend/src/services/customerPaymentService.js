import { apiRequest, ApiClientError } from './apiClient.js';

const PREFIX = 'sb_customer_payment_attempt:';

function isValidPaymentRecord(payment, expectedBookingId = null) {
  if (!payment || typeof payment !== 'object') {
    return false;
  }
  if (typeof payment.paymentId !== 'string' || payment.paymentId.trim() === '') {
    return false;
  }
  if (typeof payment.status !== 'string' || payment.status.trim() === '') {
    return false;
  }
  if (expectedBookingId && payment.bookingId !== expectedBookingId) {
    return false;
  }
  return true;
}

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

// Thanh toan mo phong phan tien con lai
payRemaining: async (bookingId) => {
  const response = await apiRequest(
    `/bookings/${encodeURIComponent(bookingId)}/pay-remaining`,
    {
      method: 'POST'
    }
  );

  const payment = response?.data;

  if (
    response?.success !== true ||
    !isValidPaymentRecord(payment, bookingId) ||
    payment.paymentType !== 'REMAINING' ||
    payment.status !== 'PAID' ||
    payment.provider !== 'DEMO' ||
    payment.projectedRemainingAmount == null ||
    Number(payment.projectedRemainingAmount) !== 0
  ) {
    throw new ApiClientError(
      'Chưa thể xác nhận kết quả thanh toán phần còn lại.',
      {
        status: 502,
        errorCode: 'UNCERTAIN_PAYMENT_RESULT'
      }
    );
  }

  return payment;
},

  // Thanh toan mo phong
  simulatePayment: async (paymentId, bookingId) => {
    const response = await apiRequest(
      `/payments/${encodeURIComponent(paymentId)}/simulate`,
      {
        method: 'POST'
      }
    );

    const payment = response?.data;

    if (
      response?.success !== true ||
      !isValidPaymentRecord(payment, bookingId) ||
      payment.paymentId !== paymentId ||
      payment.status !== 'PAID' ||
      payment.provider !== 'DEMO'
    ) {
      throw new ApiClientError(
        'Chưa thể xác nhận kết quả thanh toán mô phỏng.',
        { status: 502, errorCode: 'UNCERTAIN_PAYMENT_RESULT' }
      );
    }

    return payment;
  },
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
    if (response?.success !== true || !isValidPaymentRecord(payment, bookingId)) {
      throw new ApiClientError(
        'Phản hồi tạo yêu cầu thanh toán từ máy chủ không hợp lệ hoặc chưa thể xác nhận kết quả.',
        { status: 0, errorCode: 'UNCERTAIN_PAYMENT_RESULT' }
      );
    }

    return payment;
  },

  // Lấy chi tiết một giao dịch thanh toán của khách hàng
  getById: async (paymentId) => {
    const response = await apiRequest(
      `/payments/${encodeURIComponent(paymentId)}`
    );

    const payment = response?.data;
    if (
      response?.success !== true ||
      !isValidPaymentRecord(payment) ||
      payment.paymentId !== paymentId
    ) {
      throw new ApiClientError(
        'Dữ liệu giao dịch thanh toán không hợp lệ.',
        { status: 502, errorCode: 'INVALID_RESPONSE_FORMAT' }
      );
    }

    return payment;
  },

  // Lấy danh sách giao dịch thanh toán theo bookingId
  getByBookingId: async (bookingId) => {
    const response = await apiRequest(
      `/bookings/${encodeURIComponent(bookingId)}/payments`
    );

    if (response?.success !== true || !Array.isArray(response?.data)) {
      throw new ApiClientError(
        'Dữ liệu danh sách giao dịch thanh toán không hợp lệ.',
        { status: 502, errorCode: 'INVALID_RESPONSE_FORMAT' }
      );
    }

    const allValid = response.data.every((item) => isValidPaymentRecord(item, bookingId));
    if (!allValid) {
      throw new ApiClientError(
        'Dữ liệu giao dịch thanh toán trong danh sách không hợp lệ.',
        { status: 502, errorCode: 'INVALID_RESPONSE_FORMAT' }
      );
    }

    return response.data;
  }
};

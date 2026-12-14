import { apiRequest } from './apiClient.js';

export const customerComplaintService = {

  // Gui khieu nai qua API that
  createComplaint: async ({
    bookingId,
    subject,
    content,
    images = []
  }) => {

    const response = await apiRequest('/complaints', {
      method: 'POST',
      body: JSON.stringify({
        bookingId,
        subject: subject.trim(),
        content: content.trim(),
        images
      })
    });

    const complaint = response?.data;

    if (
      response?.success !== true ||
      !complaint?.id ||
      complaint.bookingId !== bookingId ||
      complaint.status !== 'OPEN'
    ) {
      const error = new Error(
        'Chưa xác nhận được kết quả gửi khiếu nại.'
      );

      error.errorCode = 'COMPLAINT_RESULT_UNKNOWN';

      throw error;
    }

    return complaint;
  },

  // Lay danh sach khieu nai cua khach hang
  getMyComplaints: async ({
    status = 'ALL',
    page = 0,
    size = 10
  } = {}) => {

    const params = new URLSearchParams({
      status,
      page: String(page),
      size: String(size)
    });

    const response = await apiRequest(
      `/complaints/me?${params.toString()}`
    );

    if (
      response?.success !== true ||
      !Array.isArray(response?.data) ||
      !response?.meta ||
      !Number.isInteger(response.meta.totalPages) ||
      !Number.isInteger(response.meta.totalElements)
    ) {
      throw new Error(
        'Dữ liệu danh sách khiếu nại không hợp lệ.'
      );
    }

    return {
      data: response.data,
      meta: response.meta
    };
  }
};
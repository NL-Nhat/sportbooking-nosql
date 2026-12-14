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
  }
};
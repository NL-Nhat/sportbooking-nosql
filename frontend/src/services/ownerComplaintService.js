import { apiRequest } from './apiClient.js';

function normalizeOwnerComplaint(complaint) {
  if (!complaint) return null;
  const resolvedId = complaint.id || complaint._id;
  return {
    ...complaint,
    id: resolvedId,
    _id: resolvedId,
    images: Array.isArray(complaint.images) ? complaint.images : []
  };
}

export const ownerComplaintService = {
  /**
   * Lấy danh sách khiếu nại tại các cơ sở của Chủ sân
   * GET /api/v1/owner/complaints?facilityId=...&status=...
   */
  getOwnerComplaints: async ({ facilityId = '', status = '' } = {}) => {
    const params = new URLSearchParams();
    if (facilityId && facilityId.trim()) {
      params.set('facilityId', facilityId.trim());
    }
    if (status && status.trim() && status !== 'ALL') {
      params.set('status', status.trim());
    }
    const queryString = params.toString();
    const endpoint = queryString ? `/owner/complaints?${queryString}` : '/owner/complaints';

    const response = await apiRequest(endpoint, {
      method: 'GET'
    });
    const list = Array.isArray(response?.data) ? response.data : [];
    return list.map(normalizeOwnerComplaint);
  },

  /**
   * Gửi phản hồi giải trình khiếu nại (chuyển trạng thái sang IN_PROGRESS)
   * POST /api/v1/owner/complaints/{id}/respond
   */
  respondComplaint: async (complaintId, content) => {
    const response = await apiRequest(
      `/owner/complaints/${encodeURIComponent(complaintId)}/respond`,
      {
        method: 'POST',
        body: JSON.stringify({ content: content?.trim() })
      }
    );
    return normalizeOwnerComplaint(response?.data);
  }
};

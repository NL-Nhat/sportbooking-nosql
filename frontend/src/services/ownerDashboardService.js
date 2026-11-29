import { apiRequest } from './apiClient.js';

export const ownerDashboardService = {
  /**
   * Thống kê doanh thu & báo cáo tài chính của Chủ sân
   * GET /api/v1/owner/revenue?from=...&to=...&facilityId=...
   */
  getOwnerRevenue: async ({ from = '', to = '', facilityId = '' } = {}) => {
    const params = new URLSearchParams();
    if (from && from.trim()) {
      params.set('from', from.trim());
    }
    if (to && to.trim()) {
      params.set('to', to.trim());
    }
    if (facilityId && facilityId.trim()) {
      params.set('facilityId', facilityId.trim());
    }
    const queryString = params.toString();
    const endpoint = queryString ? `/owner/revenue?${queryString}` : '/owner/revenue';

    const response = await apiRequest(endpoint, {
      method: 'GET'
    });
    const data = response?.data || {};
    return {
      ...data,
      totalPaidAmount: Number(data.totalPaidAmount) || 0,
      totalDepositCollected: Number(data.totalDepositCollected) || 0,
      totalRemainingAmount: Number(data.totalRemainingAmount) || 0,
      totalRefundAmount: Number(data.totalRefundAmount) || 0,
      averageOrderAmount: Number(data.averageOrderAmount) || 0,
      paidBookingCount: Number(data.paidBookingCount) || 0,
      refundedBookingCount: Number(data.refundedBookingCount) || 0,
      totalBookingCount: Number(data.totalBookingCount) || 0,
      facilityBreakdown: Array.isArray(data.facilityBreakdown) ? data.facilityBreakdown : [],
      courtBreakdown: Array.isArray(data.courtBreakdown) ? data.courtBreakdown : [],
      transactions: Array.isArray(data.transactions)
        ? data.transactions.map((b) => ({
            ...b,
            id: b.id || b._id,
            _id: b._id || b.id
          }))
        : []
    };
  },

  /**
   * Lấy số liệu tổng quan cho Dashboard Chủ sân
   * GET /api/v1/owner/dashboard/summary
   */
  getDashboardSummary: async () => {
    const response = await apiRequest('/owner/dashboard/summary', {
      method: 'GET'
    });
    const data = response?.data || {};
    return {
      totalPaidRevenue: Number(data.totalPaidRevenue) || 0,
      currentMonthRevenue: Number(data.currentMonthRevenue) || 0,
      totalRemainingRevenue: Number(data.totalRemainingRevenue) || 0,
      totalBookings: Number(data.totalBookings) || 0,
      pendingPaymentBookings: Number(data.pendingPaymentBookings) || 0,
      confirmedBookings: Number(data.confirmedBookings) || 0,
      completedBookings: Number(data.completedBookings) || 0,
      todayBookingsCount: Number(data.todayBookingsCount) || 0,
      totalFacilities: Number(data.totalFacilities) || 0,
      approvedFacilities: Number(data.approvedFacilities) || 0,
      totalCourts: Number(data.totalCourts) || 0,
      availableCourts: Number(data.availableCourts) || 0,
      monthlyRevenue: Array.isArray(data.monthlyRevenue)
        ? data.monthlyRevenue.map((m) => ({
            ...m,
            amount: Number(m.amount) || 0
          }))
        : [],
      recentBookings: Array.isArray(data.recentBookings)
        ? data.recentBookings.map((b) => ({
            ...b,
            id: b.id || b._id,
            _id: b._id || b.id,
            timeSlotRanges: Array.isArray(b.timeSlotRanges) ? b.timeSlotRanges : []
          }))
        : []
    };
  }
};

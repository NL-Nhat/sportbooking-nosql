import { apiRequest } from './apiClient.js';

export const adminDashboardService = {
  getSummary: async () => {
    const response = await apiRequest('/admin/dashboard/summary', {
      method: 'GET'
    });
    return response?.data || null;
  }
};


import { apiRequest } from './apiClient.js';

// Chuyen du lieu Backend sang dang Frontend dang su dung
const normalizeFacility = (facility) => ({
  ...facility,
  _id: facility.id,
  rating: facility.avgRating ?? 0,
  reviewCount: facility.reviewCount ?? 0,
  courts: (facility.courts ?? []).map((court) => ({
    ...court,
    _id: court.id
  }))
});

export const publicFacilityService = {

  // Lay danh sach co so the thao
  getAll: async (filters = {}) => {
    const params = new URLSearchParams();

    Object.entries(filters).forEach(([key, value]) => {
      if (value !== undefined && value !== null && value !== '') {
        params.set(key, value);
      }
    });

    const query = params.toString();

    const response = await apiRequest(
      `/facilities${query ? `?${query}` : ''}`
    );

    return {
      data: (response.data ?? []).map(normalizeFacility),
      meta: response.meta
    };
  },

  // Lay chi tiet co so the thao
  getById: async (id) => {
    const response = await apiRequest(`/facilities/${id}`);
    return normalizeFacility(response.data);
  },

  // Lay danh muc mon the thao
  getCategories: async () => {
    const response = await apiRequest('/categories');

    return (response.data ?? []).map((category) => ({
      ...category,
      _id: category.id
    }));
  }
};

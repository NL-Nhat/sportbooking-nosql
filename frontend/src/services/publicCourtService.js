
import { apiRequest } from './apiClient.js';

// Chuẩn hóa dữ liệu sân từ Backend
const normalizeCourt = (court) => ({
  ...court,

  _id: court.id,

  attributes: court.attributes ?? {},
  images: court.images ?? [],

  category: court.category
    ? {
        ...court.category,
        _id: court.category.id
      }
    : null,

  facility: court.facility
    ? {
        ...court.facility,
        _id: court.facility.id
      }
    : null
});

export const publicCourtService = {

  // Tìm kiếm và lọc sân thể thao
  getAll: async (filters = {}) => {

    const params = new URLSearchParams();

    Object.entries(filters).forEach(([key, value]) => {

      if (
        value !== undefined &&
        value !== null &&
        value !== ''
      ) {
        params.set(key, value);
      }
    });

    const query = params.toString();

    const response = await apiRequest(
      `/courts${query ? `?${query}` : ''}`
    );

    return {
      data: (response.data ?? []).map(normalizeCourt),
      meta: response.meta
    };
  },

  // Lấy thông tin chi tiết sân
  getById: async (id) => {

    const response = await apiRequest(
      `/courts/${encodeURIComponent(id)}`
    );

    return normalizeCourt(response.data);
  },

  // Lấy danh mục môn thể thao
  getCategories: async () => {

    const response = await apiRequest('/categories');

    return (response.data ?? []).map((category) => ({
      ...category,
      _id: category.id
    }));
  }
};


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

// Chuẩn hóa dữ liệu khung giờ
const normalizeSlot = (slot) => ({
  ...slot,

  id: slot.id,

  start: slot.startTime,

  end: slot.endTime,

  startIso: slot.startAt,

  endIso: slot.endAt,

  price: slot.price ?? null,

  currency: slot.currency ?? 'VND',

  status: slot.availabilityStatus ?? slot.status,

  reason: slot.reason ?? ''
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
  },

  // Lấy danh sách khung giờ của sân theo ngày
  getAvailability: async (courtId, date) => {

    const params = new URLSearchParams({
      date: date
    });

    const response = await apiRequest(
      `/courts/${encodeURIComponent(courtId)}/availability?${params.toString()}`
    );

    const data = response?.data;

    // Kiểm tra cấu trúc dữ liệu trả về
    if (
      !data ||
      !Array.isArray(data.slots) ||
      data.courtId !== courtId ||
      data.date !== date
    ) {

      throw new Error(
        'Dữ liệu lịch sân trả về không hợp lệ.'
      );
    }

    return {
      courtId: data.courtId,

      date: data.date,

      timezone: data.timezone,

      slots: data.slots.map(normalizeSlot)
    };
  }
};

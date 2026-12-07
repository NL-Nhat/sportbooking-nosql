import { apiRequest } from './apiClient.js';

function normalizeNotification(n) {
  if (!n) return null;
  const resolvedId = n.id || n._id;
  return {
    ...n,
    id: resolvedId,
    _id: resolvedId,
    isRead: Boolean(n.isRead)
  };
}

export function emitNotificationsUpdated() {
  window.dispatchEvent(new CustomEvent('sb:notifications-updated'));
}

export const notificationService = {
  getMyNotifications: async ({ isRead, page = 0, size = 30 } = {}) => {
    const params = new URLSearchParams();
    if (typeof isRead === 'boolean') params.set('isRead', String(isRead));
    params.set('page', String(page));
    params.set('size', String(size));

    const response = await apiRequest(`/notifications?${params.toString()}`, {
      method: 'GET'
    });
    const list = Array.isArray(response?.data) ? response.data : [];
    return {
      items: list.map(normalizeNotification),
      meta: response?.meta || null
    };
  },

  getUnreadCount: async () => {
    const response = await apiRequest('/notifications/unread-count', {
      method: 'GET'
    });
    return Number(response?.data?.unreadCount || 0);
  },

  markAsRead: async (id) => {
    const response = await apiRequest(`/notifications/${encodeURIComponent(id)}/read`, {
      method: 'PATCH'
    });
    emitNotificationsUpdated();
    return normalizeNotification(response?.data);
  },

  markAllAsRead: async () => {
    const response = await apiRequest('/notifications/read-all', {
      method: 'POST'
    });
    emitNotificationsUpdated();
    return response?.data;
  },

  deleteNotification: async (id) => {
    const response = await apiRequest(`/notifications/${encodeURIComponent(id)}`, {
      method: 'DELETE'
    });
    emitNotificationsUpdated();
    return response;
  }
};

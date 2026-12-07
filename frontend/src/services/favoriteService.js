import { apiRequest } from './apiClient.js';

function normalizeFavorite(fav) {
  if (!fav) return null;
  const resolvedId = fav.id || fav._id;
  const target = fav.target
    ? {
        ...fav.target,
        id: fav.target.id || fav.target._id,
        _id: fav.target.id || fav.target._id,
        images: Array.isArray(fav.target.images) ? fav.target.images : []
      }
    : null;
  return {
    ...fav,
    id: resolvedId,
    _id: resolvedId,
    target
  };
}

export const favoriteService = {
  getMyFavorites: async (targetType = '') => {
    const params = new URLSearchParams();
    if (targetType && targetType !== 'ALL') params.set('targetType', targetType);
    const qs = params.toString();
    const response = await apiRequest(qs ? `/favorites?${qs}` : '/favorites', {
      method: 'GET'
    });
    const list = Array.isArray(response?.data) ? response.data : [];
    return list.map(normalizeFavorite);
  },

  checkFavorite: async (targetType, targetId) => {
    const params = new URLSearchParams({ targetType, targetId });
    const response = await apiRequest(`/favorites/check?${params.toString()}`, {
      method: 'GET'
    });
    return {
      favorited: Boolean(response?.data?.favorited),
      favoriteId: response?.data?.favoriteId || null
    };
  },

  addFavorite: async (targetType, targetId) => {
    const response = await apiRequest('/favorites', {
      method: 'POST',
      body: JSON.stringify({ targetType, targetId })
    });
    return normalizeFavorite(response?.data);
  },

  deleteFavorite: async (favoriteId) => {
    return apiRequest(`/favorites/${encodeURIComponent(favoriteId)}`, {
      method: 'DELETE'
    });
  },

  deleteFavoriteByTarget: async (targetType, targetId) => {
    const params = new URLSearchParams({ targetType, targetId });
    return apiRequest(`/favorites/target?${params.toString()}`, {
      method: 'DELETE'
    });
  }
};

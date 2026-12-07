import React, { createContext, useContext, useState, useEffect, useCallback } from 'react';
import { authService } from '../services/authService.js';
import { userService } from '../services/userService.js';
import { isAccessTokenExpired, refreshAccessToken } from '../services/apiClient.js';

const AuthContext = createContext(null);

function normalizeUser(user) {
  if (!user) return null;
  const resolvedId = user.id || user._id;
  return {
    ...user,
    id: resolvedId,
    _id: resolvedId,
    roles: Array.isArray(user.roles) ? user.roles : ['CUSTOMER'],
    ownerStatus: user.ownerStatus || 'NOT_REGISTERED',
    status: user.status || 'ACTIVE'
  };
}

export function AuthProvider({ children }) {
  const [currentUser, setCurrentUser] = useState(null);
  const [loading, setLoading] = useState(true);

  const persistUser = useCallback((userData) => {
    const normalized = normalizeUser(userData);
    if (normalized) {
      const serialized = JSON.stringify(normalized);
      const prevRaw = localStorage.getItem('sb_user');
      if (prevRaw !== serialized) {
        localStorage.setItem('sb_user', serialized);
        localStorage.setItem('sb_active_user_id', normalized.id);
      }
      setCurrentUser((prev) => {
        if (prev && JSON.stringify(prev) === serialized) {
          return prev;
        }
        return normalized;
      });
    } else {
      setCurrentUser(null);
    }
    return normalized;
  }, []);

  const initUser = useCallback(async () => {
    try {
      const token = localStorage.getItem('sb_access_token');
      const savedUserRaw = localStorage.getItem('sb_user');

      if (!savedUserRaw && !token) {
        setCurrentUser(null);
        return;
      }

      // Nếu accessToken đã hết hạn, tự động dùng refreshToken trong HttpOnly Cookie để cấp lại
      if (!token || isAccessTokenExpired(token)) {
        await refreshAccessToken();
      }

      if (savedUserRaw) {
        setCurrentUser(normalizeUser(JSON.parse(savedUserRaw)));
      }

      // Đồng bộ hồ sơ mới nhất từ GET /api/v1/users/me (avatar, roles, ownerStatus, phone, address)
      try {
        const freshUser = await userService.getMe();
        if (freshUser) {
          persistUser(freshUser);
        }
      } catch {
        // Giữ thông tin cached nếu tạm thời không gọi được /users/me
      }
    } catch {
      localStorage.removeItem('sb_access_token');
      localStorage.removeItem('sb_user');
      localStorage.removeItem('sb_active_user_id');
      setCurrentUser(null);
    } finally {
      setLoading(false);
    }
  }, [persistUser]);

  useEffect(() => {
    initUser();

    const handleSessionExpired = () => {
      setCurrentUser(null);
    };
    window.addEventListener('sb:session-expired', handleSessionExpired);
    return () => window.removeEventListener('sb:session-expired', handleSessionExpired);
  }, [initUser]);

  const register = async ({ fullName, email, password, phone }) => {
    return authService.register({ fullName, email, password, phone });
  };

  const login = async (email, password) => {
    const response = await authService.login({ email, password });
    const data = response?.data;
    if (!data?.accessToken || !data?.user) {
      throw new Error('Phản hồi đăng nhập từ máy chủ không hợp lệ.');
    }

    localStorage.setItem('sb_access_token', data.accessToken);
    return persistUser(data.user);
  };

  const logout = async () => {
    try {
      await authService.logout();
    } catch {
      // Vẫn xóa phiên ở client nếu kết nối mạng gián đoạn
    } finally {
      setCurrentUser(null);
      localStorage.removeItem('sb_access_token');
      localStorage.removeItem('sb_user');
      localStorage.removeItem('sb_active_user_id');
    }
  };

  const refreshUser = useCallback(async () => {
    const token = localStorage.getItem('sb_access_token');
    if (!token) {
      return currentUser;
    }
    try {
      const freshUser = await userService.getMe();
      if (freshUser) {
        return persistUser(freshUser);
      }
    } catch {
      // Bỏ qua nếu gọi thất bại
    }
    return currentUser;
  }, [currentUser, persistUser]);

  const value = {
    user: currentUser,
    currentUser,
    loading,
    register,
    login,
    logout,
    refreshUser,
    isAuthenticated: Boolean(currentUser),
    isAdmin: currentUser?.roles?.includes('ADMIN') || false,
    isOwner: currentUser?.roles?.includes('OWNER') || false,
    isOwnerPending: currentUser?.ownerStatus === 'PENDING',
    isCustomer: currentUser?.roles?.includes('CUSTOMER') || false
  };

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within an AuthProvider');
  return ctx;
}

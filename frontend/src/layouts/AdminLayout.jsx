import React, { useState, useMemo, useCallback } from 'react';
import { Outlet, Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../contexts/AuthContext.jsx';
import { DashboardSidebar } from '../components/common/DashboardSidebar.jsx';
import { DashboardHeader } from '../components/common/DashboardHeader.jsx';
import { ROUTES } from '../constants/routes.js';

const ADMIN_ROUTE_META = [
  { prefix: '/admin/owner-applications/', title: 'Thẩm định hồ sơ Chủ sân', parent: { label: 'Hồ sơ Chủ sân', path: ROUTES.ADMIN_OWNER_APPLICATIONS } },
  { prefix: '/admin/owner-applications', title: 'Hồ sơ đăng ký Chủ sân' },
  { prefix: '/admin/facilities', title: 'Xét duyệt cơ sở thể thao' },
  { prefix: '/admin/users', title: 'Quản lý người dùng' },
  { prefix: '/admin/categories', title: 'Danh mục môn thể thao' },
  { prefix: '/admin/reviews', title: 'Kiểm duyệt đánh giá' },
  { prefix: '/admin/complaints/', title: 'Chi tiết khiếu nại', parent: { label: 'Khiếu nại', path: ROUTES.ADMIN_COMPLAINTS } },
  { prefix: '/admin/complaints', title: 'Quản lý khiếu nại' },
  { prefix: '/admin/settings', title: 'Cài đặt hệ thống' }
];

export function AdminLayout() {
  const { isAuthenticated, isAdmin, loading } = useAuth();
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const { pathname } = useLocation();

  const handleCloseSidebar = useCallback(() => setSidebarOpen(false), []);
  const handleToggleSidebar = useCallback(() => setSidebarOpen((prev) => !prev), []);

  const headerMeta = useMemo(() => {
    const match = ADMIN_ROUTE_META.find((item) => pathname.startsWith(item.prefix));
    if (!match) {
      return {
        title: 'Tổng quan Quản trị',
        breadcrumbs: [{ label: 'Admin' }, { label: 'Tổng quan' }]
      };
    }
    const crumbs = [{ label: 'Admin', path: ROUTES.ADMIN_DASHBOARD }];
    if (match.parent) {
      crumbs.push(match.parent);
    }
    crumbs.push({ label: match.title });
    return { title: match.title, breadcrumbs: crumbs };
  }, [pathname]);

  if (loading) {
    return (
      <div className="sb-dashboard-shell" style={{ alignItems: 'center', justifyContent: 'center' }}>
        <div style={{ color: 'var(--sb-text-secondary)', fontSize: '0.9rem' }}>
          Đang xác thực quyền Quản trị viên…
        </div>
      </div>
    );
  }

  if (!isAuthenticated) {
    return <Navigate to={ROUTES.LOGIN} replace />;
  }

  if (!isAdmin) {
    return <Navigate to={ROUTES.HOME} replace />;
  }

  return (
    <div className="sb-dashboard-shell">
      <DashboardSidebar
        role="ADMIN"
        isOpen={sidebarOpen}
        onClose={handleCloseSidebar}
      />

      <div className="sb-dashboard-main-wrap">
        <DashboardHeader
          onToggleSidebar={handleToggleSidebar}
          title={headerMeta.title}
          breadcrumbs={headerMeta.breadcrumbs}
        />

        <main className="sb-dashboard-main">
          <div className="sb-dashboard-inner">
            <Outlet />
          </div>
        </main>
      </div>
    </div>
  );
}

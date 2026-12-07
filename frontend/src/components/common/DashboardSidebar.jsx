import React, { memo } from 'react';
import { NavLink, Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { useToast } from '../../contexts/ToastContext.jsx';
import { Logo } from './Logo.jsx';
import { ROUTES } from '../../constants/routes.js';
import {
  LayoutDashboard,
  Building2,
  Trophy,
  DollarSign,
  CalendarDays,
  CalendarCheck2,
  Star,
  MessageSquareWarning,
  TrendingUp,
  User,
  Users,
  ShieldCheck,
  Shield,
  Layers,
  ArrowLeft,
  LogOut,
  Settings,
  X
} from 'lucide-react';

const OWNER_MENU_ITEMS = [
  { label: 'Tổng quan', path: ROUTES.OWNER_DASHBOARD, icon: LayoutDashboard },
  { label: 'Cơ sở của tôi', path: ROUTES.OWNER_FACILITIES, icon: Building2 },
  { label: 'Quản lý sân', path: ROUTES.OWNER_COURTS, icon: Trophy },
  { label: 'Quy tắc giá', path: ROUTES.OWNER_PRICING, icon: DollarSign },
  { label: 'Lịch chặn sân', path: ROUTES.OWNER_BLOCKED_SLOTS, icon: CalendarDays },
  { label: 'Đơn đặt sân', path: ROUTES.OWNER_BOOKINGS, icon: CalendarCheck2 },
  { label: 'Lịch biểu trực quan', path: ROUTES.OWNER_CALENDAR, icon: CalendarDays },
  { label: 'Đánh giá từ khách', path: ROUTES.OWNER_REVIEWS, icon: Star },
  { label: 'Khiếu nại cơ sở', path: ROUTES.OWNER_COMPLAINTS, icon: MessageSquareWarning },
  { label: 'Doanh thu & Báo cáo', path: ROUTES.OWNER_REVENUE, icon: TrendingUp },
  { label: 'Hồ sơ chủ sân', path: ROUTES.OWNER_PROFILE, icon: User }
];

const ADMIN_MENU_ITEMS = [
  { label: 'Tổng quan hệ thống', path: ROUTES.ADMIN_DASHBOARD, icon: LayoutDashboard },
  { label: 'Quản lý người dùng', path: ROUTES.ADMIN_USERS, icon: Users },
  { label: 'Duyệt hồ sơ Chủ sân', path: ROUTES.ADMIN_OWNER_APPLICATIONS, icon: ShieldCheck },
  { label: 'Duyệt cơ sở thể thao', path: ROUTES.ADMIN_FACILITIES, icon: Building2 },
  { label: 'Danh mục thể thao', path: ROUTES.ADMIN_CATEGORIES, icon: Layers },
  { label: 'Kiểm duyệt đánh giá', path: ROUTES.ADMIN_REVIEWS, icon: Star },
  { label: 'Xử lý khiếu nại', path: ROUTES.ADMIN_COMPLAINTS, icon: MessageSquareWarning },
  { label: 'Cài đặt hệ thống', path: ROUTES.ADMIN_SETTINGS, icon: Settings }
];

export const DashboardSidebar = memo(function DashboardSidebar({ role = 'OWNER', isOpen, onClose }) {
  const { logout } = useAuth();
  const { showToast } = useToast();
  const navigate = useNavigate();

  const handleLogout = async () => {
    if (onClose) onClose();
    await logout();
    showToast('Đăng xuất thành công', 'success');
    navigate(ROUTES.LOGIN);
  };

  const items = role === 'ADMIN' ? ADMIN_MENU_ITEMS : OWNER_MENU_ITEMS;

  return (
    <>
      {isOpen && (
        <div
          onClick={onClose}
          className="sb-sidebar-backdrop"
          aria-hidden="true"
        />
      )}

      <aside className={`dashboard-sidebar ${isOpen ? 'open' : ''}`}>
        <div className="sb-sidebar-header">
          <Logo to={role === 'ADMIN' ? ROUTES.ADMIN_DASHBOARD : ROUTES.OWNER_DASHBOARD} />
          <button
            type="button"
            onClick={onClose}
            className="sb-mobile-close-btn"
            aria-label="Đóng menu điều hướng"
          >
            <X size={20} aria-hidden="true" />
          </button>
        </div>

        <div
          className="sb-sidebar-role"
          style={{ color: role === 'ADMIN' ? 'var(--sb-danger)' : 'var(--sb-primary-700)' }}
        >
          {role === 'ADMIN' ? (
            <>
              <Shield size={15} aria-hidden="true" />
              <span>Quản trị viên (Admin)</span>
            </>
          ) : (
            <>
              <Building2 size={15} aria-hidden="true" />
              <span>Kênh Đối tác (Owner)</span>
            </>
          )}
        </div>

        <nav className="sb-sidebar-nav" aria-label="Menu quản trị">
          {items.map((item) => {
            const Icon = item.icon;
            return (
              <NavLink
                key={item.path}
                to={item.path}
                end={item.path === ROUTES.OWNER_DASHBOARD || item.path === ROUTES.ADMIN_DASHBOARD}
                onClick={onClose}
                className={({ isActive }) => `sb-sidebar-link${isActive ? ' active' : ''}`}
              >
                <Icon size={18} aria-hidden="true" />
                <span>{item.label}</span>
              </NavLink>
            );
          })}
        </nav>

        <div className="sb-sidebar-footer">
          <Link to={ROUTES.HOME} className="sb-sidebar-footer-btn" style={{ color: 'var(--sb-text-secondary)' }}>
            <ArrowLeft size={16} aria-hidden="true" />
            <span>Về trang chủ</span>
          </Link>
          <button type="button" onClick={handleLogout} className="sb-sidebar-footer-btn danger">
            <LogOut size={16} aria-hidden="true" />
            <span>Đăng xuất</span>
          </button>
        </div>
      </aside>
    </>
  );
});

export default DashboardSidebar;

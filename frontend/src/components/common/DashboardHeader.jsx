import React, { useState, useEffect, memo } from 'react';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { notificationService } from '../../services/notificationService.js';
import { resolveAssetUrl } from '../../utils/fileUploadHelper.js';
import { Menu, Bell } from 'lucide-react';
import { Link } from 'react-router-dom';
import { ROUTES } from '../../constants/routes.js';

export const DashboardHeader = memo(function DashboardHeader({ onToggleSidebar, title, breadcrumbs = [] }) {
  const { user } = useAuth();
  const userId = user?.id;
  const [unreadCount, setUnreadCount] = useState(0);

  useEffect(() => {
    if (!userId) return;
    let active = true;

    const fetchUnread = () => {
      notificationService
        .getUnreadCount()
        .then((count) => {
          if (active) setUnreadCount(count);
        })
        .catch(() => {
          if (active) setUnreadCount(0);
        });
    };

    fetchUnread();
    window.addEventListener('sb:notifications-updated', fetchUnread);
    return () => {
      active = false;
      window.removeEventListener('sb:notifications-updated', fetchUnread);
    };
  }, [userId]);

  const badgeCount = userId ? unreadCount : 0;

  return (
    <header className="sb-dashboard-header">
      <div style={{ display: 'flex', alignItems: 'center', gap: '14px', minWidth: 0 }}>
        <button
          type="button"
          onClick={onToggleSidebar}
          className="dashboard-menu-btn"
          aria-label="Mở menu điều hướng"
        >
          <Menu size={22} aria-hidden="true" />
        </button>

        <div style={{ minWidth: 0 }}>
          <h2 style={{ fontSize: '1.1rem', fontWeight: 700, margin: 0, color: 'var(--sb-text-primary)', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
            {title}
          </h2>
          {breadcrumbs.length > 0 && (
            <nav aria-label="Breadcrumb" style={{ fontSize: '0.75rem', color: 'var(--sb-text-muted)', display: 'flex', gap: '4px', alignItems: 'center' }}>
              {breadcrumbs.map((b, idx) => (
                <span key={idx}>
                  {idx > 0 && ' / '}
                  {b.path ? <Link to={b.path} style={{ color: 'var(--sb-text-secondary)' }}>{b.label}</Link> : b.label}
                </span>
              ))}
            </nav>
          )}
        </div>
      </div>

      <div style={{ display: 'flex', alignItems: 'center', gap: '14px', flexShrink: 0 }}>
        <Link
          to={ROUTES.NOTIFICATIONS}
          style={{
            width: '38px',
            height: '38px',
            borderRadius: '50%',
            backgroundColor: 'var(--sb-background)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            color: 'var(--sb-text-secondary)',
            position: 'relative'
          }}
          aria-label="Thông báo"
        >
          <Bell size={18} aria-hidden="true" />
          {badgeCount > 0 && (
            <span
              className="sb-tabular"
              style={{
                position: 'absolute',
                top: '-2px',
                right: '-2px',
                backgroundColor: 'var(--sb-danger)',
                color: '#FFF',
                fontSize: '0.62rem',
                fontWeight: 700,
                minWidth: '17px',
                height: '17px',
                borderRadius: '50%',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                padding: '0 4px'
              }}
            >
              {badgeCount > 9 ? '9+' : badgeCount}
            </span>
          )}
        </Link>

        <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
          <img
            src={resolveAssetUrl(user?.avatar, 'https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&w=100&q=80')}
            alt={user?.fullName || 'Tài khoản'}
            width={36}
            height={36}
            style={{ width: '36px', height: '36px', borderRadius: '50%', objectFit: 'cover', flexShrink: 0 }}
          />
          <div style={{ display: 'flex', flexDirection: 'column' }} className="dashboard-user-name">
            <span style={{ fontSize: '0.85rem', fontWeight: 600, color: 'var(--sb-text-primary)', lineHeight: 1.25 }}>
              {user?.fullName}
            </span>
            <span style={{ fontSize: '0.7rem', color: 'var(--sb-text-muted)', lineHeight: 1.25 }}>
              {user?.roles?.join(', ')}
            </span>
          </div>
        </div>
      </div>
    </header>
  );
});

export default DashboardHeader;

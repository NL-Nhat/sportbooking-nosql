import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { customerBookingService } from '../../services/customerBookingService.js';
import { publicCourtService } from '../../services/publicCourtService.js';
import { notificationService } from '../../services/notificationService.js';
import { favoriteService } from '../../services/favoriteService.js';
import { formatCurrency, formatDate } from '../../utils/formatters.js';
import { StatusBadge } from '../../components/ui/StatusBadge.jsx';
import { ROUTES } from '../../constants/routes.js';
import {
  Calendar,
  Clock,
  Bell,
  ChevronRight
} from 'lucide-react';

function formatOverviewTimeSlots(booking) {
  const formatTime = (value) => {
    const date = new Date(value);
    if (!value || Number.isNaN(date.getTime())) {
      return '--:--';
    }
    return new Intl.DateTimeFormat('vi-VN', {
      timeZone: 'Asia/Ho_Chi_Minh',
      hour: '2-digit',
      minute: '2-digit',
      hourCycle: 'h23'
    }).format(date);
  };

  if (!Array.isArray(booking.items) || booking.items.length === 0) {
    return 'Chưa xác định';
  }

  return booking.items
    .map((item) => `${formatTime(item.startAt)} - ${formatTime(item.endAt)}`)
    .join(', ');
}

export function AccountOverviewPage() {
  const { user, isCustomer, refreshUser } = useAuth();
  const [recentBookings, setRecentBookings] = useState([]);
  const [totalBookings, setTotalBookings] = useState(0);
  const [bookingsLoading, setBookingsLoading] = useState(false);
  const [recentNotifs, setRecentNotifs] = useState([]);
  const [favoriteCount, setFavoriteCount] = useState(0);

  useEffect(() => {
    if (!user?.id) return;
    let active = true;

    refreshUser();

    if (isCustomer) {
      setBookingsLoading(true);
      customerBookingService
        .getMyBookings({ page: 0, size: 3 })
        .then(async (res) => {
          const items = res.data || [];
          const courtIds = [...new Set(items.map((b) => b.courtId).filter(Boolean))];
          const courtEntries = await Promise.all(
            courtIds.map(async (cid) => [
              cid,
              await publicCourtService.getById(cid).catch(() => null)
            ])
          );
          const courtMap = Object.fromEntries(courtEntries);
          const enriched = items.map((b) => ({
            ...b,
            court: courtMap[b.courtId] || null,
            facility: courtMap[b.courtId]?.facility || null
          }));
          if (active) {
            setRecentBookings(enriched);
            setTotalBookings(res.meta?.totalElements ?? enriched.length);
          }
        })
        .catch(() => {
          if (active) {
            setRecentBookings([]);
            setTotalBookings(0);
          }
        })
        .finally(() => {
          if (active) setBookingsLoading(false);
        });
    } else {
      setRecentBookings([]);
      setTotalBookings(0);
    }

    notificationService
      .getMyNotifications({ page: 0, size: 4 })
      .then((res) => {
        if (active) setRecentNotifs(res.items || []);
      })
      .catch(() => {
        if (active) setRecentNotifs([]);
      });

    favoriteService
      .getMyFavorites()
      .then((list) => {
        if (active) setFavoriteCount(list.length);
      })
      .catch(() => {
        if (active) setFavoriteCount(0);
      });

    return () => {
      active = false;
    };
  }, [user?.id, isCustomer]);

  return (
    <div>
      <div style={{ marginBottom: '24px' }}>
        <h1 style={{ fontSize: '1.65rem', marginBottom: '6px' }}>Xin chào, {user?.fullName}!</h1>
        <p>Quản lý hoạt động thể thao và đơn đặt sân của bạn</p>
      </div>

      {/* Quick stats grid */}
      <div style={{
        display: 'grid',
        gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))',
        gap: '16px',
        marginBottom: '28px'
      }}>
        <div className="card" style={{ padding: '20px' }}>
          <div style={{ color: 'var(--sb-text-muted)', fontSize: '0.8rem', marginBottom: '4px' }}>Tổng đơn đặt sân</div>
          <div style={{ fontSize: '1.8rem', fontWeight: 800, color: 'var(--sb-primary-700)' }}>
            <Link to={ROUTES.BOOKINGS} style={{ color: 'inherit' }}>{totalBookings}</Link>
          </div>
        </div>

        <div className="card" style={{ padding: '20px' }}>
          <div style={{ color: 'var(--sb-text-muted)', fontSize: '0.8rem', marginBottom: '4px' }}>Mục yêu thích</div>
          <div style={{ fontSize: '1.8rem', fontWeight: 800, color: 'var(--sb-primary-700)' }}>
            <Link to={ROUTES.FAVORITES} style={{ color: 'inherit' }}>{favoriteCount}</Link>
          </div>
        </div>

        <div className="card" style={{ padding: '20px' }}>
          <div style={{ color: 'var(--sb-text-muted)', fontSize: '0.8rem', marginBottom: '4px' }}>Trạng thái tài khoản</div>
          <div style={{ marginTop: '4px' }}>
            <StatusBadge status={user?.status} />
          </div>
        </div>

        <div className="card" style={{ padding: '20px' }}>
          <div style={{ color: 'var(--sb-text-muted)', fontSize: '0.8rem', marginBottom: '4px' }}>Vai trò Chủ sân (Owner)</div>
          <div style={{ marginTop: '4px' }}>
            <StatusBadge status={user?.ownerStatus} />
          </div>
        </div>
      </div>

      {/* Recent bookings section */}
      <div className="card" style={{ padding: '24px', marginBottom: '28px' }}>
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '20px' }}>
          <h3 style={{ margin: 0, fontSize: '1.15rem', display: 'flex', alignItems: 'center', gap: '8px' }}>
            <Calendar size={20} color="var(--sb-primary-600)" /> Lịch đặt sân gần đây
          </h3>
          <Link to={ROUTES.BOOKINGS} style={{ fontSize: '0.85rem', color: 'var(--sb-primary-700)', fontWeight: 600, display: 'flex', alignItems: 'center', gap: '4px' }}>
            Xem tất cả ({totalBookings}) <ChevronRight size={16} />
          </Link>
        </div>

        {bookingsLoading ? (
          <div style={{ textAlign: 'center', padding: '30px', color: 'var(--sb-text-muted)' }}>
            Đang tải lịch đặt sân gần đây...
          </div>
        ) : recentBookings.length === 0 ? (
          <div style={{ textAlign: 'center', padding: '30px', color: 'var(--sb-text-muted)' }}>
            Bạn chưa có đơn đặt sân nào. Hãy tìm sân và lên lịch thi đấu cùng bạn bè ngay hôm nay!
          </div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
            {recentBookings.map((b) => {
              const bookingId = b.bookingId || b._id;
              return (
                <div key={bookingId} style={{
                  padding: '16px',
                  borderRadius: 'var(--sb-radius-md)',
                  backgroundColor: 'var(--sb-background)',
                  display: 'flex',
                  flexWrap: 'wrap',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  gap: '16px'
                }}>
                  <div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '4px' }}>
                      <span style={{ fontWeight: 700, fontSize: '0.85rem', fontFamily: 'monospace' }}>{b.bookingCode}</span>
                      <StatusBadge status={b.status} />
                      <StatusBadge status={b.paymentStatus} />
                    </div>
                    <div style={{ fontWeight: 600, fontSize: '0.95rem', color: 'var(--sb-text-primary)' }}>
                      {b.court?.name || b.courtId} {b.facility?.name ? `• ${b.facility.name}` : ''}
                    </div>
                    <div style={{ fontSize: '0.8rem', color: 'var(--sb-text-muted)', display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: '10px', marginTop: '4px' }}>
                      <span><Calendar size={13} style={{ display: 'inline', verticalAlign: 'text-top' }} /> {formatDate(b.items?.[0]?.bookingDate || b.bookingDate)}</span>
                      <span><Clock size={13} style={{ display: 'inline', verticalAlign: 'text-top' }} /> {formatOverviewTimeSlots(b)} ({b.totalDurationMinutes ?? 0} phút)</span>
                    </div>
                  </div>

                  <div style={{ textAlign: 'right' }}>
                    <div style={{ fontWeight: 700, color: 'var(--sb-primary-700)', fontSize: '1rem', marginBottom: '6px' }}>
                      {formatCurrency(b.priceDetails?.totalAmount ?? b.priceDetails?.originalAmount ?? 0)}
                    </div>
                    <Link to={`/account/bookings/${bookingId}`} className="btn btn-secondary btn-sm">
                      Xem chi tiết
                    </Link>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* Thông báo gần đây */}
      <div className="card" style={{ padding: '24px' }}>
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '16px' }}>
          <h3 style={{ margin: 0, fontSize: '1.15rem', display: 'flex', alignItems: 'center', gap: '8px' }}>
            <Bell size={20} color="var(--sb-primary-600)" /> Thông báo mới nhất
          </h3>
          <Link to={ROUTES.NOTIFICATIONS} style={{ fontSize: '0.85rem', color: 'var(--sb-primary-700)', fontWeight: 600 }}>
            Xem tất cả
          </Link>
        </div>

        {recentNotifs.length === 0 ? (
          <div style={{ textAlign: 'center', padding: '24px', color: 'var(--sb-text-muted)', fontSize: '0.875rem' }}>
            Hiện chưa có thông báo mới nào.
          </div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
            {recentNotifs.map((n) => (
              <div key={n._id} style={{
                padding: '12px',
                borderBottom: '1px solid var(--sb-border-subtle)',
                display: 'flex',
                alignItems: 'start',
                gap: '12px'
              }}>
                <div style={{
                  width: '8px',
                  height: '8px',
                  borderRadius: '50%',
                  backgroundColor: n.isRead ? 'transparent' : 'var(--sb-primary-600)',
                  marginTop: '6px'
                }} />
                <div style={{ flex: 1 }}>
                  <div style={{ fontWeight: 600, fontSize: '0.875rem', color: 'var(--sb-text-primary)' }}>{n.title}</div>
                  <div style={{ fontSize: '0.8rem', color: 'var(--sb-text-secondary)', marginTop: '2px' }}>{n.message}</div>
                </div>
                <div style={{ fontSize: '0.725rem', color: 'var(--sb-text-muted)' }}>
                  {formatDate(n.createdAt)}
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}

export default AccountOverviewPage;

import React, { useState, useEffect, useCallback } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { ownerDashboardService } from '../../services/ownerDashboardService.js';
import { formatCurrency, formatDate } from '../../utils/formatters.js';
import { StatusBadge } from '../../components/ui/StatusBadge.jsx';
import { EmptyState } from '../../components/ui/EmptyState.jsx';
import { ROUTES } from '../../constants/routes.js';
import {
  DollarSign,
  CalendarCheck2,
  Building2,
  Trophy,
  TrendingUp,
  Plus,
  ArrowRight,
  Clock,
  AlertCircle,
  RefreshCw
} from 'lucide-react';

export function OwnerDashboardPage() {
  const { user } = useAuth();
  const [summary, setSummary] = useState(null);
  const [loading, setLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState('');

  const fetchSummary = useCallback(async () => {
    if (!user) return;
    setLoading(true);
    setErrorMessage('');
    try {
      const data = await ownerDashboardService.getDashboardSummary();
      setSummary(data);
    } catch (err) {
      setErrorMessage(err?.message || 'Không thể tải số liệu tổng quan từ máy chủ.');
    } finally {
      setLoading(false);
    }
  }, [user]);

  useEffect(() => {
    fetchSummary();
  }, [fetchSummary]);

  const totalRevenue = summary?.totalPaidRevenue || 0;
  const totalBookings = summary?.totalBookings || 0;
  const pendingBookings = summary?.pendingPaymentBookings || 0;
  const todayBookingsCount = summary?.todayBookingsCount || 0;
  const totalFacilities = summary?.totalFacilities || 0;
  const approvedFacilities = summary?.approvedFacilities || 0;
  const totalCourts = summary?.totalCourts || 0;
  const availableCourts = summary?.availableCourts || 0;
  const monthlyRevenue = summary?.monthlyRevenue || [];
  const recentBookings = summary?.recentBookings || [];

  const maxAmount = Math.max(...monthlyRevenue.map((m) => m.amount), 1000000);

  return (
    <div>
      {/* Top Header */}
      <div
        style={{
          display: 'flex',
          flexWrap: 'wrap',
          alignItems: 'center',
          justifyContent: 'space-between',
          marginBottom: '28px',
          gap: '16px'
        }}
      >
        <div>
          <h1 style={{ fontSize: '1.75rem', marginBottom: '6px' }}>Tổng quan cơ sở của bạn</h1>
          <p style={{ color: 'var(--sb-text-secondary)' }}>
            Theo dõi doanh thu, tiếp nhận đơn đặt sân mới và quản lý hoạt động thời gian thực
          </p>
        </div>

        <div style={{ display: 'flex', gap: '10px' }}>
          <Link to={ROUTES.OWNER_COURT_NEW} className="btn btn-primary btn-sm">
            <Plus size={16} /> Thêm sân mới
          </Link>
          <Link to={ROUTES.OWNER_FACILITY_NEW} className="btn btn-secondary btn-sm">
            <Plus size={16} /> Tạo cơ sở mới
          </Link>
        </div>
      </div>

      {loading ? (
        <div style={{ textAlign: 'center', padding: '60px' }}>
          Đang tải số liệu tổng quan Dashboard từ máy chủ...
        </div>
      ) : errorMessage ? (
        <div className="card" style={{ padding: '32px', textAlign: 'center' }}>
          <div
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              justifyContent: 'center',
              width: '48px',
              height: '48px',
              borderRadius: '50%',
              backgroundColor: 'var(--sb-danger-bg)',
              color: 'var(--sb-danger)',
              marginBottom: '12px'
            }}
          >
            <AlertCircle size={24} />
          </div>
          <h3 style={{ fontSize: '1.1rem', marginBottom: '8px' }}>Không thể tải số liệu tổng quan</h3>
          <p style={{ color: 'var(--sb-text-secondary)', marginBottom: '16px' }}>{errorMessage}</p>
          <button type="button" onClick={fetchSummary} className="btn btn-primary btn-sm">
            <RefreshCw size={15} /> Thử lại
          </button>
        </div>
      ) : (
        <>
          {/* KPI Cards (4 cards) */}
          <div
            style={{
              display: 'grid',
              gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
              gap: '20px',
              marginBottom: '32px'
            }}
          >
            <div className="card" style={{ padding: '20px' }}>
              <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '12px' }}>
                <span style={{ fontSize: '0.825rem', color: 'var(--sb-text-muted)', fontWeight: 600 }}>
                  Tổng doanh thu thực nhận
                </span>
                <div
                  style={{
                    width: '36px',
                    height: '36px',
                    borderRadius: '8px',
                    backgroundColor: 'var(--sb-primary-50)',
                    color: 'var(--sb-primary-600)',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center'
                  }}
                >
                  <DollarSign size={20} />
                </div>
              </div>
              <div style={{ fontSize: '1.6rem', fontWeight: 800, color: 'var(--sb-primary-900)' }}>
                {formatCurrency(totalRevenue)}
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--sb-success)', marginTop: '4px', fontWeight: 600 }}>
                Còn phải thu tại sân: {formatCurrency(summary?.totalRemainingRevenue || 0)}
              </div>
            </div>

            <div className="card" style={{ padding: '20px' }}>
              <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '12px' }}>
                <span style={{ fontSize: '0.825rem', color: 'var(--sb-text-muted)', fontWeight: 600 }}>
                  Tổng đơn đặt sân
                </span>
                <div
                  style={{
                    width: '36px',
                    height: '36px',
                    borderRadius: '8px',
                    backgroundColor: 'var(--sb-info-bg)',
                    color: 'var(--sb-info)',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center'
                  }}
                >
                  <CalendarCheck2 size={20} />
                </div>
              </div>
              <div style={{ fontSize: '1.6rem', fontWeight: 800, color: 'var(--sb-primary-900)' }}>
                {totalBookings} đơn
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--sb-text-muted)', marginTop: '4px' }}>
                Hôm nay: <strong>{todayBookingsCount}</strong> đơn • Chờ thanh toán: <strong>{pendingBookings}</strong>
              </div>
            </div>

            <div className="card" style={{ padding: '20px' }}>
              <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '12px' }}>
                <span style={{ fontSize: '0.825rem', color: 'var(--sb-text-muted)', fontWeight: 600 }}>
                  Cơ sở thể thao
                </span>
                <div
                  style={{
                    width: '36px',
                    height: '36px',
                    borderRadius: '8px',
                    backgroundColor: 'var(--sb-warning-bg)',
                    color: 'var(--sb-warning)',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center'
                  }}
                >
                  <Building2 size={20} />
                </div>
              </div>
              <div style={{ fontSize: '1.6rem', fontWeight: 800, color: 'var(--sb-primary-900)' }}>
                {totalFacilities} cơ sở
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--sb-success)', marginTop: '4px' }}>
                {approvedFacilities} cơ sở đã được duyệt hoạt động
              </div>
            </div>

            <div className="card" style={{ padding: '20px' }}>
              <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '12px' }}>
                <span style={{ fontSize: '0.825rem', color: 'var(--sb-text-muted)', fontWeight: 600 }}>
                  Số lượng sân
                </span>
                <div
                  style={{
                    width: '36px',
                    height: '36px',
                    borderRadius: '8px',
                    backgroundColor: 'var(--sb-primary-100)',
                    color: 'var(--sb-primary-700)',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center'
                  }}
                >
                  <Trophy size={20} />
                </div>
              </div>
              <div style={{ fontSize: '1.6rem', fontWeight: 800, color: 'var(--sb-primary-900)' }}>
                {totalCourts} sân
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--sb-text-muted)', marginTop: '4px' }}>
                {availableCourts} sân đang sẵn sàng nhận khách
              </div>
            </div>
          </div>

          {/* Middle Section: Doanh thu Biểu đồ và Lối tắt */}
          <div
            style={{
              display: 'grid',
              gridTemplateColumns: '2fr 1fr',
              gap: '24px',
              marginBottom: '32px'
            }}
            className="owner-dash-middle"
          >
            {/* Doanh thu theo tháng */}
            <div className="card" style={{ padding: '24px' }}>
              <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '20px' }}>
                <h3 style={{ fontSize: '1.15rem', margin: 0, display: 'flex', alignItems: 'center', gap: '8px' }}>
                  <TrendingUp size={18} color="var(--sb-primary-600)" /> Biểu đồ doanh thu 4 tháng gần nhất
                </h3>
                <span style={{ fontSize: '0.8rem', color: 'var(--sb-text-muted)' }}>Đơn vị: VNĐ</span>
              </div>

              <div
                style={{
                  height: '200px',
                  display: 'flex',
                  alignItems: 'flex-end',
                  gap: '24px',
                  paddingTop: '20px',
                  borderBottom: '1px solid var(--sb-border)',
                  paddingBottom: '10px'
                }}
              >
                {monthlyRevenue.map((item, idx) => {
                  const heightPct = Math.max(4, Math.round((item.amount / maxAmount) * 100));
                  const isCurrent = idx === monthlyRevenue.length - 1;
                  return (
                    <div
                      key={idx}
                      style={{
                        flex: 1,
                        display: 'flex',
                        flexDirection: 'column',
                        alignItems: 'center',
                        gap: '8px',
                        height: '100%',
                        justifyContent: 'flex-end'
                      }}
                    >
                      <span style={{ fontSize: '0.75rem', fontWeight: 700, color: 'var(--sb-primary-800)' }}>
                        {formatCurrency(item.amount)}
                      </span>
                      <div
                        style={{
                          width: '100%',
                          maxWidth: '48px',
                          height: `${heightPct}%`,
                          backgroundColor: isCurrent ? 'var(--sb-primary-600)' : 'var(--sb-primary-100)',
                          borderRadius: '6px 6px 0 0',
                          transition: 'height 400ms ease'
                        }}
                      />
                      <span style={{ fontSize: '0.8rem', color: 'var(--sb-text-secondary)', fontWeight: 600 }}>
                        {item.month}
                      </span>
                    </div>
                  );
                })}
              </div>
            </div>

            {/* Phím tắt quản lý */}
            <div className="card" style={{ padding: '24px' }}>
              <h3 style={{ fontSize: '1.15rem', marginBottom: '16px' }}>Thao tác nhanh</h3>
              <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                <Link to={ROUTES.OWNER_CALENDAR} className="btn btn-secondary" style={{ justifyContent: 'space-between' }}>
                  <span>Lịch biểu đặt sân trực quan</span> <ArrowRight size={16} />
                </Link>
                <Link to={ROUTES.OWNER_COURTS} className="btn btn-secondary" style={{ justifyContent: 'space-between' }}>
                  <span>Quản lý sân & Khung giờ cho thuê</span> <ArrowRight size={16} />
                </Link>
                <Link to={ROUTES.OWNER_PRICING} className="btn btn-secondary" style={{ justifyContent: 'space-between' }}>
                  <span>Quản lý quy tắc giá giờ vàng</span> <ArrowRight size={16} />
                </Link>
                <Link to={ROUTES.OWNER_BLOCKED_SLOTS} className="btn btn-secondary" style={{ justifyContent: 'space-between' }}>
                  <span>Khóa sân / Đặt lịch bảo trì</span> <ArrowRight size={16} />
                </Link>
                <Link to={ROUTES.OWNER_REVENUE} className="btn btn-secondary" style={{ justifyContent: 'space-between' }}>
                  <span>Báo cáo doanh thu & Dòng tiền</span> <ArrowRight size={16} />
                </Link>
              </div>
            </div>
          </div>

          {/* Đơn đặt sân gần đây */}
          <div className="card" style={{ padding: '24px' }}>
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '20px' }}>
              <h3 style={{ margin: 0, fontSize: '1.15rem' }}>Đơn đặt sân mới nhất tại cơ sở</h3>
              <Link to={ROUTES.OWNER_BOOKINGS} style={{ fontSize: '0.85rem', color: 'var(--sb-primary-700)', fontWeight: 600 }}>
                Xem toàn bộ ({totalBookings})
              </Link>
            </div>

            {recentBookings.length === 0 ? (
              <EmptyState
                icon={CalendarCheck2}
                title="Chưa có đơn đặt sân nào"
                description="Các đơn đặt sân mới nhất từ khách hàng sẽ được hiển thị tại đây."
              />
            ) : (
              <div className="table-wrapper">
                <table className="sb-table">
                  <thead>
                    <tr>
                      <th>Mã đơn</th>
                      <th>Khách hàng</th>
                      <th>Sân thi đấu</th>
                      <th>Ngày & Khung giờ</th>
                      <th>Tổng tiền</th>
                      <th>Trạng thái</th>
                      <th>Thao tác</th>
                    </tr>
                  </thead>
                  <tbody>
                    {recentBookings.slice(0, 6).map((b) => {
                      const bId = b.id || b._id;
                      const slotBadges =
                        Array.isArray(b.timeSlotRanges) && b.timeSlotRanges.length > 0
                          ? b.timeSlotRanges.join(', ')
                          : '—';

                      return (
                        <tr key={bId}>
                          <td style={{ fontWeight: 700, fontFamily: 'monospace' }}>{b.bookingCode}</td>
                          <td>{b.customer?.fullName || 'Khách hàng'}</td>
                          <td>
                            <div style={{ fontWeight: 600 }}>{b.court?.name || 'Sân thể thao'}</div>
                            <div style={{ fontSize: '0.75rem', color: 'var(--sb-text-muted)' }}>
                              {b.facility?.name || ''}
                            </div>
                          </td>
                          <td>
                            <div>{formatDate(b.bookingDate || b.items?.[0]?.bookingDate)}</div>
                            <div style={{ fontSize: '0.75rem', color: 'var(--sb-primary-700)', fontWeight: 600, display: 'flex', alignItems: 'center', gap: '4px' }}>
                              <Clock size={12} /> {slotBadges}
                            </div>
                          </td>
                          <td style={{ fontWeight: 700, color: 'var(--sb-primary-700)' }}>
                            {formatCurrency(b.priceDetails?.originalAmount ?? 0)}
                          </td>
                          <td>
                            <StatusBadge status={b.status} />
                          </td>
                          <td>
                            <Link to={`/owner/bookings/${bId}`} className="btn btn-secondary btn-sm">
                              Chi tiết
                            </Link>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </>
      )}

      <style>{`
        @media (max-width: 960px) {
          .owner-dash-middle {
            grid-template-columns: 1fr !important;
          }
        }
      `}</style>
    </div>
  );
}

export default OwnerDashboardPage;

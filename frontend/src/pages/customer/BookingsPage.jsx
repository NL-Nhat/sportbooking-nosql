import { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { customerBookingService } from '../../services/customerBookingService.js';
import { publicCourtService } from '../../services/publicCourtService.js';
import { formatCurrency, formatDate } from '../../utils/formatters.js';
import { StatusBadge } from '../../components/ui/StatusBadge.jsx';
import { EmptyState } from '../../components/ui/EmptyState.jsx';
import { Search, Calendar, Clock, Star } from 'lucide-react';


// Hien thi khung gio theo mui gio Viet Nam
function formatHistoryTimeSlots(booking) {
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

  if (!Array.isArray(booking.items) || !booking.items.length) {
    return 'Chưa xác định';
  }

  return booking.items.map(item =>
    `${formatTime(item.startAt)} - ${formatTime(item.endAt)}`
  ).join(', ');
}

function formatHistoryAmount(amount) {
  return amount == null || !Number.isFinite(Number(amount))
    ? 'Chưa xác định'
    : formatCurrency(amount);
}

export function BookingsPage() {
  const {
    user,
    isAuthenticated,
    isCustomer,
    loading: authLoading
  } = useAuth();

  const [activeTab, setActiveTab] = useState('ALL');
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);
  const [retry, setRetry] = useState(0);
  const [result, setResult] = useState(null);

  const size = 10;
  const keyword = search.trim();

  const requestKey = JSON.stringify([
    user?.id, activeTab, keyword, page, retry
  ]);

  const canLoad = !authLoading &&
    isAuthenticated && isCustomer && Boolean(user?.id);

  useEffect(() => {
    if (!canLoad) return;

    let active = true;

    const loadBookings = async () => {
      try {
        const response =
          await customerBookingService.getMyBookings({
            status: activeTab,
            keyword,
            page,
            size
          });

        // Lay thong tin san, khong goi trung cung mot san
        const courtIds = [...new Set(
          response.data.map(b => b.courtId)
        )];

        const courts = await Promise.all(
          courtIds.map(async id => [
            id,
            await publicCourtService.getById(id)
              .catch(() => null)
          ])
        );

        const courtMap = Object.fromEntries(courts);

        const data = response.data.map(booking => ({
          ...booking,
          court: courtMap[booking.courtId],
          facility: courtMap[booking.courtId]?.facility
        }));

        if (active) {
          setResult({
            key: requestKey,
            data,
            meta: response.meta,
            error: ''
          });
        }

      } catch (err) {
        if (active) {
          setResult({
            key: requestKey,
            data: [],
            meta: null,
            error: err.message ||
              'Không thể tải lịch sử đặt sân.'
          });
        }
      }
    };

    const timer = setTimeout(loadBookings, 250);

    return () => {
      active = false;
      clearTimeout(timer);
    };

  }, [canLoad, activeTab, keyword, page, requestKey]);

  const currentResult = canLoad && result?.key === requestKey
    ? result
    : null;

  const filtered = currentResult?.data ?? [];
  const meta = currentResult?.meta;

  const loading = authLoading ||
    (canLoad && !currentResult);

  const error = !authLoading && !canLoad
    ? 'Vui lòng đăng nhập bằng tài khoản khách hàng.'
    : currentResult?.error || '';

  const tabs = [
    { key: 'ALL', label: 'Tất cả' },
    { key: 'CONFIRMED', label: 'Đã xác nhận' },
    { key: 'PENDING_PAYMENT', label: 'Chờ thanh toán' },
    { key: 'COMPLETED', label: 'Đã hoàn thành' },
    { key: 'CANCELLED', label: 'Đã hủy' },
    { key: 'EXPIRED', label: 'Hết hạn giữ chỗ' }
  ];



  return (
    <div>
      <div style={{ marginBottom: '24px' }}>
        <h1 style={{ fontSize: '1.65rem', marginBottom: '6px' }}>Lịch sử đặt sân của tôi</h1>
        <p>Theo dõi tiến độ, kiểm tra hóa đơn và đánh giá chất lượng buổi tập</p>
      </div>

      {/* Controls: Search and Tabs */}
      <div className="card" style={{ padding: '16px', marginBottom: '24px' }}>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '16px', alignItems: 'center', justifyContent: 'space-between' }}>
          <div style={{ display: 'flex', gap: '8px', overflowX: 'auto' }}>
            {tabs.map((t) => (
              <button
                key={t.key}
                onClick={() => {
                  setActiveTab(t.key);
                  setPage(0);
                }}
                className={`btn btn-sm ${activeTab === t.key ? 'btn-primary' : 'btn-secondary'}`}
              >
                {t.label}
              </button>
            ))}
          </div>

          <div style={{ position: 'relative', minWidth: '220px' }}>
            <input
              type="text"
              className="form-control"
              style={{ height: '36px', fontSize: '0.825rem', paddingRight: '32px' }}
              placeholder="Tìm theo mã đơn đặt sân"
              value={search}
              onChange={(e) => {
                setSearch(e.target.value);
                setPage(0);
              }}
            />
            <Search size={15} style={{ position: 'absolute', right: '10px', top: '11px', color: 'var(--sb-text-muted)' }} />
          </div>
        </div>
      </div>

      {/* Bookings List */}
      {loading ? (
        <div style={{ textAlign: 'center', padding: '60px' }}>Đang tải danh sách đặt sân...</div>
      ) : error ? (
  <div className="card" style={{
    padding: '24px',
    textAlign: 'center'
  }}>
    <p style={{ color: 'var(--sb-danger)' }}>
      {error}
    </p>

    {canLoad && (
      <button
        className="btn btn-primary"
        onClick={() => setRetry(prev => prev + 1)}
      >
        Thử lại
      </button>
    )}
  </div>
) : filtered.length === 0 ? (
        <EmptyState
          title="Không tìm thấy đơn đặt sân nào"
          description="Bạn chưa có đơn đặt sân nào ở trạng thái này."
          action={
            <Link to="/search" className="btn btn-primary btn-sm">
              Tìm và đặt sân ngay
            </Link>
          }
        />
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          {filtered.map((b) => (
            <div key={b.bookingId} className="card card-hover" style={{ padding: '20px' }}>
              <div style={{
                display: 'flex',
                flexWrap: 'wrap',
                alignItems: 'center',
                justifyContent: 'space-between',
                borderBottom: '1px solid var(--sb-border)',
                paddingBottom: '14px',
                marginBottom: '16px',
                gap: '12px'
              }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                  <span style={{ fontWeight: 800, fontSize: '0.95rem', fontFamily: 'monospace', color: 'var(--sb-primary-900)' }}>
                    {b.bookingCode}
                  </span>
                  <StatusBadge status={b.status} />
                  <StatusBadge status={b.paymentStatus} />
                </div>
                <div style={{ fontSize: '0.8rem', color: 'var(--sb-text-muted)' }}>
                  Ngày tạo đơn: {formatDate(b.createdAt)}
                </div>
              </div>

              <div style={{
                display: 'flex',
                flexWrap: 'wrap',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: '20px'
              }}>
                <div>
                  <h3 style={{ fontSize: '1.1rem', margin: '0 0 6px' }}>
                    <Link to={`/account/bookings/${b.bookingId}`} style={{ color: 'var(--sb-text-primary)' }}>
                      {b.court?.name || b.courtId}
                    </Link>
                  </h3>
                  <div style={{ fontSize: '0.875rem', color: 'var(--sb-text-secondary)', marginBottom: '8px' }}>
                    Cơ sở: <strong>
                      {b.facility?.name || 'Đang cập nhật'}
                    </strong>
                  </div>
                  <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: '16px', fontSize: '0.825rem', color: 'var(--sb-text-muted)' }}>
                    <span><Calendar size={14} style={{ display: 'inline', verticalAlign: 'text-top' }} /> {formatDate(b.items?.[0]?.bookingDate || b.bookingDate)}</span>
                    <span>
                      <Clock size={14} style={{ display: 'inline', verticalAlign: 'text-top' }} />{' '}
                      Khung giờ: <strong style={{ color: 'var(--sb-primary-700)' }}>{formatHistoryTimeSlots(b)}</strong> ({b.totalDurationMinutes ?? 0} phút)
                    </span>
                  </div>
                </div>

                <div style={{ textAlign: 'right', display: 'flex', flexDirection: 'column', alignItems: 'flex-end', gap: '6px' }}>
                  <div style={{ fontSize: '1.2rem', fontWeight: 800, color: 'var(--sb-primary-700)' }}>
                    {formatHistoryAmount(b.priceDetails?.originalAmount)}
                  </div>
                  <div style={{ fontSize: '0.75rem', color: 'var(--sb-text-secondary)' }}>
                    Đã trả: <strong>{formatHistoryAmount(b.priceDetails?.paidAmount)}</strong> • Còn lại: <strong>{formatHistoryAmount(b.priceDetails?.remainingAmount)}</strong>
                  </div>

                  <div style={{ display: 'flex', gap: '8px' }}>
                    {b.status === 'COMPLETED' && (
                      <Link to={`/account/reviews/new/${b.bookingId}`} className="btn btn-outline-primary btn-sm">
                        <Star size={14} /> Viết đánh giá
                      </Link>
                    )}
                    <Link to={`/account/bookings/${b.bookingId}`} className="btn btn-primary btn-sm">
                      Chi tiết đơn
                    </Link>
                  </div>
                </div>
              </div>
            </div>
          
          ))}
        </div>
      )}

      {!loading && !error && meta &&
        (meta.totalPages > 1 || page > 0) && (
        <div style={{
          display: 'flex',
          justifyContent: 'center',
          alignItems: 'center',
          gap: '16px',
          marginTop: '24px'
        }}>
          <button
            className="btn btn-secondary btn-sm"
            disabled={page === 0}
            onClick={() => setPage(prev => prev - 1)}
          >
            Trang trước
          </button>

          <span>
            Trang {page + 1}/{Math.max(1, meta.totalPages)}
          </span>

          <button
            className="btn btn-secondary btn-sm"
            disabled={!meta.hasNext}
            onClick={() => setPage(prev => prev + 1)}
          >
            Trang sau
          </button>
        </div>
      )}
    </div>
  );
}

export default BookingsPage;



import { useEffect, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { customerBookingService } from '../../services/customerBookingService.js';
import { customerPaymentService } from '../../services/customerPaymentService.js';
import { publicCourtService } from '../../services/publicCourtService.js';
import { formatCurrency } from '../../utils/formatters.js';
import { StatusBadge } from '../../components/ui/StatusBadge.jsx';
import { ROUTES } from '../../constants/routes.js';
import {
  ArrowLeft,
  CreditCard,
  Calendar,
  MapPin,
  ReceiptText,
  RefreshCw
} from 'lucide-react';

// Hien thi ngay gio Viet Nam
function formatVietnamTime(value, includeDate = false) {
  if (!value) return 'Chưa xác định';

  const date = new Date(value);

  if (Number.isNaN(date.getTime())) {
    return 'Chưa xác định';
  }

  return new Intl.DateTimeFormat('vi-VN', {
    timeZone: 'Asia/Ho_Chi_Minh',
    ...(includeDate ? {
      day: '2-digit',
      month: '2-digit',
      year: 'numeric'
    } : {}),
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23'
  }).format(date);
}

// Hien thi so tien
function displayAmount(amount) {
  if (
    amount == null ||
    amount === '' ||
    !Number.isFinite(Number(amount))
  ) {
    return 'Chưa xác định';
  }

  return formatCurrency(amount);
}

const PAYMENT_TYPES = {
  DEPOSIT: 'Đặt cọc 20%',
  FULL: 'Thanh toán 100%',
  REMAINING: 'Thanh toán phần còn lại',
  REFUND: 'Hoàn tiền'
};

const PAYMENT_METHODS = {
  ONLINE: 'Trực tuyến',
  CASH: 'Tiền mặt',
  BANK_TRANSFER: 'Chuyển khoản'
};

const PAYMENT_OPTIONS = {
  DEPOSIT_20_PERCENT: 'Đặt cọc 20%',
  FULL_PAYMENT: 'Thanh toán 100%'
};

export function BookingDetailPage() {
  const { id } = useParams();

  const {
    user,
    isAuthenticated,
    isCustomer,
    loading: authLoading
  } = useAuth();

  const [result, setResult] = useState(null);
  const [retry, setRetry] = useState(0);

  const canLoad =
    !authLoading &&
    isAuthenticated &&
    isCustomer &&
    Boolean(user?.id);

  const requestKey = JSON.stringify([
    user?.id,
    id,
    retry
  ]);

  // Lay chi tiet don va giao dich tu Backend
  useEffect(() => {
    if (!canLoad) return;

    let active = true;

    const loadBooking = async () => {
      try {
        const booking =
          await customerBookingService.getById(id);

        const [court, paymentResult] =
          await Promise.all([
            publicCourtService
              .getById(booking.courtId)
              .catch(() => null),

            customerPaymentService
              .getByBookingId(id)
              .then(data => ({
                data,
                error: ''
              }))
              .catch(err => ({
                data: [],
                error: err.message ||
                  'Không thể tải lịch sử giao dịch.'
              }))
          ]);

        if (active) {
          setResult({
            key: requestKey,
            booking,
            court,
            payments: paymentResult.data,
            paymentsError: paymentResult.error,
            error: ''
          });
        }

      } catch (err) {
        if (active) {
          setResult({
            key: requestKey,
            booking: null,
            court: null,
            payments: [],
            paymentsError: '',
            error: err.message ||
              'Không thể tải chi tiết đơn đặt sân.'
          });
        }
      }
    };

    loadBooking();

    return () => {
      active = false;
    };

  }, [canLoad, id, requestKey]);

  const currentResult =
    canLoad && result?.key === requestKey
      ? result
      : null;

  if (authLoading || (canLoad && !currentResult)) {
    return (
      <div style={{
        textAlign: 'center',
        padding: '80px'
      }}>
        Đang tải chi tiết đơn đặt sân...
      </div>
    );
  }

  if (!canLoad) {
    return (
      <div style={{
        textAlign: 'center',
        padding: '60px'
      }}>
        <h3>Vui lòng đăng nhập bằng tài khoản khách hàng</h3>

        <Link to="/login" className="btn btn-primary">
          Đăng nhập
        </Link>
      </div>
    );
  }

  if (currentResult?.error || !currentResult?.booking) {
    return (
      <div style={{
        textAlign: 'center',
        padding: '60px'
      }}>
        <h3>Không thể tải đơn đặt sân</h3>

        <p>{currentResult?.error}</p>

        <div style={{
          display: 'flex',
          justifyContent: 'center',
          gap: '12px'
        }}>
          <button
            className="btn btn-primary"
            onClick={() => setRetry(prev => prev + 1)}
          >
            Thử lại
          </button>

          <Link
            to={ROUTES.BOOKINGS}
            className="btn btn-secondary"
          >
            Quay lại danh sách
          </Link>
        </div>
      </div>
    );
  }

  const {
    booking,
    court,
    payments,
    paymentsError
  } = currentResult;

  const facility = court?.facility;
  const price = booking.priceDetails;

  const items = Array.isArray(booking.items)
    ? booking.items
    : [];

  const address = [
    facility?.address?.detail ||
      facility?.address?.fullAddress,
    facility?.address?.district
  ].filter(Boolean).join(', ');

  const hasDemoPayment = payments.some(
    payment => payment.provider === 'DEMO'
  );

  const canPayInitial =
    booking.status === 'PENDING_PAYMENT' &&
    booking.paymentStatus === 'UNPAID' &&
    booking.paymentEligible === true;

  const canPayRemaining =
    booking.status === 'CONFIRMED' &&
    booking.paymentStatus === 'DEPOSIT_PAID' &&
    Number(price?.remainingAmount) > 0;

  return (
    <div>
      {/* Quay lai danh sach */}
      <div style={{ marginBottom: '20px' }}>
        <Link
          to={ROUTES.BOOKINGS}
          style={{
            display: 'inline-flex',
            alignItems: 'center',
            gap: '6px',
            fontWeight: 600
          }}
        >
          <ArrowLeft size={16} />
          Quay lại danh sách đơn đặt sân
        </Link>
      </div>

      {/* Thong tin chung */}
      <div className="card" style={{
        padding: '28px',
        marginBottom: '24px'
      }}>
        <div style={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          flexWrap: 'wrap',
          gap: '16px'
        }}>
          <div>
            <h2>Chi tiết đơn đặt sân</h2>

            <p style={{
              fontFamily: 'monospace',
              wordBreak: 'break-all'
            }}>
              {booking.bookingCode}
            </p>

            <div style={{
              display: 'flex',
              flexWrap: 'wrap',
              gap: '8px'
            }}>
              <StatusBadge status={booking.status} />
              <StatusBadge status={booking.paymentStatus} />
            </div>
          </div>

          <button
            className="btn btn-secondary"
            onClick={() => setRetry(prev => prev + 1)}
          >
            <RefreshCw size={16} />
            Tải lại dữ liệu
          </button>
        </div>

        {hasDemoPayment && (
          <div style={{
            marginTop: '20px',
            padding: '12px',
            borderRadius: '8px',
            backgroundColor: 'var(--sb-info-bg)'
          }}>
            Đơn có giao dịch thanh toán mô phỏng.
            Giao dịch DEMO không phát sinh tiền thật.
          </div>
        )}

        <div style={{
          display: 'grid',
          gridTemplateColumns:
            'repeat(auto-fit, minmax(260px, 1fr))',
          gap: '28px',
          marginTop: '24px'
        }}>
          {/* Thong tin san */}
          <div>
            <h3>
              <MapPin size={18} /> Thông tin sân thi đấu
            </h3>

            <p>
              Sân: <strong>
                {court?.name || booking.courtId}
              </strong>
            </p>

            <p>
              Cơ sở: <strong>
                {facility?.name || 'Đang cập nhật'}
              </strong>
            </p>

            <p>
              Địa chỉ: {address || 'Đang cập nhật'}
            </p>

            <p>
              Tổng thời lượng:{' '}
              <strong>
                {booking.totalDurationMinutes ?? '—'} phút
              </strong>
            </p>

            <h3 style={{ marginTop: '20px' }}>
              <Calendar size={18} /> Khung giờ đã đặt
            </h3>

            {items.length === 0 && (
              <p>Chưa có thông tin khung giờ.</p>
            )}

            {items.map((item, index) => (
              <div
                key={`${item.startAt}-${index}`}
                style={{
                  padding: '12px',
                  marginBottom: '8px',
                  backgroundColor: 'var(--sb-background)',
                  borderRadius: '8px'
                }}
              >
                <strong>
                  {item.bookingDate
                    ? item.bookingDate.split('-').reverse().join('/')
                    : 'Chưa xác định'}
                </strong>

                <div style={{ marginTop: '6px' }}>
                  {formatVietnamTime(item.startAt)}
                  {' - '}
                  {formatVietnamTime(item.endAt)}
                </div>

                <div style={{ marginTop: '6px' }}>
                  {item.durationMinutes ?? '—'} phút
                  {' • '}
                  {displayAmount(item.amount)}
                </div>
              </div>
            ))}
          </div>

          {/* Thong tin thanh toan */}
          <div>
            <h3>
              <CreditCard size={18} /> Chi tiết thanh toán
            </h3>

            <div style={{
              backgroundColor: 'var(--sb-background)',
              borderRadius: '8px',
              padding: '16px'
            }}>
              <p>
                Hình thức thanh toán:{' '}
                <strong>
                  {PAYMENT_OPTIONS[booking.paymentOption] ||
                    booking.paymentOption ||
                    'Chưa xác định'}
                </strong>
              </p>

              {[
                ['Tổng tiền', price?.originalAmount],
                ['Tiền cọc 20%', price?.depositRequired],
                ['Đã thanh toán theo hệ thống', price?.paidAmount],
                ['Số tiền còn lại', price?.remainingAmount]
              ].map(([label, amount]) => (
                <div
                  key={label}
                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    gap: '12px',
                    padding: '10px 0',
                    borderBottom: '1px solid var(--sb-border)'
                  }}
                >
                  <span>{label}</span>
                  <strong>{displayAmount(amount)}</strong>
                </div>
              ))}

              {booking.holdExpiresAt &&
                booking.status === 'PENDING_PAYMENT' && (
                <p style={{ marginTop: '12px' }}>
                  Hạn giữ chỗ:{' '}
                  {formatVietnamTime(
                    booking.holdExpiresAt, true
                  )}
                </p>
              )}
            </div>

            <div style={{
              display: 'flex',
              flexDirection: 'column',
              gap: '10px',
              marginTop: '16px'
            }}>
              {canPayInitial && (
                <Link
                  to={`/payment/${encodeURIComponent(id)}`}
                  className="btn btn-primary"
                >
                  <CreditCard size={16} />
                  Tiếp tục thanh toán
                </Link>
              )}

              {canPayRemaining && (
                <button
                  className="btn btn-primary"
                  disabled
                  title="Chức năng đang phát triển"
                >
                  Thanh toán phần còn lại
                  {' ('}
                  {displayAmount(price?.remainingAmount)}
                  {')'}
                </button>
              )}

              {booking.status === 'CONFIRMED' && (
                <button
                  className="btn btn-danger"
                  disabled
                  title="Chức năng đang phát triển"
                >
                  Hủy đặt sân
                </button>
              )}

              {booking.status === 'CONFIRMED' && (
                <small>
                  Thanh toán phần còn lại và hủy đơn
                  sẽ được hỗ trợ ở bản cập nhật tiếp theo.
                </small>
              )}
            </div>
          </div>
        </div>
      </div>

      {/* Lich su giao dich */}
      <div className="card" style={{
        padding: '24px'
      }}>
        <h3 style={{ marginBottom: '20px' }}>
          <ReceiptText size={20} />
          {' '}Lịch sử giao dịch
        </h3>

        {paymentsError ? (
          <div>
            <p style={{ color: 'var(--sb-danger)' }}>
              {paymentsError}
            </p>

            <button
              className="btn btn-secondary"
              onClick={() => setRetry(prev => prev + 1)}
            >
              Thử tải lại
            </button>
          </div>
        ) : payments.length === 0 ? (
          <p>Đơn đặt sân chưa có giao dịch thanh toán.</p>
        ) : (
          <div style={{ overflowX: 'auto' }}>
            <table className="table" style={{
              width: '100%',
              minWidth: '650px',
              borderCollapse: 'collapse'
            }}>
              <thead>
                <tr style={{ textAlign: 'left' }}>
                  {[
                    'Loại giao dịch',
                    'Số tiền',
                    'Phương thức',
                    'Trạng thái',
                    'Thời gian'
                  ].map(label => (
                    <th key={label} style={{ padding: '12px' }}>
                      {label}
                    </th>
                  ))}
                </tr>
              </thead>

              <tbody>
                {payments.map(payment => (
                  <tr
                    key={payment.paymentId}
                    style={{
                      borderTop: '1px solid var(--sb-border)'
                    }}
                  >
                    <td style={{ padding: '12px' }}>
                      <strong>
                        {PAYMENT_TYPES[payment.paymentType] ||
                          payment.paymentType}
                      </strong>

                      <div style={{
                        fontSize: '0.75rem',
                        color: 'var(--sb-text-muted)',
                        wordBreak: 'break-all',
                        marginTop: '4px'
                      }}>
                        {payment.transactionCode ||
                          payment.paymentId}
                      </div>
                    </td>

                    <td style={{ padding: '12px' }}>
                      <strong>
                        {displayAmount(payment.amount)}
                      </strong>
                    </td>

                    <td style={{ padding: '12px' }}>
                      {payment.provider === 'DEMO'
                        ? 'Mô phỏng (DEMO)'
                        : PAYMENT_METHODS[payment.method] ||
                          payment.method ||
                          'Chưa xác định'}
                    </td>

                    <td style={{ padding: '12px' }}>
                      <StatusBadge
                        status={payment.status}
                        customLabel={
                          payment.status === 'PENDING'
                            ? 'Chờ thanh toán'
                            : undefined
                        }
                      />
                    </td>

                    <td style={{ padding: '12px' }}>
                      {formatVietnamTime(
                        payment.refundedAt ||
                        payment.paidAt ||
                        payment.createdAt,
                        true
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}

export default BookingDetailPage;

import { useEffect, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { customerBookingService } from '../../services/customerBookingService.js';
import { publicCourtService } from '../../services/publicCourtService.js';
import { StatusBadge } from '../../components/ui/StatusBadge.jsx';
import { formatCurrency, formatDate } from '../../utils/formatters.js';
import {
  Clock,
  CreditCard,
  ShieldCheck,
  ArrowLeft,
  AlertCircle,
  CheckCircle2,
  RefreshCw,
  Wallet
} from 'lucide-react';

const VALID_PAYMENT_OPTIONS = ['DEPOSIT_20_PERCENT', 'FULL_PAYMENT'];

const PAYMENT_STATUS_LABELS = {
  UNPAID: 'Chưa thanh toán',
  DEPOSIT_PAID: 'Đã cọc 20%',
  PAID: 'Đã thanh toán đủ',
  REFUND_PENDING: 'Đang chờ hoàn tiền',
  PARTIALLY_REFUNDED: 'Hoàn tiền một phần',
  REFUNDED: 'Đã hoàn tiền',
  PAYMENT_FAILED: 'Thanh toán thất bại'
};

// Hiển thị giờ theo múi giờ Việt Nam
function formatVietnamTime(value, includeDate = false) {
  if (!value) return '';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return '';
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

function parseTimestampMs(value) {
  if (!value) return null;
  const ms = new Date(value).getTime();
  return Number.isFinite(ms) ? ms : null;
}

function parseValidAmount(value) {
  if (value === null || value === undefined || value === '') return null;
  const num = typeof value === 'number' ? value : Number(value);
  if (!Number.isFinite(num) || num < 0) return null;
  return num;
}

function formatCountdown(remainingSeconds) {
  const safeSeconds = Math.max(0, Math.floor(remainingSeconds));
  const minutes = Math.floor(safeSeconds / 60);
  const seconds = safeSeconds % 60;
  return `${String(minutes).padStart(2, '0')}:${String(seconds).padStart(2, '0')}`;
}

function resolveDefaultPaymentOption(booking) {
  return VALID_PAYMENT_OPTIONS.includes(booking?.paymentOption)
    ? booking.paymentOption
    : 'DEPOSIT_20_PERCENT';
}

function resolveIneligibleMessage(booking, isHoldActive, hasValidTimer) {
  if (!booking) {
    return 'Không tìm thấy thông tin đơn đặt sân.';
  }
  if (
    booking.status === 'PENDING_PAYMENT' &&
    booking.paymentStatus === 'UNPAID' &&
    (!hasValidTimer || !isHoldActive)
  ) {
    return booking.paymentIneligibleReason ||
      'Thời hạn giữ chỗ đã hết hoặc không thể xác định từ máy chủ. Vui lòng kiểm tra lại trạng thái đơn.';
  }
  if (booking.paymentIneligibleReason) {
    return booking.paymentIneligibleReason;
  }
  switch (booking.status) {
    case 'CONFIRMED':
      return 'Đơn đặt sân đã được xác nhận, không thể bắt đầu lại giao dịch thanh toán lần đầu.';
    case 'CANCELLED':
      return 'Đơn đặt sân đã bị hủy.';
    case 'EXPIRED':
      return 'Đơn đặt sân đã hết hạn giữ chỗ.';
    case 'COMPLETED':
      return 'Đơn đặt sân đã hoàn thành.';
    default:
      return 'Đơn đặt sân hiện không đủ điều kiện để bắt đầu thanh toán lần đầu.';
  }
}

export function PaymentPage() {
  const { bookingId } = useParams();
  const {
    user,
    isAuthenticated,
    isCustomer,
    loading: authLoading
  } = useAuth();

  const [result, setResult] = useState(null);
  const [retry, setRetry] = useState(0);
  const [nowPerf, setNowPerf] = useState(() => performance.now());
  const [selectedOptionState, setSelectedOptionState] = useState(null);

  const requestKey = JSON.stringify([bookingId, user?.id, retry]);
  const selectionScope = `${user?.id || ''}:${bookingId || ''}`;
  const loginUrl = `/login?redirect=${encodeURIComponent(`/payment/${bookingId}`)}`;

  // Lấy booking thật từ Backend
  useEffect(() => {
    if (authLoading || !isAuthenticated || !isCustomer) {
      return;
    }

    let active = true;

    const loadBooking = async () => {
      try {
        const booking = await customerBookingService.getById(bookingId);
        const receivedAtPerf = performance.now();
        const court = await publicCourtService
          .getById(booking.courtId)
          .catch(() => null);

        if (active) {
          setNowPerf(receivedAtPerf);
          setResult({
            key: requestKey,
            booking,
            court,
            receivedAtPerf,
            error: ''
          });
        }
      } catch (err) {
        if (active) {
          setResult({
            key: requestKey,
            booking: null,
            court: null,
            receivedAtPerf: performance.now(),
            error: err.message || 'Không thể tải thông tin đơn đặt sân.'
          });
        }
      }
    };

    loadBooking();

    return () => {
      active = false;
    };
  }, [bookingId, requestKey, authLoading, isAuthenticated, isCustomer]);

  // Cập nhật đồng hồ giữ chỗ mỗi giây dựa trên performance.now()
  useEffect(() => {
    const timer = setInterval(() => {
      setNowPerf(performance.now());
    }, 1000);
    return () => clearInterval(timer);
  }, []);

  const currentResult = result?.key === requestKey ? result : null;
  const booking = currentResult?.booking;
  const court = currentResult?.court;
  const error = currentResult?.error || '';

  if (authLoading) {
    return (
      <div style={{ textAlign: 'center', padding: '80px 20px' }}>
        Đang kiểm tra tài khoản...
      </div>
    );
  }

  if (!isAuthenticated || !isCustomer) {
    return (
      <div style={{ textAlign: 'center', padding: '80px 20px' }}>
        <h3>Vui lòng đăng nhập bằng tài khoản khách hàng</h3>
        <Link
          to={isAuthenticated ? '/' : loginUrl}
          className="btn btn-primary"
          style={{ marginTop: '20px' }}
        >
          {isAuthenticated ? 'Về trang chủ' : 'Đăng nhập'}
        </Link>
      </div>
    );
  }

  if (!currentResult) {
    return (
      <div style={{ textAlign: 'center', padding: '80px 20px' }}>
        Đang tải thông tin thanh toán...
      </div>
    );
  }

  if (error || !booking) {
    return (
      <div className="container" style={{ textAlign: 'center', padding: '80px 20px' }}>
        <h3>Không thể tải đơn đặt sân</h3>
        <p style={{ margin: '16px 0' }}>
          {error || 'Không tìm thấy đơn đặt sân.'}
        </p>
        <div style={{ display: 'flex', justifyContent: 'center', gap: '12px', flexWrap: 'wrap' }}>
          <button
            className="btn btn-primary"
            type="button"
            onClick={() => setRetry((previous) => previous + 1)}
          >
            Thử lại
          </button>
          <Link to="/courts" className="btn btn-secondary">
            Danh sách sân
          </Link>
        </div>
      </div>
    );
  }

  // Tính thời hạn giữ chỗ dựa theo serverTime và holdExpiresAt
  const serverTimeMs = parseTimestampMs(booking.serverTime);
  const expiresAtMs = parseTimestampMs(booking.holdExpiresAt);
  const hasValidTimer = serverTimeMs !== null && expiresAtMs !== null;
  const elapsedMs = Math.max(0, nowPerf - currentResult.receivedAtPerf);
  const remainingMs = hasValidTimer
    ? Math.max(0, expiresAtMs - (serverTimeMs + elapsedMs))
    : 0;
  const remainingSeconds = Math.floor(remainingMs / 1000);
  const isHoldActive = hasValidTimer && remainingSeconds > 0;
  const countdown = formatCountdown(remainingSeconds);

  // Kiểm tra dữ liệu giá từ Backend
  const price = booking.priceDetails;
  const totalAmount = parseValidAmount(price?.totalAmount ?? price?.originalAmount);
  const depositRequired = parseValidAmount(price?.depositRequired);
  const actualPaidAmount = parseValidAmount(price?.paidAmount);
  const actualRemainingAmount = parseValidAmount(price?.remainingAmount);
  const hasValidPriceForPayment =
    Boolean(price) &&
    price.currency === 'VND' &&
    totalAmount !== null &&
    totalAmount > 0 &&
    depositRequired !== null &&
    depositRequired > 0 &&
    depositRequired <= totalAmount &&
    actualPaidAmount !== null &&
    actualPaidAmount === 0 &&
    actualRemainingAmount !== null &&
    actualRemainingAmount === totalAmount;

  const isBookingPending = booking.status === 'PENDING_PAYMENT';
  const isPaymentUnpaid = booking.paymentStatus === 'UNPAID';
  const canStartPayment =
    booking.paymentEligible === true &&
    isBookingPending &&
    isPaymentUnpaid &&
    isHoldActive &&
    hasValidPriceForPayment;

  const scopedOption =
    selectedOptionState?.scope === selectionScope &&
    VALID_PAYMENT_OPTIONS.includes(selectedOptionState.value)
      ? selectedOptionState.value
      : null;
  const paymentOption = scopedOption || resolveDefaultPaymentOption(booking);

  const handlePaymentOptionChange = (option) => {
    if (!canStartPayment || !VALID_PAYMENT_OPTIONS.includes(option)) {
      return;
    }
    setSelectedOptionState({
      scope: selectionScope,
      value: option
    });
  };

  const amountDueNow = canStartPayment
    ? (paymentOption === 'DEPOSIT_20_PERCENT' ? depositRequired : totalAmount)
    : null;
  const projectedRemainingAfterDeposit = hasValidPriceForPayment
    ? totalAmount - depositRequired
    : null;
  const projectedRemainingAfterPayment = canStartPayment
    ? (paymentOption === 'DEPOSIT_20_PERCENT' ? projectedRemainingAfterDeposit : 0)
    : null;

  const ineligibleMessage = resolveIneligibleMessage(
    booking,
    isHoldActive,
    hasValidTimer
  );

  const paymentButtonText = canStartPayment
    ? (paymentOption === 'DEPOSIT_20_PERCENT'
      ? `Đặt cọc ${formatCurrency(depositRequired)}`
      : `Thanh toán ${formatCurrency(totalAmount)}`)
    : 'Không thể bắt đầu thanh toán';

  const paymentOptionsConfig = [
    {
      value: 'DEPOSIT_20_PERCENT',
      title: 'Đặt cọc 20%',
      badge: 'Giữ sân ngay',
      description: 'Thanh toán trước 20% để xác nhận đặt sân, phần còn lại thanh toán sau.',
      payAmount: depositRequired,
      afterRemaining: projectedRemainingAfterDeposit
    },
    {
      value: 'FULL_PAYMENT',
      title: 'Thanh toán 100%',
      badge: 'Thanh toán đủ',
      description: 'Thanh toán toàn bộ tiền thuê sân một lần, không cần thu thêm phần còn lại.',
      payAmount: totalAmount,
      afterRemaining: 0
    }
  ];

  const isConfirmedOrCompleted =
    booking.status === 'CONFIRMED' || booking.status === 'COMPLETED';

  return (
    <div style={{ padding: '32px 0 64px' }}>
      <div className="container" style={{ maxWidth: '820px' }}>
        <Link
          to="/courts"
          style={{
            display: 'inline-flex',
            alignItems: 'center',
            gap: '8px',
            marginBottom: '20px',
            color: 'var(--sb-text-secondary)',
            fontWeight: 600,
            fontSize: '0.9rem'
          }}
        >
          <ArrowLeft size={16} />
          Danh sách sân
        </Link>

        {/* Tiêu đề & Mã đơn */}
        <div style={{ textAlign: 'center', marginBottom: '28px' }}>
          <h1 style={{ fontSize: '1.85rem', marginBottom: '10px' }}>
            Thanh toán đặt sân
          </h1>
          <div style={{
            display: 'inline-flex',
            alignItems: 'center',
            justifyContent: 'center',
            gap: '10px',
            flexWrap: 'wrap'
          }}>
            <span style={{ color: 'var(--sb-text-secondary)', fontSize: '0.95rem' }}>
              Mã đơn:{' '}
              <strong style={{
                fontFamily: 'var(--sb-font-mono)',
                color: 'var(--sb-text-primary)'
              }}>
                {booking.bookingCode}
              </strong>
            </span>
            <StatusBadge status={booking.status} />
          </div>
        </div>

        {/* Đồng hồ giữ chỗ hoặc thông báo không đủ điều kiện */}
        {canStartPayment ? (
          <div style={{
            padding: '20px',
            backgroundColor: 'var(--sb-warning-bg)',
            border: '1px solid var(--sb-accent-500)',
            borderRadius: 'var(--sb-radius-lg)',
            color: '#92400E',
            textAlign: 'center',
            marginBottom: '24px'
          }}>
            <div style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '8px',
              fontWeight: 700,
              fontSize: '1rem'
            }}>
              <Clock size={20} />
              Đang giữ chỗ sân
            </div>
            <div style={{
              fontSize: '2.1rem',
              fontWeight: 800,
              margin: '8px 0',
              fontVariantNumeric: 'tabular-nums',
              color: 'var(--sb-text-primary)'
            }}>
              {countdown}
            </div>
            <p style={{ margin: 0, fontSize: '0.875rem', color: '#92400E' }}>
              Hạn thanh toán:{' '}
              <strong>{formatVietnamTime(booking.holdExpiresAt, true)}</strong>
              {' '}({formatVietnamTime(booking.serverTime, true)} theo giờ máy chủ)
            </p>
          </div>
        ) : (
          <div style={{
            padding: '18px 20px',
            backgroundColor: isConfirmedOrCompleted
              ? 'var(--sb-success-bg)'
              : 'var(--sb-danger-bg)',
            border: `1px solid ${isConfirmedOrCompleted
              ? 'var(--sb-success)'
              : 'var(--sb-danger)'}`,
            borderRadius: 'var(--sb-radius-lg)',
            color: isConfirmedOrCompleted
              ? 'var(--sb-primary-900)'
              : '#991B1B',
            display: 'flex',
            alignItems: 'flex-start',
            gap: '12px',
            marginBottom: '24px'
          }}>
            {isConfirmedOrCompleted ? (
              <CheckCircle2 size={22} style={{ flexShrink: 0, marginTop: '2px' }} />
            ) : (
              <AlertCircle size={22} style={{ flexShrink: 0, marginTop: '2px' }} />
            )}
            <div style={{ minWidth: 0 }}>
              <div style={{ fontWeight: 700, marginBottom: '4px' }}>
                {isBookingPending && isPaymentUnpaid && !isHoldActive
                  ? 'Thời hạn giữ chỗ đã kết thúc'
                  : 'Đơn đặt sân không thể bắt đầu thanh toán lần đầu'}
              </div>
              <p style={{
                margin: 0,
                fontSize: '0.9rem',
                color: 'inherit',
                lineHeight: 1.5
              }}>
                {ineligibleMessage}
              </p>
              {booking.holdExpiresAt && isBookingPending && (
                <div style={{ fontSize: '0.82rem', marginTop: '6px', opacity: 0.9 }}>
                  Mốc hết hạn giữ chỗ: {formatVietnamTime(booking.holdExpiresAt, true)}
                </div>
              )}
            </div>
          </div>
        )}

        {/* Thông tin đơn đặt sân */}
        <div className="card" style={{ padding: '24px', marginBottom: '24px' }}>
          <h3 style={{ marginBottom: '16px' }}>Thông tin đơn đặt sân</h3>

          <div style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
            gap: '12px',
            marginBottom: '16px'
          }}>
            <div>
              <div style={{ fontSize: '0.8rem', color: 'var(--sb-text-muted)' }}>Sân thi đấu</div>
              <strong style={{ color: 'var(--sb-text-primary)' }}>
                {court?.name || booking.courtId}
              </strong>
            </div>

            {court?.facility?.name && (
              <div>
                <div style={{ fontSize: '0.8rem', color: 'var(--sb-text-muted)' }}>Cơ sở</div>
                <strong style={{ color: 'var(--sb-text-primary)' }}>
                  {court.facility.name}
                </strong>
              </div>
            )}

            <div>
              <div style={{ fontSize: '0.8rem', color: 'var(--sb-text-muted)' }}>
                Trạng thái thanh toán
              </div>
              <strong style={{ color: 'var(--sb-text-primary)' }}>
                {PAYMENT_STATUS_LABELS[booking.paymentStatus] || booking.paymentStatus}
              </strong>
            </div>

            <div>
              <div style={{ fontSize: '0.8rem', color: 'var(--sb-text-muted)' }}>
                Tổng thời lượng
              </div>
              <strong style={{ color: 'var(--sb-text-primary)' }}>
                {booking.totalDurationMinutes ?? 0} phút
              </strong>
            </div>
          </div>

          <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
            {(booking.items || []).map((item, index) => (
              <div
                key={`${item.startAt}-${index}`}
                style={{
                  padding: '12px 14px',
                  borderRadius: 'var(--sb-radius-sm)',
                  backgroundColor: 'var(--sb-background)',
                  border: '1px solid var(--sb-border-subtle)',
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  flexWrap: 'wrap',
                  gap: '10px'
                }}
              >
                <div>
                  <strong>
                    {formatVietnamTime(item.startAt)} - {formatVietnamTime(item.endAt)}
                  </strong>
                  <div style={{ fontSize: '0.8rem', color: 'var(--sb-text-muted)' }}>
                    {formatDate(item.bookingDate)}
                  </div>
                </div>
                <strong style={{ color: 'var(--sb-primary-800)' }}>
                  {item.amount == null ? 'Chưa xác định' : formatCurrency(item.amount)}
                </strong>
              </div>
            ))}
          </div>
        </div>

        {/* Lựa chọn hình thức thanh toán (chỉ hiển thị khi đủ điều kiện) */}
        {canStartPayment && (
          <div className="card" style={{ padding: '24px', marginBottom: '24px' }}>
            <h3 style={{
              display: 'flex',
              alignItems: 'center',
              gap: '8px',
              marginBottom: '6px'
            }}>
              <Wallet size={20} color="var(--sb-primary-700)" />
              Chọn hình thức thanh toán
            </h3>
            <p style={{ fontSize: '0.875rem', marginBottom: '16px' }}>
              Vui lòng chọn đặt cọc 20% để giữ sân hoặc thanh toán 100% toàn bộ đơn.
            </p>

            <div
              role="radiogroup"
              aria-label="Hình thức thanh toán"
              style={{
                display: 'grid',
                gridTemplateColumns: 'repeat(auto-fit, minmax(260px, 1fr))',
                gap: '14px'
              }}
            >
              {paymentOptionsConfig.map((option) => {
                const isSelected = paymentOption === option.value;
                return (
                  <label
                    key={option.value}
                    htmlFor={`payment-option-${option.value}`}
                    style={{
                      display: 'flex',
                      flexDirection: 'column',
                      justifyContent: 'space-between',
                      gap: '12px',
                      padding: '16px',
                      borderRadius: 'var(--sb-radius-md)',
                      border: isSelected
                        ? '2px solid var(--sb-primary-600)'
                        : '1px solid var(--sb-border)',
                      backgroundColor: isSelected
                        ? 'var(--sb-primary-50)'
                        : 'var(--sb-surface)',
                      cursor: 'pointer',
                      transition: 'border-color var(--sb-transition), background-color var(--sb-transition)'
                    }}
                  >
                    <div style={{ display: 'flex', alignItems: 'flex-start', gap: '10px' }}>
                      <input
                        id={`payment-option-${option.value}`}
                        type="radio"
                        name="paymentOption"
                        value={option.value}
                        checked={isSelected}
                        onChange={() => handlePaymentOptionChange(option.value)}
                        style={{
                          marginTop: '4px',
                          width: '18px',
                          height: '18px',
                          accentColor: 'var(--sb-primary-600)',
                          flexShrink: 0
                        }}
                      />
                      <div style={{ minWidth: 0, flex: 1 }}>
                        <div style={{
                          display: 'flex',
                          alignItems: 'center',
                          justifyContent: 'space-between',
                          gap: '8px',
                          flexWrap: 'wrap',
                          marginBottom: '4px'
                        }}>
                          <strong style={{
                            fontSize: '1rem',
                            color: 'var(--sb-text-primary)'
                          }}>
                            {option.title}
                          </strong>
                          <span className={isSelected ? 'badge badge-success' : 'badge badge-default'}>
                            {option.badge}
                          </span>
                        </div>
                        <p style={{
                          margin: 0,
                          fontSize: '0.84rem',
                          color: 'var(--sb-text-secondary)',
                          lineHeight: 1.45
                        }}>
                          {option.description}
                        </p>
                      </div>
                    </div>

                    <div style={{
                      paddingTop: '10px',
                      borderTop: '1px solid var(--sb-border-subtle)',
                      display: 'flex',
                      flexDirection: 'column',
                      gap: '4px',
                      fontSize: '0.85rem'
                    }}>
                      <div style={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        alignItems: 'center',
                        gap: '8px'
                      }}>
                        <span style={{ color: 'var(--sb-text-secondary)' }}>
                          Số tiền cần trả:
                        </span>
                        <strong style={{
                          color: 'var(--sb-primary-700)',
                          fontSize: '1rem'
                        }}>
                          {formatCurrency(option.payAmount)}
                        </strong>
                      </div>
                      <div style={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        alignItems: 'center',
                        gap: '8px'
                      }}>
                        <span style={{ color: 'var(--sb-text-muted)' }}>
                          Còn lại sau thanh toán:
                        </span>
                        <span style={{
                          fontWeight: 600,
                          color: 'var(--sb-text-primary)'
                        }}>
                          {formatCurrency(option.afterRemaining)}
                        </span>
                      </div>
                    </div>
                  </label>
                );
              })}
            </div>
          </div>
        )}

        {/* Chi tiết giá & Tóm tắt thanh toán */}
        <div className="card" style={{ padding: '24px', marginBottom: '24px' }}>
          <h3 style={{
            display: 'flex',
            alignItems: 'center',
            gap: '8px',
            marginBottom: '16px'
          }}>
            <CreditCard size={20} color="var(--sb-primary-700)" />
            Chi tiết thanh toán
          </h3>

          {[
            ['Tổng tiền thuê sân', totalAmount],
            ['Tiền cọc 20%', depositRequired],
            ['Đã thanh toán (thực tế)', actualPaidAmount],
            ['Còn phải thanh toán hiện tại', actualRemainingAmount]
          ].map(([label, amount]) => (
            <div
              key={label}
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                flexWrap: 'wrap',
                gap: '8px',
                padding: '12px 0',
                borderBottom: '1px solid var(--sb-border-subtle)'
              }}
            >
              <span style={{ color: 'var(--sb-text-secondary)' }}>{label}</span>
              <strong style={{ color: 'var(--sb-text-primary)' }}>
                {amount === null ? 'Chưa xác định' : formatCurrency(amount)}
              </strong>
            </div>
          ))}

          {canStartPayment && (
            <div style={{
              marginTop: '16px',
              padding: '16px',
              borderRadius: 'var(--sb-radius-md)',
              backgroundColor: 'var(--sb-primary-50)',
              border: '1px solid var(--sb-primary-100)',
              display: 'flex',
              flexDirection: 'column',
              gap: '10px'
            }}>
              <div style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                flexWrap: 'wrap',
                gap: '8px'
              }}>
                <span style={{ fontWeight: 700, color: 'var(--sb-primary-900)' }}>
                  Số tiền cần thanh toán lần này
                </span>
                <strong style={{
                  fontSize: '1.35rem',
                  fontWeight: 800,
                  color: 'var(--sb-primary-700)'
                }}>
                  {formatCurrency(amountDueNow)}
                </strong>
              </div>

              <div style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                flexWrap: 'wrap',
                gap: '8px',
                fontSize: '0.9rem'
              }}>
                <span style={{ color: 'var(--sb-text-secondary)' }}>
                  Số tiền còn lại dự kiến sau giao dịch
                </span>
                <strong style={{ color: 'var(--sb-text-primary)' }}>
                  {formatCurrency(projectedRemainingAfterPayment)}
                </strong>
              </div>
            </div>
          )}

          <div style={{
            display: 'flex',
            flexDirection: 'column',
            gap: '12px',
            marginTop: '20px'
          }}>
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => setRetry((previous) => previous + 1)}
              style={{ width: '100%' }}
            >
              <RefreshCw size={16} />
              Kiểm tra lại trạng thái đơn
            </button>

            <button
              type="button"
              className="btn btn-primary btn-lg"
              disabled
              style={{ width: '100%' }}
            >
              {paymentButtonText}
            </button>
          </div>

          <p style={{
            textAlign: 'center',
            color: 'var(--sb-text-muted)',
            fontSize: '0.825rem',
            marginTop: '12px',
            marginBottom: 0
          }}>
            Chức năng thực hiện giao dịch thanh toán chưa được tích hợp ở bước này.
          </p>
        </div>

        {/* Lưu ý */}
        <div className="card" style={{
          display: 'flex',
          alignItems: 'flex-start',
          gap: '12px',
          padding: '20px'
        }}>
          <ShieldCheck
            size={24}
            color="var(--sb-primary-600)"
            style={{ flexShrink: 0 }}
          />
          <div>
            <strong>Lưu ý về chính sách thanh toán</strong>
            <p style={{ fontSize: '0.85rem', marginTop: '6px', marginBottom: 0 }}>
              Thông tin đơn, thời hạn giữ chỗ và số tiền được lấy trực tiếp từ hệ thống.
              Việc lựa chọn hình thức thanh toán trên trang này chưa thực hiện giao dịch
              hay thay đổi trạng thái đơn đặt sân.
            </p>
          </div>
        </div>
      </div>
    </div>
  );
}

export default PaymentPage;

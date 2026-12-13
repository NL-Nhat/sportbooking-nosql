import { useEffect, useState } from 'react';
import { useParams, useSearchParams, Link } from 'react-router-dom';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { customerBookingService } from '../../services/customerBookingService.js';
import { customerPaymentService } from '../../services/customerPaymentService.js';
import { publicCourtService } from '../../services/publicCourtService.js';
import { StatusBadge } from '../../components/ui/StatusBadge.jsx';
import { formatCurrency, formatDate } from '../../utils/formatters.js';
import { ROUTES } from '../../constants/routes.js';
import {
  CheckCircle2,
  XCircle,
  Clock,
  AlertTriangle,
  Info,
  ArrowRight,
  RotateCcw,
  RefreshCw,
  ArrowLeft
} from 'lucide-react';

const PAYMENT_OPTION_LABELS = {
  DEPOSIT_20_PERCENT: 'Đặt cọc 20%',
  FULL_PAYMENT: 'Thanh toán 100%'
};

const PAYMENT_STATUS_LABELS = {
  UNPAID: 'Chưa thanh toán',
  DEPOSIT_PAID: 'Đã cọc 20%',
  PAID: 'Đã thanh toán đủ',
  REFUND_PENDING: 'Đang chờ hoàn tiền',
  PARTIALLY_REFUNDED: 'Hoàn tiền một phần',
  REFUNDED: 'Đã hoàn tiền',
  PAYMENT_FAILED: 'Thanh toán thất bại'
};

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

function selectPrimaryPayment(payments, booking) {
  if (!Array.isArray(payments) || payments.length === 0) {
    return null;
  }
  if (booking?.status === 'CONFIRMED' || booking?.status === 'COMPLETED') {
    const paidInitial = payments.find(
      (p) => p?.status === 'PAID' && (p.paymentType === 'DEPOSIT' || p.paymentType === 'FULL')
    );
    if (paidInitial) return paidInitial;
  }
  const pending = payments.find((p) => p?.status === 'PENDING');
  if (pending) return pending;

  const refundPending = payments.find((p) => p?.status === 'REFUND_PENDING');
  if (refundPending) return refundPending;

  return payments[0];
}

function resolveResultPresentation(booking, selectedPayment, payments) {
  const hasConfirmedPaid =
    selectedPayment?.status === 'PAID' ||
    payments.some(
      (p) => p?.status === 'PAID' && (p.paymentType === 'DEPOSIT' || p.paymentType === 'FULL')
    );

  if (
    selectedPayment?.status === 'REFUND_PENDING' ||
    booking.paymentStatus === 'REFUND_PENDING'
  ) {
    return {
      tone: 'warning',
      title: 'Giao dịch đang chờ đối soát hoặc hoàn tiền',
      description:
        selectedPayment?.failureReason ||
        'Giao dịch đã được ghi nhận nhưng đơn đặt sân không thể xác nhận do hết hạn giữ chỗ hoặc mất khung giờ. Hệ thống đang chờ đối soát và hoàn tiền.',
      isConfirmedSuccess: false
    };
  }

  if (booking.status === 'CANCELLED') {
    return {
      tone: 'danger',
      title: 'Đơn đặt sân đã bị hủy',
      description: booking.cancelReason
        ? `Đơn đặt sân đã bị hủy (${booking.cancelReason}).`
        : 'Đơn đặt sân này đã bị hủy và không thể thực hiện thanh toán.',
      isConfirmedSuccess: false
    };
  }

  if (
    booking.status === 'EXPIRED' ||
    (booking.status === 'PENDING_PAYMENT' &&
      booking.paymentStatus === 'UNPAID' &&
      booking.paymentIneligibleCode === 'HOLD_EXPIRED')
  ) {
    return {
      tone: 'danger',
      title: 'Đơn đặt sân đã hết hạn giữ chỗ',
      description:
        'Thời hạn giữ chỗ 1 giờ đã kết thúc trước khi giao dịch được xác nhận thành công. Vui lòng chọn lại khung giờ mới.',
      isConfirmedSuccess: false
    };
  }

  if (
    (booking.status === 'CONFIRMED' || booking.status === 'COMPLETED') &&
    (booking.paymentStatus === 'DEPOSIT_PAID' || booking.paymentStatus === 'PAID') &&
    hasConfirmedPaid
  ) {
    const isDepositPaid = booking.paymentStatus === 'DEPOSIT_PAID';
    return {
      tone: 'success',
      title: isDepositPaid
        ? 'Đặt cọc 20% & Xác nhận đặt sân thành công!'
        : 'Thanh toán 100% & Đặt sân thành công!',
      description: isDepositPaid
        ? 'Đơn đặt sân của bạn đã được xác nhận với khoản đặt cọc 20%. Vui lòng lưu mã booking để check-in và thanh toán phần còn lại theo quy định.'
        : 'Cảm ơn bạn! Đơn đặt sân đã được thanh toán đủ 100% và xác nhận thành công.',
      isConfirmedSuccess: true
    };
  }

  if (selectedPayment?.status === 'PENDING') {
    return {
      tone: 'warning',
      title: 'Đang chờ thanh toán',
      description:
        'Yêu cầu thanh toán đang ở trạng thái chờ thanh toán (PENDING) và chưa thực hiện thu tiền. Đơn đặt sân vẫn đang giữ chỗ chờ xác nhận từ cổng thanh toán.',
      isConfirmedSuccess: false
    };
  }

  if (
    selectedPayment?.status === 'FAILED' ||
    booking.paymentStatus === 'PAYMENT_FAILED'
  ) {
    return {
      tone: 'danger',
      title: 'Thanh toán thất bại',
      description:
        selectedPayment?.failureReason ||
        'Giao dịch thanh toán chưa hoàn tất hoặc đã thất bại. Bạn có thể quay lại trang thanh toán nếu đơn vẫn còn hạn giữ chỗ.',
      isConfirmedSuccess: false
    };
  }

  return {
    tone: 'info',
    title: 'Chưa có giao dịch thanh toán được xác nhận',
    description:
      'Chưa ghi nhận giao dịch thanh toán thành công cho đơn đặt sân này. Hệ thống chưa thu tiền và đơn chưa được xác nhận.',
    isConfirmedSuccess: false
  };
}

const TONE_STYLES = {
  success: {
    bg: 'var(--sb-success-bg)',
    color: 'var(--sb-success)',
    Icon: CheckCircle2
  },
  warning: {
    bg: 'var(--sb-warning-bg)',
    color: 'var(--sb-warning)',
    Icon: AlertTriangle
  },
  danger: {
    bg: 'var(--sb-danger-bg)',
    color: 'var(--sb-danger)',
    Icon: XCircle
  },
  info: {
    bg: 'var(--sb-info-bg)',
    color: 'var(--sb-info)',
    Icon: Info
  }
};

export function PaymentResultPage() {
  const { bookingId } = useParams();
  const [searchParams] = useSearchParams();
  const paymentIdParam = searchParams.get('paymentId')?.trim() || '';

  const {
    user,
    isAuthenticated,
    isCustomer,
    loading: authLoading
  } = useAuth();

  const [result, setResult] = useState(null);
  const [retry, setRetry] = useState(0);

  const requestKey = JSON.stringify([bookingId, paymentIdParam, user?.id, retry]);
  const loginUrl = `/login?redirect=${encodeURIComponent(
    `/payment-result/${bookingId}${paymentIdParam ? `?paymentId=${encodeURIComponent(paymentIdParam)}` : ''}`
  )}`;

  useEffect(() => {
    if (authLoading || !isAuthenticated || !isCustomer) {
      return;
    }

    let active = true;

    const loadPaymentResult = async () => {
      try {
        const [booking, payments] = await Promise.all([
          customerBookingService.getById(bookingId),
          customerPaymentService.getByBookingId(bookingId)
        ]);

        let selectedPayment = null;
        if (paymentIdParam) {
          const verifiedPayment = await customerPaymentService.getById(paymentIdParam);
          if (verifiedPayment.bookingId !== booking.bookingId) {
            throw new Error('Giao dịch thanh toán không thuộc đơn đặt sân này.');
          }
          selectedPayment = verifiedPayment;
        } else {
          selectedPayment = selectPrimaryPayment(payments, booking);
        }

        const court = await publicCourtService
          .getById(booking.courtId)
          .catch(() => null);

        if (active) {
          setResult({
            key: requestKey,
            booking,
            selectedPayment,
            payments,
            court,
            error: ''
          });
        }
      } catch (err) {
        if (active) {
          setResult({
            key: requestKey,
            booking: null,
            selectedPayment: null,
            payments: [],
            court: null,
            error: err.message || 'Không thể tải trạng thái giao dịch thanh toán.'
          });
        }
      }
    };

    loadPaymentResult();

    return () => {
      active = false;
    };
  }, [bookingId, paymentIdParam, requestKey, authLoading, isAuthenticated, isCustomer]);

  const currentResult = result?.key === requestKey ? result : null;
  const booking = currentResult?.booking;
  const selectedPayment = currentResult?.selectedPayment;
  const payments = currentResult?.payments ?? [];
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
        Đang kiểm tra kết quả giao dịch từ máy chủ...
      </div>
    );
  }

  if (error || !booking) {
    return (
      <div style={{ padding: '48px 0 80px' }}>
        <div className="container" style={{ maxWidth: '620px' }}>
          <div className="card" style={{ padding: '36px 28px', textAlign: 'center' }}>
            <div style={{
              width: '68px',
              height: '68px',
              borderRadius: '50%',
              backgroundColor: 'var(--sb-danger-bg)',
              color: 'var(--sb-danger)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              margin: '0 auto 18px'
            }}>
              <XCircle size={40} />
            </div>

            <h1 style={{ fontSize: '1.5rem', marginBottom: '10px' }}>
              Không thể xác minh trạng thái thanh toán
            </h1>
            <p style={{ color: 'var(--sb-text-secondary)', marginBottom: '24px' }}>
              {error || 'Không tìm thấy đơn đặt sân hoặc giao dịch thanh toán.'}
            </p>

            <div style={{ display: 'flex', gap: '12px', justifyContent: 'center', flexWrap: 'wrap' }}>
              <button
                type="button"
                className="btn btn-primary"
                onClick={() => setRetry((prev) => prev + 1)}
              >
                <RefreshCw size={16} />
                Thử lại
              </button>
              <Link to={ROUTES.HOME} className="btn btn-secondary">
                Về trang chủ
              </Link>
            </div>
          </div>
        </div>
      </div>
    );
  }

  const presentation = resolveResultPresentation(booking, selectedPayment, payments);
  const toneConfig = TONE_STYLES[presentation.tone] || TONE_STYLES.info;
  const StatusIcon = selectedPayment?.status === 'PENDING' ? Clock : toneConfig.Icon;

  const price = booking.priceDetails;
  const totalAmount = price?.totalAmount ?? price?.originalAmount;
  const paidAmount = price?.paidAmount;
  const remainingAmount = price?.remainingAmount;
  const resolvedOption = selectedPayment?.paymentOption || booking.paymentOption;

  return (
    <div style={{ padding: '40px 0 80px' }}>
      <div className="container" style={{ maxWidth: '680px' }}>
        <Link
          to={`/payment/${encodeURIComponent(bookingId)}`}
          style={{
            display: 'inline-flex',
            alignItems: 'center',
            gap: '8px',
            marginBottom: '18px',
            color: 'var(--sb-text-secondary)',
            fontWeight: 600,
            fontSize: '0.9rem'
          }}
        >
          <ArrowLeft size={16} />
          Quay lại trang thanh toán
        </Link>

        <div className="card" style={{ padding: '36px 28px', textAlign: 'center' }}>
          <div style={{
            width: '72px',
            height: '72px',
            borderRadius: '50%',
            backgroundColor: toneConfig.bg,
            color: toneConfig.color,
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            margin: '0 auto 20px'
          }}>
            <StatusIcon size={42} />
          </div>

          <h1 style={{ fontSize: '1.6rem', marginBottom: '10px' }}>
            {presentation.title}
          </h1>

          <p style={{
            color: 'var(--sb-text-secondary)',
            fontSize: '0.95rem',
            marginBottom: '24px',
            lineHeight: 1.6
          }}>
            {presentation.description}
          </p>
          {selectedPayment?.provider === 'DEMO' && (
            <div style={{
              padding: '12px',
              marginBottom: '20px',
              backgroundColor: 'var(--sb-info-bg)',
              borderRadius: '8px',
              fontSize: '0.875rem'
            }}>
              <strong>Thanh toán mô phỏng (DEMO)</strong>
              <p style={{ margin: '6px 0 0' }}>
                Giao dịch phục vụ đồ án, không phát sinh
                thanh toán tiền thật.
              </p>
            </div>
          )}

          {/* Thông tin chi tiết đơn & giao dịch */}
          <div style={{
            backgroundColor: 'var(--sb-background)',
            border: '1px solid var(--sb-border)',
            borderRadius: 'var(--sb-radius-md)',
            padding: '20px',
            textAlign: 'left',
            display: 'flex',
            flexDirection: 'column',
            gap: '12px',
            fontSize: '0.9rem',
            marginBottom: '24px'
          }}>
            <div style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              flexWrap: 'wrap',
              gap: '8px'
            }}>
              <span style={{ color: 'var(--sb-text-muted)' }}>Mã đơn đặt sân:</span>
              <div style={{ display: 'inline-flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                <strong style={{ fontFamily: 'var(--sb-font-mono)', color: 'var(--sb-primary-800)' }}>
                  {booking.bookingCode}
                </strong>
                <StatusBadge status={booking.status} />
              </div>
            </div>

            <div style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              flexWrap: 'wrap',
              gap: '8px'
            }}>
              <span style={{ color: 'var(--sb-text-muted)' }}>Mã giao dịch (Payment ID):</span>
              <div style={{ display: 'inline-flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                <strong style={{ fontFamily: 'var(--sb-font-mono)', wordBreak: 'break-all' }}>
                  {selectedPayment?.paymentId || 'Chưa có'}
                </strong>
                {selectedPayment?.status && (
                  <StatusBadge
                    status={selectedPayment.status}
                    customLabel={selectedPayment.status === 'PENDING' ? 'Chờ thanh toán' : undefined}
                  />
                )}
              </div>
            </div>

            {selectedPayment?.transactionCode && (
              <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '8px' }}>
                <span style={{ color: 'var(--sb-text-muted)' }}>Mã tham chiếu cổng thanh toán:</span>
                <strong>{selectedPayment.transactionCode}</strong>
              </div>
            )}

            <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '8px' }}>
              <span style={{ color: 'var(--sb-text-muted)' }}>Hình thức thanh toán:</span>
              <strong>{PAYMENT_OPTION_LABELS[resolvedOption] || resolvedOption || 'Chưa xác định'}</strong>
            </div>

            <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '8px' }}>
              <span style={{ color: 'var(--sb-text-muted)' }}>Trạng thái thanh toán của đơn:</span>
              <strong>{PAYMENT_STATUS_LABELS[booking.paymentStatus] || booking.paymentStatus}</strong>
            </div>

            <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '8px' }}>
              <span style={{ color: 'var(--sb-text-muted)' }}>Sân thi đấu:</span>
              <strong>{court?.name || booking.courtId}</strong>
            </div>

            <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '8px' }}>
              <span style={{ color: 'var(--sb-text-muted)' }}>Cơ sở:</span>
              <strong>{court?.facility?.name || 'Đang cập nhật'}</strong>
            </div>

            <div style={{ borderTop: '1px solid var(--sb-border)', paddingTop: '10px' }}>
              <div style={{ color: 'var(--sb-text-muted)', marginBottom: '8px' }}>
                Danh sách khung giờ ({booking.totalDurationMinutes ?? 0} phút):
              </div>
              <div style={{ display: 'flex', flexDirection: 'column', gap: '6px' }}>
                {(booking.items || []).map((item, idx) => (
                  <div
                    key={`${item.startAt}-${idx}`}
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      flexWrap: 'wrap',
                      gap: '8px',
                      padding: '8px 10px',
                      borderRadius: 'var(--sb-radius-sm)',
                      backgroundColor: 'var(--sb-surface)',
                      border: '1px solid var(--sb-border-subtle)'
                    }}
                  >
                    <span>
                      <strong>{formatVietnamTime(item.startAt)} - {formatVietnamTime(item.endAt)}</strong>
                      {' · '}
                      <span style={{ color: 'var(--sb-text-muted)', fontSize: '0.84rem' }}>
                        {formatDate(item.bookingDate)}
                      </span>
                    </span>
                    <strong>{item.amount == null ? 'Chưa xác định' : formatCurrency(item.amount)}</strong>
                  </div>
                ))}
              </div>
            </div>

            <div style={{
              borderTop: '1px solid var(--sb-border)',
              paddingTop: '12px',
              display: 'flex',
              flexDirection: 'column',
              gap: '8px'
            }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '8px' }}>
                <span style={{ color: 'var(--sb-text-secondary)' }}>Tổng tiền đơn đặt sân:</span>
                <strong>{totalAmount == null ? 'Chưa xác định' : formatCurrency(totalAmount)}</strong>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '8px' }}>
                <span style={{ color: 'var(--sb-text-secondary)' }}>Số tiền đã thanh toán thực tế:</span>
                <strong style={{ color: 'var(--sb-success)' }}>
                  {paidAmount == null ? 'Chưa xác định' : formatCurrency(paidAmount)}
                </strong>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '8px', fontWeight: 700 }}>
                <span>Số tiền còn lại thực tế:</span>
                <span style={{ color: 'var(--sb-primary-700)', fontSize: '1.05rem' }}>
                  {remainingAmount == null ? 'Chưa xác định' : formatCurrency(remainingAmount)}
                </span>
              </div>
            </div>
          </div>

          <div style={{ display: 'flex', gap: '12px', justifyContent: 'center', flexWrap: 'wrap' }}>
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => setRetry((prev) => prev + 1)}
            >
              <RefreshCw size={16} />
              Tải lại trạng thái
            </button>

            {presentation.isConfirmedSuccess ? (
              <>
                <Link to={`/account/bookings/${encodeURIComponent(bookingId)}`} className="btn btn-primary">
                  Xem chi tiết đơn <ArrowRight size={16} />
                </Link>
                <Link to={ROUTES.HOME} className="btn btn-secondary">
                  Về trang chủ
                </Link>
              </>
            ) : (
              <>
                <Link to={`/payment/${encodeURIComponent(bookingId)}`} className="btn btn-primary">
                  <RotateCcw size={16} /> Về trang thanh toán
                </Link>
                <Link to={ROUTES.ACCOUNT} className="btn btn-secondary">
                  Tài khoản của tôi
                </Link>
              </>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}

export default PaymentResultPage;

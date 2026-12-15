import { useEffect, useRef, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { useToast } from '../../contexts/ToastContext.jsx';
import { customerBookingService } from '../../services/customerBookingService.js';
import {
  customerPaymentService,
  readPaymentAttempt,
  savePaymentAttempt,
  clearPaymentAttempt
} from '../../services/customerPaymentService.js';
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
  Wallet,
  ReceiptText,
  Info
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

const PAYMENT_METHOD_LABELS = {
  ONLINE: 'Trực tuyến',
  BANK_TRANSFER: 'Chuyển khoản',
  CASH: 'Tiền mặt'
};

const PAYMENT_OPTION_LABELS = {
  DEPOSIT_20_PERCENT: 'Đặt cọc 20%',
  FULL_PAYMENT: 'Thanh toán 100%'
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
  const { showToast } = useToast();

  const [result, setResult] = useState(null);
  const [retry, setRetry] = useState(0);
  const [nowPerf, setNowPerf] = useState(() => performance.now());
  const [selectedOptionState, setSelectedOptionState] = useState(null);
  const [submitting, setSubmitting] = useState(false);
  const [submitErrorState, setSubmitErrorState] = useState(null);
  const [attemptRevision, setAttemptRevision] = useState(0);
  const submittingRef = useRef(false);

  const requestKey = JSON.stringify([bookingId, user?.id, retry]);
  const selectionScope = user?.id && bookingId ? `${user.id}:${bookingId}` : '';
  const loginUrl = `/login?redirect=${encodeURIComponent(`/payment/${bookingId}`)}`;

  // Lấy booking và danh sách payment thật từ Backend; ghi nhận mốc thời gian ngay khi có booking
  useEffect(() => {
    if (authLoading || !isAuthenticated || !isCustomer) {
      return;
    }

    let active = true;

    const loadBookingAndPayments = async () => {
      try {
        const bookingPromise = customerBookingService.getById(bookingId).then((data) => ({
          booking: data,
          receivedAtPerf: performance.now()
        }));
        const paymentsPromise = customerPaymentService
          .getByBookingId(bookingId)
          .then((list) => ({ list, error: '' }))
          .catch((err) => ({
            list: [],
            error: err.message || 'Không thể tải danh sách giao dịch thanh toán.'
          }));

        const [{ booking, receivedAtPerf }, paymentsResult] = await Promise.all([
          bookingPromise,
          paymentsPromise
        ]);

        const court = await publicCourtService
          .getById(booking.courtId)
          .catch(() => null);

        if (active) {
          const pending = paymentsResult.list.find((p) => p?.status === 'PENDING');
          const savedAttempt = readPaymentAttempt(selectionScope);
          if (pending && savedAttempt?.request?.paymentOption === pending.paymentOption) {
            clearPaymentAttempt(selectionScope);
            setAttemptRevision((prev) => prev + 1);
          }

          setNowPerf(performance.now());
          setResult({
            key: requestKey,
            booking,
            court,
            payments: paymentsResult.list,
            paymentsError: paymentsResult.error,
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
            payments: [],
            paymentsError: '',
            receivedAtPerf: performance.now(),
            error: err.message || 'Không thể tải thông tin đơn đặt sân.'
          });
        }
      }
    };

    loadBookingAndPayments();

    return () => {
      active = false;
    };
  }, [bookingId, requestKey, selectionScope, authLoading, isAuthenticated, isCustomer]);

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
  const payments = currentResult?.payments ?? [];
  const paymentsError = currentResult?.paymentsError || '';
  const error = currentResult?.error || '';
  const submitError = submitErrorState?.scope === selectionScope ? submitErrorState.message : '';

  const savedAttempt = selectionScope
    ? readPaymentAttempt(`${selectionScope}` + (attemptRevision >= 0 ? '' : ''))
    : null;
  const hasLockedAttempt =
    Boolean(savedAttempt?.idempotencyKey) &&
    VALID_PAYMENT_OPTIONS.includes(savedAttempt?.request?.paymentOption);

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

  // Tính thời hạn giữ chỗ dựa theo serverTime và holdExpiresAt (tính cả thời gian tải thông tin sân)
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

  const pendingPayment = payments.find((p) => p?.status === 'PENDING') || null;
  const hasPendingPayment = Boolean(pendingPayment);

  const scopedOption =
    selectedOptionState?.scope === selectionScope &&
    VALID_PAYMENT_OPTIONS.includes(selectedOptionState.value)
      ? selectedOptionState.value
      : null;

  const paymentOption = hasLockedAttempt
    ? savedAttempt.request.paymentOption
    : scopedOption || resolveDefaultPaymentOption(booking);

  const canCreatePaymentRequest =
  canStartPayment &&
  !hasPendingPayment &&
  !paymentsError;

  const demoEnabled =
    import.meta.env.DEV &&
    import.meta.env.VITE_PAYMENT_DEMO_ENABLED === 'true';

  const canSimulatePayment =
    demoEnabled &&
    canStartPayment &&
    hasPendingPayment &&
    !paymentsError &&
    pendingPayment.method === 'ONLINE' &&
    ['DEPOSIT', 'FULL'].includes(pendingPayment.paymentType) &&
    (!pendingPayment.provider || pendingPayment.provider === 'DEMO') &&
    !pendingPayment.transactionCode;

  const handlePaymentOptionChange = (option) => {
    if (
      !canStartPayment ||
      hasPendingPayment ||
      hasLockedAttempt ||
      submitting ||
      !VALID_PAYMENT_OPTIONS.includes(option)
    ) {
      return;
    }
    setSubmitErrorState(null);
    setSelectedOptionState({
      scope: selectionScope,
      value: option
    });
  };

  const handleRefreshStatus = () => {
    setSubmitErrorState(null);
    setRetry((previous) => previous + 1);
  };

  const handleCreatePayment = async () => {
    if (
      submittingRef.current ||
      authLoading ||
      !isAuthenticated ||
      !isCustomer ||
      !canCreatePaymentRequest
    ) {
      return;
    }

    const currentElapsedMs = Math.max(0, performance.now() - currentResult.receivedAtPerf);
    const currentRemainingMs = hasValidTimer
      ? Math.max(0, expiresAtMs - (serverTimeMs + currentElapsedMs))
      : 0;
    if (currentRemainingMs <= 0) {
      showToast('Thời hạn giữ chỗ đã hết. Đang tải lại trạng thái đơn.', 'warning');
      setRetry((previous) => previous + 1);
      return;
    }

    submittingRef.current = true;
    setSubmitting(true);
    setSubmitErrorState(null);

    let attempt = readPaymentAttempt(selectionScope);
    const hasValidSavedAttempt =
      Boolean(attempt?.idempotencyKey) &&
      VALID_PAYMENT_OPTIONS.includes(attempt?.request?.paymentOption);

    if (!hasValidSavedAttempt) {
      attempt = {
        idempotencyKey: crypto.randomUUID(),
        request: { paymentOption }
      };
      try {
        savePaymentAttempt(selectionScope, attempt);
        setAttemptRevision((prev) => prev + 1);
      } catch {
        submittingRef.current = false;
        setSubmitting(false);
        showToast('Không thể lưu thông tin yêu cầu thanh toán trong trình duyệt.', 'error');
        return;
      }
    }

    try {
      await customerPaymentService.createPayment(
        bookingId,
        attempt.request,
        attempt.idempotencyKey
      );

      clearPaymentAttempt(selectionScope);
      setAttemptRevision((prev) => prev + 1);
      showToast(
        'Đã tạo yêu cầu thanh toán. Vui lòng tiếp tục xác nhận giao dịch.',
        'info'
      );
      setRetry((previous) => previous + 1);
    } catch (err) {
      const code = err?.errorCode;
      const message = err?.message || 'Không thể tạo yêu cầu thanh toán.';

      const isDeterministicClientRejection =
        typeof err?.status === 'number' &&
        err.status >= 400 &&
        err.status < 500 &&
        code !== 'UNCERTAIN_PAYMENT_RESULT' &&
        code !== 'INVALID_RESPONSE_FORMAT';
      const isUncertainResult = !isDeterministicClientRejection;

      if (isUncertainResult) {
        const retryMsg =
          `${message} Hệ thống đã giữ nguyên mã Idempotency-Key; vui lòng nhấn lại nút tạo yêu cầu để kiểm tra an toàn.`;
        setSubmitErrorState({ scope: selectionScope, message: retryMsg });
        showToast(message, 'warning');
      } else {
        clearPaymentAttempt(selectionScope);
        setAttemptRevision((prev) => prev + 1);
        setSubmitErrorState({ scope: selectionScope, message });
        showToast(message, 'error');

        if (
          code === 'PAYMENT_ALREADY_PENDING' ||
          code === 'HOLD_EXPIRED' ||
          code === 'BOOKING_SLOTS_NOT_AVAILABLE' ||
          code === 'BOOKING_ALREADY_CONFIRMED' ||
          code === 'BOOKING_CANCELLED' ||
          code === 'BOOKING_EXPIRED' ||
          code === 'BOOKING_COMPLETED' ||
          code === 'INITIAL_PAYMENT_ALREADY_PAID' ||
          code === 'PAYMENT_STATUS_NOT_ELIGIBLE'
        ) {
          setRetry((previous) => previous + 1);
        }
      }
    } finally {
      submittingRef.current = false;
      setSubmitting(false);
    }
  };


  const handleSimulatePayment = async () => {
    if (
      submittingRef.current ||
      !isAuthenticated ||
      !isCustomer ||
      !canSimulatePayment
    ) {
      return;
    }

    submittingRef.current = true;
    setSubmitting(true);
    setSubmitErrorState(null);

    try {
      await customerPaymentService.simulatePayment(
        pendingPayment.paymentId,
        bookingId
      );

      showToast(
        'Thanh toán mô phỏng thành công!',
        'success'
      );

      setRetry((previous) => previous + 1);

    } catch (err) {
      const message =
        err?.message || 'Không thể xác nhận thanh toán mô phỏng.';

      setSubmitErrorState({
        scope: selectionScope,
        message
      });

      showToast(message, 'error');

      // Tai lai du lieu de kiem tra giao dich
      setRetry((previous) => previous + 1);

    } finally {
      submittingRef.current = false;
      setSubmitting(false);
    }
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

  let paymentButtonText = 'Không thể tạo yêu cầu thanh toán';
  if (submitting) {
    paymentButtonText = 'Đang tạo yêu cầu thanh toán...';
  } else if (hasPendingPayment) {
    paymentButtonText = 'Đã có yêu cầu thanh toán đang chờ thanh toán';
  } else if (canStartPayment) {
    paymentButtonText = paymentOption === 'DEPOSIT_20_PERCENT'
      ? `Tạo yêu cầu thanh toán (Cọc ${formatCurrency(depositRequired)})`
      : `Tạo yêu cầu thanh toán (${formatCurrency(totalAmount)})`;
  }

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
  const targetPaymentId = pendingPayment?.paymentId || payments[0]?.paymentId || '';
  const paymentResultUrl = `/payment-result/${encodeURIComponent(booking.bookingId)}${
    targetPaymentId ? `?paymentId=${encodeURIComponent(targetPaymentId)}` : ''
  }`;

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

        {/* Giao dịch thanh toán hiện có của đơn */}
        {(paymentsError || payments.length > 0) && (
          <div className="card" style={{ padding: '24px', marginBottom: '24px' }}>
            <h3 style={{
              display: 'flex',
              alignItems: 'center',
              gap: '8px',
              marginBottom: '14px'
            }}>
              <ReceiptText size={20} color="var(--sb-primary-700)" />
              Yêu cầu & giao dịch thanh toán hiện có
            </h3>

            {paymentsError && (
              <div style={{
                padding: '12px 14px',
                borderRadius: 'var(--sb-radius-sm)',
                backgroundColor: 'var(--sb-danger-bg)',
                color: '#991B1B',
                fontSize: '0.875rem',
                marginBottom: payments.length > 0 ? '14px' : 0
              }}>
                {paymentsError} Vui lòng nhấn kiểm tra lại trạng thái đơn trước khi tạo yêu cầu mới.
              </div>
            )}

            {hasPendingPayment && (
              <div style={{
                padding: '14px 16px',
                borderRadius: 'var(--sb-radius-md)',
                backgroundColor: 'var(--sb-info-bg)',
                border: '1px solid var(--sb-info)',
                color: '#1E3A5F',
                fontSize: '0.875rem',
                marginBottom: '16px',
                display: 'flex',
                alignItems: 'flex-start',
                gap: '10px'
              }}>
                <Info size={18} style={{ flexShrink: 0, marginTop: '2px' }} />
                <div>
                  <strong>Đơn đặt sân đã có yêu cầu thanh toán đang chờ thanh toán (PENDING).</strong>
                  <div style={{ marginTop: '4px', lineHeight: 1.5 }}>
                    {demoEnabled
                        ? 'Vui lòng nhấn nút Thanh toán mô phỏng để hoàn tất đặt sân. Không phát sinh giao dịch tiền thật.'
                        : 'Yêu cầu đang chờ xác nhận thanh toán. Bạn không thể tạo thêm yêu cầu mới khi giao dịch này đang chờ xử lý.'}
                  </div>
                </div>
              </div>
            )}

            <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
              {payments.map((payment) => (
                <div
                  key={payment.paymentId}
                  style={{
                    padding: '14px 16px',
                    borderRadius: 'var(--sb-radius-md)',
                    backgroundColor: 'var(--sb-background)',
                    border: '1px solid var(--sb-border)',
                    display: 'flex',
                    flexDirection: 'column',
                    gap: '8px'
                  }}
                >
                  <div style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    flexWrap: 'wrap',
                    gap: '8px'
                  }}>
                    <div>
                      <span style={{ fontSize: '0.8rem', color: 'var(--sb-text-muted)' }}>
                        Mã yêu cầu:{' '}
                      </span>
                      <strong style={{
                        fontFamily: 'var(--sb-font-mono)',
                        fontSize: '0.875rem',
                        wordBreak: 'break-all'
                      }}>
                        {payment.paymentId}
                      </strong>
                    </div>
                    <StatusBadge
                      status={payment.status}
                      customLabel={payment.status === 'PENDING' ? 'Chờ thanh toán' : undefined}
                    />
                  </div>

                  <div style={{
                    display: 'grid',
                    gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))',
                    gap: '8px',
                    fontSize: '0.85rem'
                  }}>
                    <div>
                      <span style={{ color: 'var(--sb-text-muted)' }}>Hình thức: </span>
                      <strong>
                        {PAYMENT_OPTION_LABELS[payment.paymentOption] || payment.paymentType}
                      </strong>
                    </div>
                    <div>
                      <span style={{ color: 'var(--sb-text-muted)' }}>Phương thức: </span>
                      <strong>
                        {payment.provider === 'DEMO'
                          ? 'Thanh toán mô phỏng'
                          : PAYMENT_METHOD_LABELS[payment.method] || payment.method}
                      </strong>
                    </div>
                    <div>
                      <span style={{ color: 'var(--sb-text-muted)' }}>Số tiền: </span>
                      <strong style={{ color: 'var(--sb-primary-700)' }}>
                        {formatCurrency(payment.amount)}
                      </strong>
                    </div>
                    <div>
                      <span style={{ color: 'var(--sb-text-muted)' }}>Mã giao dịch: </span>
                      <strong>
                        {payment.transactionCode || 'Chưa xác nhận giao dịch'}
                      </strong>
                    </div>
                    <div>
                      <span style={{ color: 'var(--sb-text-muted)' }}>Thời điểm tạo: </span>
                      <span>{formatVietnamTime(payment.createdAt, true)}</span>
                    </div>
                    {payment.projectedRemainingAmount !== null &&
                      payment.projectedRemainingAmount !== undefined && (
                        <div>
                          <span style={{ color: 'var(--sb-text-muted)' }}>Còn lại dự kiến: </span>
                          <strong>{formatCurrency(payment.projectedRemainingAmount)}</strong>
                        </div>
                      )}
                  </div>

                  {payment.failureReason && (
                    <div style={{
                      fontSize: '0.825rem',
                      color: '#991B1B',
                      backgroundColor: 'var(--sb-danger-bg)',
                      padding: '8px 10px',
                      borderRadius: 'var(--sb-radius-sm)'
                    }}>
                      Ghi chú: {payment.failureReason}
                    </div>
                  )}
                </div>
              ))}
            </div>
          </div>
        )}

        {/* Lựa chọn hình thức thanh toán (chỉ hiển thị khi đủ điều kiện và chưa có Payment PENDING) */}
        {canStartPayment && !hasPendingPayment && (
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

            {hasLockedAttempt && (
              <div style={{
                padding: '12px 14px',
                borderRadius: 'var(--sb-radius-sm)',
                backgroundColor: 'var(--sb-warning-bg)',
                border: '1px solid var(--sb-accent-500)',
                color: '#92400E',
                fontSize: '0.85rem',
                marginBottom: '14px'
              }}>
                Đang có một yêu cầu thanh toán chưa xác minh được kết quả trước đó. Hệ thống giữ
                nguyên lựa chọn và mã Idempotency-Key cũ để gửi lại an toàn.
              </div>
            )}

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
                const isLockedOut = hasLockedAttempt || submitting;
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
                      cursor: isLockedOut ? 'not-allowed' : 'pointer',
                      opacity: isLockedOut && !isSelected ? 0.65 : 1,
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
                        disabled={isLockedOut}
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
            ['Đã thanh toán theo hệ thống', actualPaidAmount],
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

          {canStartPayment && !hasPendingPayment && (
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

          {submitError && (
            <div style={{
              marginTop: '16px',
              padding: '12px 14px',
              borderRadius: 'var(--sb-radius-sm)',
              backgroundColor: 'var(--sb-danger-bg)',
              border: '1px solid var(--sb-danger)',
              color: '#991B1B',
              fontSize: '0.875rem',
              lineHeight: 1.5
            }}>
              {submitError}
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
              onClick={handleRefreshStatus}
              disabled={submitting}
              style={{ width: '100%' }}
            >
              <RefreshCw size={16} />
              Kiểm tra lại trạng thái đơn
            </button>

            <Link
              to={paymentResultUrl}
              className="btn btn-outline-primary"
              style={{ width: '100%' }}
            >
              <ReceiptText size={16} />
              Xem trạng thái giao dịch
            </Link>

            {demoEnabled && hasPendingPayment && canStartPayment && (
            <button
              type="button"
              className="btn btn-primary btn-lg"
              onClick={handleSimulatePayment}
              disabled={!canSimulatePayment || submitting}
              style={{ width: '100%' }}
            >
              <CreditCard size={18} />

              {submitting
                ? 'Đang xử lý thanh toán...'
                : `Thanh toán mô phỏng (${formatCurrency(pendingPayment.amount)})`}
            </button>
          )}

            {!hasPendingPayment && (
              <button
                type="button"
                className="btn btn-primary btn-lg"
                onClick={handleCreatePayment}
                disabled={!canCreatePaymentRequest || submitting}
                style={{ width: '100%' }}
              >
                {paymentButtonText}
              </button>
            )}
          </div>

          <p style={{
            textAlign: 'center',
            color: 'var(--sb-text-muted)',
            fontSize: '0.825rem',
            marginTop: '12px',
            marginBottom: 0
          }}>
            {demoEnabled
              ? 'Thanh toán mô phỏng phục vụ đồ án, không phát sinh giao dịch tiền thật.'
              : 'Yêu cầu thanh toán cần được máy chủ xác nhận trước khi hoàn tất đặt sân.'}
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
              Thông tin đơn, thời hạn giữ chỗ và số tiền được kiểm tra trực tiếp bởi máy chủ.
              Đơn đặt sân chỉ được xác nhận khi máy chủ xử lý giao dịch thành công.
            </p>
          </div>
        </div>
      </div>
    </div>
  );
}

export default PaymentPage;

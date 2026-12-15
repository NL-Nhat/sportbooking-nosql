
import { useEffect, useState, useRef } from 'react';
import { Modal } from '../../components/ui/Modal.jsx';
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
  const [remainingModal, setRemainingModal] = useState(null);
const [submittingRemaining, setSubmittingRemaining] = useState(false);
const [paymentNotice, setPaymentNotice] = useState(null);
const [cancelModal, setCancelModal] = useState(null);
const [cancelReason, setCancelReason] = useState('');
const [submittingCancel, setSubmittingCancel] = useState(false);

const [clock, setClock] = useState(() => performance.now());

useEffect(() => {
  const timer = setInterval(() => {
    setClock(performance.now());
  }, 1000);

  return () => clearInterval(timer);
}, []);

const remainingLock = useRef(false);

const paymentScope = JSON.stringify([user?.id, id]);

const demoEnabled =
  import.meta.env.DEV &&
  import.meta.env.VITE_PAYMENT_DEMO_ENABLED === 'true';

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
        const receivedAt = performance.now();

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
              receivedAt,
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

// Kiem tra da co giao dich dat coc DEMO hop le
const hasDemoDeposit = payments.some(payment =>
  payment.paymentType === 'DEPOSIT' &&
  payment.status === 'PAID' &&
  payment.provider === 'DEMO' &&
  payment.currency === 'VND' &&
  payment.amount != null &&
  Number(payment.amount) === Number(price?.depositRequired)
);

const hasBlockingPayment = payments.some(payment =>
  payment.status === 'PENDING' ||
  payment.status === 'REFUND_PENDING' ||
  (
    payment.paymentType === 'REMAINING' &&
    payment.status === 'PAID'
  )
);

const canSimulateRemaining =
  canPayRemaining &&
  booking.paymentOption === 'DEPOSIT_20_PERCENT' &&
  demoEnabled &&
  hasDemoDeposit &&
  !hasBlockingPayment &&
  !paymentsError;

// Tinh thoi gian hien tai dua tren gio Backend
const serverNow =
  Date.parse(booking.serverTime) +
  Math.max(0, clock - currentResult.receivedAt);

const deadline = Date.parse(
  booking.cancellationDeadline
);

const isWithinCancellationWindow =
  Number.isFinite(serverNow) &&
  Number.isFinite(deadline) &&
  serverNow <= deadline;

// Kiem tra cac khung gio chua bat dau
const hasNotStarted =
  items.length > 0 &&
  items.every(item =>
    Date.parse(item.startAt) > serverNow
  );

// Kiem tra trang thai booking
const isCancellableState =
  booking.status === 'CONFIRMED' &&
  ['DEPOSIT_PAID', 'PAID'].includes(
    booking.paymentStatus
  );

// Kiem tra lich su thanh toan DEMO
const paidPayments = payments.filter(
  payment => payment.status !== 'FAILED'
);

const allPaymentsAreDemo =
  paidPayments.length > 0 &&
  paidPayments.every(payment =>
    payment.status === 'PAID' &&
    payment.provider === 'DEMO' &&
    payment.currency === 'VND' &&
    ['DEPOSIT', 'FULL', 'REMAINING']
      .includes(payment.paymentType) &&
    Number.isFinite(Number(payment.amount)) &&
    Number(payment.amount) > 0
  );

const verifiedPaidAmount = paidPayments.reduce(
  (total, payment) => total + Number(payment.amount),
  0
);

const canCancelBooking =
  demoEnabled &&
  isCancellableState &&
  isWithinCancellationWindow &&
  hasNotStarted &&
  allPaymentsAreDemo &&
  !paymentsError &&
  price?.currency === 'VND' &&
  Number(price?.paidAmount) > 0 &&
  verifiedPaidAmount === Number(price?.paidAmount);

const isMutating =
  submittingRemaining || submittingCancel;

// Tong so tien da duoc hoan
const refundedAmount = payments
  .filter(payment =>
    payment.paymentType === 'REFUND' &&
    payment.status === 'REFUNDED'
  )
  .reduce(
    (total, payment) =>
      total + Number(payment.amount),
    0
  );


// Xu ly huy don va hoan tien DEMO
const handleCancelBooking = async () => {
  if (
    remainingLock.current ||
    !canCancelBooking ||
    cancelModal !== paymentScope
  ) {
    return;
  }

  // Kiem tra thoi han mot lan nua truoc khi gui
  const effectiveNow =
    Date.parse(booking.serverTime) +
    Math.max(
      0,
      performance.now() - currentResult.receivedAt
    );

  if (
    effectiveNow > deadline ||
    items.some(item =>
      Date.parse(item.startAt) <= effectiveNow
    )
  ) {
    setCancelModal(null);

    setPaymentNotice({
      scope: paymentScope,
      type: 'error',
      message: 'Đơn đã hết thời hạn được phép hủy.'
    });

    return;
  }

  const reason = cancelReason.trim();

  if (!reason || reason.length > 500) {
    return;
  }

  // Dung chung khoa voi chuc nang thanh toan
  remainingLock.current = true;

  setSubmittingCancel(true);
  setCancelModal(null);
  setPaymentNotice(null);

  try {
    const result =
      await customerBookingService.cancelBooking(
        booking.bookingId,
        reason
      );

    setPaymentNotice({
      scope: paymentScope,
      type: 'success',
      message:
        `Hủy đơn thành công. Hoàn tiền mô phỏng ${displayAmount(result.refundAmount)}.`
    });

    setCancelReason('');

  } catch (err) {
    setPaymentNotice({
      scope: paymentScope,
      type: 'error',
      message:
        (err.message || 'Không thể xác nhận kết quả hủy đơn.') +
        ' Hệ thống sẽ tải lại trạng thái đơn.'
    });

  } finally {
    setRetry(prev => prev + 1);

    remainingLock.current = false;
    setSubmittingCancel(false);
  }
};

// Xu ly thanh toan phan con lai
const handlePayRemaining = async () => {
  if (
    remainingLock.current ||
    !canSimulateRemaining ||
    remainingModal !== paymentScope
  ) {
    return;
  }

  remainingLock.current = true;

  setSubmittingRemaining(true);
  setRemainingModal(null);
  setPaymentNotice(null);

  try {
    const payment =
      await customerPaymentService.payRemaining(
        booking.bookingId
      );

    setPaymentNotice({
      scope: paymentScope,
      type: 'success',
      message:
        `Thanh toán mô phỏng thành công ${displayAmount(payment.amount)}.`
    });

  } catch (err) {
    setPaymentNotice({
      scope: paymentScope,
      type: 'error',
      message:
        (err.message || 'Chưa xác nhận được giao dịch.') +
        ' Hệ thống sẽ tải lại trạng thái đơn.'
    });

  } finally {
    // Lay lai du lieu that tu Backend
    setRetry(prev => prev + 1);

    remainingLock.current = false;
    setSubmittingRemaining(false);
  }
};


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

      {paymentNotice?.scope === paymentScope && (
        <div
          role={paymentNotice.type === 'error' ? 'alert' : 'status'}
          className="card"
          style={{
            padding: '16px',
            marginBottom: '20px',
            color: paymentNotice.type === 'success'
              ? 'var(--sb-success)'
              : 'var(--sb-danger)'
          }}
        >
          {paymentNotice.message}
        </div>
      )}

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

{booking.status === 'EXPIRED' && (
  <div
    role="status"
    style={{
      marginTop: '20px',
      padding: '16px',
      borderRadius: '8px',
      backgroundColor: 'var(--sb-danger-bg)',
      color: 'var(--sb-danger)',
      border: '1px solid var(--sb-border)'
    }}
  >
    <strong>Đơn đặt sân đã hết hạn giữ chỗ</strong>

    <p style={{ marginTop: '8px' }}>
      Bạn chưa hoàn tất thanh toán trong thời hạn
      giữ chỗ. Các khung giờ đã được giải phóng.
    </p>

    <Link
      to="/"
      className="btn btn-primary"
      style={{ marginTop: '12px' }}
    >
      Đặt sân mới
    </Link>
  </div>
)}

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

                ...(booking.status === 'CANCELLED'
                  ? [
                      [
                        'Đã hoàn tiền',
                        paymentsError ? null : refundedAmount
                      ]
                    ]
                  : [
                      ['Số tiền còn lại', price?.remainingAmount]
                    ])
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

              
                {canSimulateRemaining && (
                  <button
                    className="btn btn-primary"
                    disabled={isMutating}
                    onClick={() => setRemainingModal(paymentScope)}
                  >
                    <CreditCard size={16} />

                    {submittingRemaining
                      ? 'Đang xử lý thanh toán...'
                      : `Thanh toán phần còn lại (${displayAmount(price?.remainingAmount)})`}
                  </button>
                )}

                {canSimulateRemaining && (
                  <small>
                    Thanh toán mô phỏng (DEMO), không phát sinh tiền thật.
                  </small>
                )}

                {canPayRemaining && !canSimulateRemaining && (
                  <small>
                    Chưa đủ điều kiện thanh toán mô phỏng.
                    Vui lòng kiểm tra giao dịch hoặc liên hệ chủ sân.
                  </small>
                )}

            {isCancellableState && (
              <div style={{
                padding: '12px',
                border: '1px solid var(--sb-border)',
                borderRadius: '8px',
                fontSize: '0.85rem'
              }}>
                <strong>Chính sách hủy đơn</strong>

                <p>
                  Hủy trong 24 giờ kể từ lúc tạo đơn
                  và trước khi bắt đầu chơi.
                </p>

                <p>
                  Hạn hủy:{' '}
                  <strong>
                    {formatVietnamTime(
                      booking.cancellationDeadline,
                      true
                    )}
                  </strong>
                </p>

                {!isWithinCancellationWindow && (
                  <p style={{ color: 'var(--sb-danger)' }}>
                    Đã hết hạn hoặc không xác định được hạn hủy.
                  </p>
                )}

                {!hasNotStarted && (
                  <p>Đã đến giờ chơi hoặc khung giờ không hợp lệ.</p>
                )}

                {!allPaymentsAreDemo && (
                  <p>
                    Đơn có giao dịch chưa hỗ trợ hoàn tiền DEMO.
                  </p>
                )}
              </div>
            )}

            {canCancelBooking && (
              <button
                className="btn btn-danger"
                disabled={isMutating}
                onClick={() => {
                  setCancelReason('');
                  setCancelModal(paymentScope);
                }}
              >
                {submittingCancel
                  ? 'Đang xử lý hủy đơn...'
                  : 'Hủy đặt sân'}
              </button>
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

      {/* Modal xac nhan thanh toan phan con lai */}
      <Modal
        isOpen={
          remainingModal === paymentScope &&
          canSimulateRemaining
        }
        onClose={() => {
          if (!submittingRemaining) {
            setRemainingModal(null);
          }
        }}
        title="Xác nhận thanh toán phần còn lại"
      >
        <p>
          Bạn có muốn thanh toán số tiền còn lại
          của đơn đặt sân này không?
        </p>

        <div style={{
          padding: '16px',
          margin: '16px 0',
          backgroundColor: 'var(--sb-background)',
          borderRadius: '8px'
        }}>
          <p>Mã đơn: <strong>{booking.bookingCode}</strong></p>

          <p>
            Tổng tiền:
            {' '}
            {displayAmount(price?.originalAmount)}
          </p>

          <p>
            Đã thanh toán:
            {' '}
            {displayAmount(price?.paidAmount)}
          </p>

          <div style={{
            fontSize: '1.3rem',
            fontWeight: 700,
            color: 'var(--sb-primary-700)'
          }}>
            Cần thanh toán:
            {' '}
            {displayAmount(price?.remainingAmount)}
          </div>
        </div>

        <p style={{ fontSize: '0.85rem' }}>
          Đây là giao dịch mô phỏng phục vụ đồ án.
          Không phát sinh giao dịch tiền thật.
        </p>

        <div style={{
          display: 'flex',
          justifyContent: 'flex-end',
          gap: '10px',
          marginTop: '20px'
        }}>
          <button
            className="btn btn-secondary"
            disabled={submittingRemaining}
            onClick={() => setRemainingModal(null)}
          >
            Quay lại
          </button>

          <button
            className="btn btn-primary"
            disabled={submittingRemaining}
            onClick={handlePayRemaining}
          >
            {submittingRemaining
              ? 'Đang xử lý...'
              : 'Xác nhận thanh toán DEMO'}
          </button>
        </div>
      </Modal>

{/* Modal huy don va hoan tien */}
<Modal
  isOpen={
    cancelModal === paymentScope &&
    canCancelBooking
  }
  onClose={() => {
    if (!isMutating) {
      setCancelModal(null);
    }
  }}
  title="Xác nhận hủy đặt sân"
>
  <p>
    Bạn có chắc chắn muốn hủy đơn đặt sân này không?
    Các khung giờ sẽ được giải phóng sau khi hủy.
  </p>

  <div style={{
    padding: '16px',
    margin: '16px 0',
    borderRadius: '8px',
    backgroundColor: 'var(--sb-background)'
  }}>
    <p>
      Mã đơn: <strong>{booking.bookingCode}</strong>
    </p>

    <p>
      Số tiền đã trả:{' '}
      {displayAmount(price?.paidAmount)}
    </p>

    <p>
      Hạn hủy:{' '}
      {formatVietnamTime(
        booking.cancellationDeadline,
        true
      )}
    </p>

    <div style={{
      fontSize: '1.3rem',
      fontWeight: 700,
      color: 'var(--sb-success)'
    }}>
      Dự kiến hoàn tiền:{' '}
      {displayAmount(price?.paidAmount)}
    </div>
  </div>

  <div className="form-group">
    <label className="form-label">
      Lý do hủy đơn *
    </label>

    <textarea
      className="form-control"
      rows={4}
      maxLength={500}
      value={cancelReason}
      onChange={e => setCancelReason(e.target.value)}
      placeholder="Nhập lý do hủy đặt sân..."
      disabled={isMutating}
    />

    <small>{cancelReason.length}/500 ký tự</small>
  </div>

  <p style={{
    fontSize: '0.85rem',
    color: 'var(--sb-text-secondary)'
  }}>
    Đây là hoàn tiền mô phỏng.
    Không phát sinh giao dịch tiền thật.
  </p>

  <div style={{
    display: 'flex',
    justifyContent: 'flex-end',
    gap: '10px',
    marginTop: '20px'
  }}>
    <button
      className="btn btn-secondary"
      disabled={isMutating}
      onClick={() => setCancelModal(null)}
    >
      Quay lại
    </button>

    <button
      className="btn btn-danger"
      disabled={
        isMutating ||
        !cancelReason.trim()
      }
      onClick={handleCancelBooking}
    >
      Xác nhận hủy và hoàn tiền DEMO
    </button>
  </div>
</Modal>

    </div>
  );
}

export default BookingDetailPage;


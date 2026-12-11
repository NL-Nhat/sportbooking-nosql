
import React, { useEffect, useState } from 'react';

import {
  useParams,
  Link
} from 'react-router-dom';

import { useAuth } from '../../contexts/AuthContext.jsx';

import { customerBookingService } from '../../services/customerBookingService.js';

import { publicCourtService } from '../../services/publicCourtService.js';

import {
  formatCurrency,
  formatDate
} from '../../utils/formatters.js';

import {
  Clock,
  CreditCard,
  ShieldCheck,
  ArrowLeft
} from 'lucide-react';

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

const bookingStatuses = {
  PENDING_PAYMENT: 'Chờ thanh toán',
  CONFIRMED: 'Đã xác nhận',
  CANCELLED: 'Đã hủy',
  EXPIRED: 'Đã hết hạn',
  COMPLETED: 'Đã hoàn thành'
};

const paymentStatuses = {
  UNPAID: 'Chưa thanh toán',
  DEPOSIT_PAID: 'Đã đặt cọc',
  PAID: 'Đã thanh toán',
  REFUND_PENDING: 'Chờ hoàn tiền',
  PARTIALLY_REFUNDED: 'Đã hoàn tiền một phần',
  REFUNDED: 'Đã hoàn tiền',
  PAYMENT_FAILED: 'Thanh toán thất bại'
};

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

  const [now, setNow] = useState(Date.now());

  const requestKey = JSON.stringify([
    bookingId,
    user?.id,
    retry
  ]);

  const loginUrl =
    `/login?redirect=${encodeURIComponent(
      `/payment/${bookingId}`
    )}`;

  // Lấy booking thật từ Backend
  useEffect(() => {
    if (
      authLoading ||
      !isAuthenticated ||
      !isCustomer
    ) {
      return;
    }

    let active = true;

    const loadBooking = async () => {
      try {
        const booking =
          await customerBookingService.getById(bookingId);

        // Lấy thêm tên sân nếu sân còn công khai
        const court = await publicCourtService
          .getById(booking.courtId)
          .catch(() => null);

        if (active) {
          setResult({
            key: requestKey,
            booking,
            court,
            error: ''
          });
        }

      } catch (err) {
        if (active) {
          setResult({
            key: requestKey,
            booking: null,
            court: null,
            error:
              err.message ||
              'Không thể tải thông tin đơn đặt sân.'
          });
        }
      }
    };

    loadBooking();

    return () => {
      active = false;
    };

  }, [
    bookingId,
    requestKey,
    authLoading,
    isAuthenticated,
    isCustomer
  ]);

  // Cập nhật đồng hồ giữ chỗ
  useEffect(() => {
    const timer = setInterval(() => {
      setNow(Date.now());
    }, 1000);

    return () => clearInterval(timer);
  }, []);

  const currentResult =
    result?.key === requestKey
      ? result
      : null;

  const booking = currentResult?.booking;

  const court = currentResult?.court;

  const error = currentResult?.error || '';

  if (authLoading) {
    return (
      <div style={{
        textAlign: 'center',
        padding: '80px'
      }}>
        Đang kiểm tra tài khoản...
      </div>
    );
  }

  if (!isAuthenticated || !isCustomer) {
    return (
      <div style={{
        textAlign: 'center',
        padding: '80px 20px'
      }}>
        <h3>
          Vui lòng đăng nhập bằng tài khoản khách hàng
        </h3>

        <Link
          to={isAuthenticated ? '/' : loginUrl}
          className="btn btn-primary"
          style={{ marginTop: '20px' }}
        >
          {isAuthenticated
            ? 'Về trang chủ'
            : 'Đăng nhập'}
        </Link>
      </div>
    );
  }

  if (!currentResult) {
    return (
      <div style={{
        textAlign: 'center',
        padding: '80px'
      }}>
        Đang tải thông tin thanh toán...
      </div>
    );
  }

  if (error || !booking) {
    return (
      <div className="container" style={{
        textAlign: 'center',
        padding: '80px 20px'
      }}>
        <h3>Không thể tải đơn đặt sân</h3>

        <p style={{ margin: '16px 0' }}>
          {error || 'Không tìm thấy đơn đặt sân.'}
        </p>

        <button
          className="btn btn-primary"
          type="button"
          onClick={() => setRetry(previous => previous + 1)}
        >
          Thử lại
        </button>

        <Link
          to="/courts"
          className="btn btn-secondary"
          style={{ marginLeft: '12px' }}
        >
          Danh sách sân
        </Link>
      </div>
    );
  }

  const price = booking.priceDetails;

  const totalAmount = price?.totalAmount
    ?? price?.originalAmount;

  const depositRequired = price?.depositRequired;

  const expiresAt = booking.holdExpiresAt
    ? new Date(booking.holdExpiresAt).getTime()
    : 0;

  const remainingSeconds = Math.max(
    0,
    Math.floor((expiresAt - now) / 1000)
  );

  const minutes = Math.floor(remainingSeconds / 60);

  const seconds = remainingSeconds % 60;

  const countdown =
    `${String(minutes).padStart(2, '0')}:` +
    `${String(seconds).padStart(2, '0')}`;

  const isPending =
    booking.status === 'PENDING_PAYMENT';

  const isHolding =
    isPending && remainingSeconds > 0;

  return (
    <div style={{ padding: '40px 0 64px' }}>
      <div
        className="container"
        style={{ maxWidth: '760px' }}
      >
        <Link
          to="/courts"
          style={{
            display: 'inline-flex',
            alignItems: 'center',
            gap: '8px',
            marginBottom: '20px'
          }}
        >
          <ArrowLeft size={16} />
          Danh sách sân
        </Link>

        <div style={{
          textAlign: 'center',
          marginBottom: '28px'
        }}>
          <h1>Thanh toán đặt sân</h1>

          <p style={{
            marginTop: '10px',
            color: 'var(--sb-text-secondary)'
          }}>
            Mã đơn:
            {' '}
            <strong>{booking.bookingCode}</strong>
          </p>

          <span className="badge badge-info">
            {bookingStatuses[booking.status] ||
              booking.status}
          </span>
        </div>

        {/* Thời hạn giữ chỗ */}
        {isHolding ? (
          <div style={{
            padding: '20px',
            backgroundColor: '#FFFBEB',
            border: '1px solid #F59E0B',
            borderRadius: '12px',
            color: '#92400E',
            textAlign: 'center',
            marginBottom: '24px'
          }}>
            <Clock size={26} />

            <h3>Đang giữ chỗ sân</h3>

            <div style={{
              fontSize: '2rem',
              fontWeight: 800,
              margin: '10px 0',
              fontVariantNumeric: 'tabular-nums'
            }}>
              {countdown}
            </div>

            <p>
              Hạn thanh toán:
              {' '}
              {formatVietnamTime(
                booking.holdExpiresAt,
                true
              )}
            </p>
          </div>
        ) : isPending ? (
          <div style={{
            padding: '20px',
            color: '#B91C1C',
            backgroundColor: '#FEE2E2',
            borderRadius: '8px',
            marginBottom: '24px'
          }}>
            Thời hạn giữ chỗ đã hết hoặc không còn hợp lệ.
            Vui lòng kiểm tra lại trạng thái đơn.
          </div>
        ) : null}

        {/* Thông tin booking */}
        <div className="card" style={{
          padding: '24px',
          marginBottom: '24px'
        }}>
          <h3 style={{ marginBottom: '16px' }}>
            Thông tin đơn đặt sân
          </h3>

          <p>
            Sân:
            {' '}
            <strong>
              {court?.name || booking.courtId}
            </strong>
          </p>

          {court?.facility?.name && (
            <p>Cơ sở: {court.facility.name}</p>
          )}

          <p>
            Thanh toán:
            {' '}
            {paymentStatuses[booking.paymentStatus] ||
              booking.paymentStatus}
          </p>

          <p>
            Tổng thời lượng:
            {' '}
            {booking.totalDurationMinutes} phút
          </p>

          <div style={{
            display: 'flex',
            flexDirection: 'column',
            gap: '10px',
            marginTop: '16px'
          }}>
            {(booking.items || []).map((item, index) => (
              <div
                key={`${item.startAt}-${index}`}
                style={{
                  padding: '12px',
                  borderRadius: '8px',
                  backgroundColor: 'var(--sb-background)',
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  flexWrap: 'wrap',
                  gap: '10px'
                }}
              >
                <div>
                  <strong>
                    {formatVietnamTime(item.startAt)}
                    {' - '}
                    {formatVietnamTime(item.endAt)}
                  </strong>

                  <div style={{
                    fontSize: '0.8rem',
                    color: 'var(--sb-text-muted)'
                  }}>
                    {formatDate(item.bookingDate)}
                  </div>
                </div>

                <strong>
                  {formatCurrency(item.amount)}
                </strong>
              </div>
            ))}
          </div>
        </div>

        {/* Thông tin giá */}
        <div className="card" style={{
          padding: '24px',
          marginBottom: '24px'
        }}>
          <h3 style={{
            display: 'flex',
            alignItems: 'center',
            gap: '8px',
            marginBottom: '20px'
          }}>
            <CreditCard size={20} />
            Thông tin thanh toán
          </h3>

          {[
            ['Tổng tiền sân', totalAmount],
            ['Tiền cọc 20%', depositRequired],
            ['Đã thanh toán', price?.paidAmount],
            ['Còn phải thanh toán', price?.remainingAmount]
          ].map(([label, amount]) => (
            <div
              key={label}
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                flexWrap: 'wrap',
                gap: '8px',
                padding: '12px 0',
                borderBottom: '1px solid var(--sb-border)'
              }}
            >
              <span>{label}</span>

              <strong style={{
                color: 'var(--sb-primary-700)'
              }}>
                {amount == null
                  ? 'Chưa xác định'
                  : formatCurrency(amount)}
              </strong>
            </div>
          ))}

          <button
            type="button"
            className="btn btn-secondary"
            onClick={() => setRetry(previous => previous + 1)}
            style={{
              width: '100%',
              marginTop: '20px'
            }}
          >
            Kiểm tra lại trạng thái đơn
          </button>

          <button
            type="button"
            className="btn btn-primary btn-lg"
            disabled
            style={{
              width: '100%',
              marginTop: '12px'
            }}
          >
            Thanh toán
          </button>

          <p style={{
            textAlign: 'center',
            color: 'var(--sb-text-muted)',
            fontSize: '0.8rem',
            marginTop: '12px'
          }}>
            Chức năng thanh toán sẽ được tích hợp ở bước tiếp theo.
          </p>
        </div>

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
            <strong>Lưu ý</strong>

            <p style={{
              fontSize: '0.85rem',
              marginTop: '6px'
            }}>
              Thông tin đơn và giá được lấy từ hệ thống.
              Việc mở trang này không thực hiện giao dịch
              thanh toán hoặc xác nhận đã thanh toán.
            </p>
          </div>
        </div>
      </div>
    </div>
  );
}

export default PaymentPage;

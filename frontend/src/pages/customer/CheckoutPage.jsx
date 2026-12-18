
import React, { useState, useEffect, useRef } from 'react';

import {
  useParams,
  useSearchParams,
  useNavigate,
  Link
} from 'react-router-dom';

import {
  customerBookingService,
  readBookingAttempt,
  saveBookingAttempt,
  clearBookingAttempt
} from '../../services/customerBookingService.js';

import { useToast } from '../../contexts/ToastContext.jsx';

import { publicCourtService } from '../../services/publicCourtService.js';

import { useAuth } from '../../contexts/AuthContext.jsx';

import {
  formatCurrency,
  formatDate
} from '../../utils/formatters.js';

import { resolveAssetUrl } from '../../utils/fileUploadHelper.js';

import {
  MapPin,
  ArrowRight,
  ArrowLeft,
  ShieldCheck,
  Clock
} from 'lucide-react';

// Kiểm tra ngày hợp lệ
function isValidDate(value) {

  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) {
    return false;
  }

  const date = new Date(`${value}T00:00:00Z`);

  return (
    !Number.isNaN(date.getTime()) &&
    date.toISOString().slice(0, 10) === value
  );
}

// Kiểm tra khung giờ còn có thể đặt
function isAvailableSlot(slot) {

  return (
    slot.status === 'AVAILABLE' &&
    typeof slot.price === 'number' &&
    Number.isFinite(slot.price) &&
    slot.price > 0
  );
}

export function CheckoutPage() {

  const { courtId } = useParams();

  const [searchParams] = useSearchParams();

  const {
    user,
    isAuthenticated,
    isCustomer,
    loading: authLoading
  } = useAuth();

  // Nhận dữ liệu từ URL
  const dateParam = searchParams.get('date') || '';

  const query = searchParams.toString();

  const checkoutUrl =
    `/checkout/${encodeURIComponent(courtId)}?${query}`;

  const loginUrl =
    `/login?redirect=${encodeURIComponent(checkoutUrl)}`;

  // Giữ lại ngày và các khung giờ khi quay về trang chi tiết
  const backParams = new URLSearchParams();

  if (isValidDate(dateParam)) {

    backParams.set('date', dateParam);

    searchParams.getAll('slot').forEach((slotId) => {

      backParams.append('slot', slotId);

    });
  }

  const backQuery = backParams.toString();

  const backUrl =
    `/courts/${encodeURIComponent(courtId)}` +
    (backQuery ? `?${backQuery}` : '');

  // Dữ liệu xác nhận đặt sân
  const [result, setResult] = useState(null);

  const [retry, setRetry] = useState(0);
  const navigate = useNavigate();

const { showToast } = useToast();

const [submitting, setSubmitting] = useState(false);

const [submitError, setSubmitError] = useState('');

const submittingRef = useRef(false);

// Phân biệt yêu cầu theo tài khoản, sân, ngày và slot
const attemptScope = JSON.stringify([
  user?.id,
  courtId,
  dateParam,
  searchParams.getAll('slot').sort()
]);

const pendingAttempt = user?.id
  ? readBookingAttempt(attemptScope)
  : null;

// Thông tin mặc định từ tài khoản
const defaultContact = {
  fullName: user?.fullName || '',
  phone: user?.phone || '',
  email: user?.email || '',
  note: ''
};

// Lưu thông tin người đặt sân đang nhập
const [contactDraft, setContactDraft] = useState(null);

// Chỉ sử dụng dữ liệu nháp của tài khoản hiện tại
const currentDraft =
  contactDraft?.userId === user?.id
    ? contactDraft
    : null;

const contact = currentDraft?.values || defaultContact;

const checked = currentDraft?.checked || false;

// Cập nhật thông tin người đặt sân
const handleContactChange = (field, value) => {
  setContactDraft({
    userId: user?.id,
    values: {
      ...contact,
      [field]: value
    },
    checked
  });
};

// Chuẩn hóa dữ liệu
const normalizedContact = {
  fullName: contact.fullName.trim(),
  phone: contact.phone.replace(/[\s-]/g, ''),
  email: contact.email.trim(),
  note: contact.note.trim()
};

// Kiểm tra dữ liệu đầu vào
const contactErrors = {};

if (!normalizedContact.fullName) {
  contactErrors.fullName = 'Vui lòng nhập họ và tên.';
} else if (normalizedContact.fullName.length < 2) {
  contactErrors.fullName = 'Họ tên phải có ít nhất 2 ký tự.';
} else if (normalizedContact.fullName.length > 100) {
  contactErrors.fullName = 'Họ tên không được vượt quá 100 ký tự.';
}

if (!normalizedContact.phone) {
  contactErrors.phone = 'Vui lòng nhập số điện thoại.';
} else if (
  !/^(?:0\d{9}|\+84\d{9})$/.test(normalizedContact.phone)
) {
  contactErrors.phone = 'Số điện thoại không hợp lệ.';
}

if (
  normalizedContact.email &&
  !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(normalizedContact.email)
) {
  contactErrors.email = 'Email không đúng định dạng.';
}

if (normalizedContact.note.length > 500) {
  contactErrors.note = 'Ghi chú không được vượt quá 500 ký tự.';
}

// Kiểm tra tất cả thông tin
const isContactValid =
  Object.keys(contactErrors).length === 0;

// Xử lý nút kiểm tra thông tin
const handleCheckContact = () => {
  setContactDraft({
    userId: user?.id,
    values: contact,
    checked: true
  });
};


  const requestKey = JSON.stringify([
    courtId,
    query,
    retry,
    user?.id
  ]);

  // Lấy dữ liệu sân và kiểm tra lại các khung giờ
  useEffect(() => {

    if (
      authLoading ||
      !isAuthenticated ||
      !isCustomer
    ) {
      return;
    }

    let active = true;

    const loadCheckout = async () => {

      try {

        const params = new URLSearchParams(query);

        const date = params.get('date') || '';

        const slotIds = params.getAll('slot');

        // Kiểm tra dữ liệu truyền sang Checkout
        if (!isValidDate(date)) {

          throw new Error(
            'Ngày đặt sân không hợp lệ.'
          );
        }

        if (slotIds.length === 0) {

          throw new Error(
            'Bạn chưa chọn khung giờ muốn đặt.'
          );
        }

        // Không chấp nhận khung giờ trùng nhau
        if (new Set(slotIds).size !== slotIds.length) {

          throw new Error(
            'Danh sách khung giờ bị trùng lặp.'
          );
        }

        // Lấy thông tin sân và lịch trống mới nhất
        const [court, availability] =
          await Promise.all([

            publicCourtService.getById(courtId),

            publicCourtService.getAvailability(
              courtId,
              date
            )

          ]);

        if (!court) {

          throw new Error(
            'Không tìm thấy thông tin sân.'
          );
        }

        // Chỉ lấy các slot được chọn ở trang trước
        const selectedSlots =
          availability.slots.filter((slot) =>
            slotIds.includes(slot.id)
          );

        // Kiểm tra tất cả slot vẫn tồn tại
        if (
          selectedSlots.length !== slotIds.length
        ) {

          throw new Error(
            'Một hoặc nhiều khung giờ không còn tồn tại. Vui lòng chọn lại.'
          );
        }

        // Kiểm tra tất cả slot vẫn còn trống
        if (!selectedSlots.every(isAvailableSlot)) {

          throw new Error(
            'Một hoặc nhiều khung giờ không còn khả dụng. Vui lòng quay lại chọn sân.'
          );
        }

        // Lưu kết quả đúng với lần truy vấn hiện tại
        if (active) {

          setResult({
            key: requestKey,
            court,
            slots: selectedSlots,
            error: ''
          });
        }

      } catch (err) {

        if (active) {

          setResult({
            key: requestKey,
            court: null,
            slots: [],
            error:
              err.message ||
              'Không thể tải thông tin đặt sân.'
          });
        }
      }
    };

    loadCheckout();

    return () => {
      active = false;
    };

  }, [
    courtId,
    query,
    requestKey,
    authLoading,
    isAuthenticated,
    isCustomer
  ]);

  const currentResult =
    result?.key === requestKey
      ? result
      : null;

  const court = currentResult?.court;

  const slots = currentResult?.slots ?? [];

  const error = currentResult?.error || '';

  // Tổng tiền lấy từ giá thực tế Backend trả về
  const totalAmount = slots.reduce(
    (sum, slot) => sum + slot.price,
    0
  );

  const depositRequired =
    Math.round(totalAmount * 0.20);

// Kiểm tra thông tin liên hệ có khớp hồ sơ không
const contactMatchesAccount =
  normalizedContact.fullName === defaultContact.fullName.trim() &&
  normalizedContact.phone === defaultContact.phone.replace(/[\s-]/g, '') &&
  normalizedContact.email.toLowerCase() ===
    defaultContact.email.trim().toLowerCase();

// Gửi yêu cầu tạo booking
const sendBookingAttempt = async (attempt) => {
  if (
    submittingRef.current ||
    authLoading ||
    !isAuthenticated ||
    !isCustomer
  ) {
    return;
  }

  submittingRef.current = true;
  setSubmitting(true);
  setSubmitError('');

  try {
    const booking = await customerBookingService.createBooking(
      attempt.request,
      attempt.idempotencyKey
    );

    // Chỉ xóa yêu cầu đã lưu khi xác nhận được kết quả
    clearBookingAttempt(attemptScope);

    showToast(
      'Đã nhận được thông tin đơn đặt sân.',
      'success'
    );

    navigate(
      `/payment/${encodeURIComponent(booking.bookingId)}`,
      { replace: true }
    );

  } catch (err) {
    const code = err.errorCode;

    // Các lỗi nghiệp vụ xác định rõ yêu cầu không thành công
    const rejected = [
      'VALIDATION_ERROR',
      'COURT_NOT_FOUND',
      'SLOT_UNAVAILABLE',
      'PRICE_NOT_AVAILABLE'
    ].includes(code);

    if (rejected) {
      clearBookingAttempt(attemptScope);
    }

    // Nếu mất kết nối hoặc lỗi transaction chưa xác định,
    // giữ nguyên request và key để gửi lại an toàn
    const message =
      err.message || 'Không thể xác nhận kết quả đặt sân.';

    setSubmitError(message);

    showToast(message, 'error');

    if (
      code === 'SLOT_UNAVAILABLE' ||
      code === 'PRICE_NOT_AVAILABLE'
    ) {
      setRetry(previous => previous + 1);
    }

  } finally {
    submittingRef.current = false;
    setSubmitting(false);
  }
};

// Xử lý khi người dùng nhấn Đến thanh toán
const handleProceedToPayment = async () => {
  if (submittingRef.current) return;

  if (!isAuthenticated || !isCustomer) {
    showToast(
      'Vui lòng đăng nhập bằng tài khoản khách hàng.',
      'warning'
    );

    return;
  }

  // Nếu có yêu cầu chưa xác nhận, sử dụng lại key cũ
  const savedAttempt = readBookingAttempt(attemptScope);

  if (savedAttempt) {
    await sendBookingAttempt(savedAttempt);
    return;
  }

  handleCheckContact();

  if (!isContactValid) {
    showToast(
      'Vui lòng kiểm tra thông tin người đặt sân.',
      'warning'
    );

    return;
  }

  if (!contactMatchesAccount) {
    showToast(
      'Vui lòng sử dụng thông tin liên hệ trong hồ sơ tài khoản.',
      'warning'
    );

    return;
  }

  if (
    !currentResult ||
    error ||
    !court ||
    slots.length === 0
  ) {
    showToast(
      'Vui lòng kiểm tra lại lịch sân.',
      'warning'
    );

    return;
  }

  // Không gửi giá hoặc customerId từ Frontend
  const request = {
    courtId,
    items: slots.map(slot => ({
      bookingDate: dateParam,
      startAt: slot.startIso,
      endAt: slot.endIso
    })),
    note: normalizedContact.note
  };

  const attempt = {
    idempotencyKey: crypto.randomUUID(),
    request
  };

  try {
    // Phải lưu key trước khi gửi request
    saveBookingAttempt(attemptScope, attempt);
  } catch {
    showToast(
      'Không thể lưu thông tin yêu cầu đặt sân trong trình duyệt.',
      'error'
    );

    return;
  }

  await sendBookingAttempt(attempt);
};

  // Chờ kiểm tra đăng nhập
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

  // Không cho khách chưa đăng nhập đặt sân
  if (!isAuthenticated) {

    return (
      <div style={{
        textAlign: 'center',
        padding: '80px 20px'
      }}>

        <h3>Vui lòng đăng nhập để đặt sân</h3>

        <Link
          to={loginUrl}
          className="btn btn-primary"
          style={{ marginTop: '20px' }}
        >
          Đăng nhập
        </Link>

      </div>
    );
  }

  // Kiểm tra quyền CUSTOMER
  if (!isCustomer) {

    return (
      <div style={{
        textAlign: 'center',
        padding: '80px 20px'
      }}>

        <h3>Tài khoản không có quyền đặt sân</h3>

        <Link
          to={backUrl}
          className="btn btn-secondary"
          style={{ marginTop: '20px' }}
        >
          Quay lại trang chi tiết sân
        </Link>

      </div>
    );
  }
  // Xử lý yêu cầu tạo booking chưa xác nhận được kết quả
if (pendingAttempt) {
  return (
    <div
      className="container"
      style={{
        textAlign: 'center',
        padding: '80px 20px'
      }}
    >
      <h3>
        {submitting
          ? 'Đang xử lý yêu cầu đặt sân...'
          : 'Yêu cầu đặt sân đang chờ xác nhận'}
      </h3>

      <p style={{ margin: '16px 0' }}>
        {submitError ||
          'Hệ thống đang xác nhận kết quả tạo đơn.'}
      </p>

      <p style={{
        color: 'var(--sb-text-secondary)',
        marginBottom: '20px'
      }}>
        Hãy sử dụng lại yêu cầu cũ để tránh tạo đơn trùng.
      </p>

      <div style={{ display: 'flex', justifyContent: 'center', gap: '12px', flexWrap: 'wrap' }}>
        <button
          type="button"
          className="btn btn-primary"
          disabled={submitting}
          onClick={() => sendBookingAttempt(pendingAttempt)}
        >
          {submitting
            ? 'Đang xử lý...'
            : 'Kiểm tra lại yêu cầu đặt sân'}
        </button>

        <button
          type="button"
          className="btn btn-secondary"
          disabled={submitting}
          onClick={() => {
            clearBookingAttempt(attemptScope);
            setSubmitError('');
            setRetry((prev) => prev + 1);
          }}
        >
          Hủy yêu cầu & thử lại
        </button>
      </div>
    </div>
  );
}
  // Đang tải thông tin
  if (!currentResult) {

    return (
      <div style={{
        textAlign: 'center',
        padding: '80px'
      }}>
        Đang kiểm tra thông tin đặt sân...
      </div>
    );
  }

  // Xử lý lỗi hoặc lịch sân không còn hợp lệ
  if (error || !court) {

    return (
      <div className="container" style={{
        textAlign: 'center',
        padding: '80px 20px'
      }}>

        <h3>Không thể tiếp tục đặt sân</h3>

        <p style={{ margin: '16px 0' }}>
          {error || 'Không tìm thấy sân.'}
        </p>

        <div style={{
          display: 'flex',
          justifyContent: 'center',
          flexWrap: 'wrap',
          gap: '12px'
        }}>

          <Link
            to={backUrl}
            className="btn btn-secondary"
          >
            <ArrowLeft size={16} />
            Chọn lại khung giờ
          </Link>

          <button
            type="button"
            className="btn btn-primary"
            onClick={() => setRetry(
              previous => previous + 1
            )}
          >
            Thử lại
          </button>

        </div>

      </div>
    );
  }

  return (

    <div style={{ padding: '36px 0 64px' }}>

      <div
        className="container"
        style={{ maxWidth: '1000px' }}
      >

        {/* Quay lại trang chi tiết sân */}
        <Link
          to={backUrl}
          style={{
            display: 'inline-flex',
            alignItems: 'center',
            gap: '8px',
            marginBottom: '20px'
          }}
        >

          <ArrowLeft size={16} />

          Quay lại chọn sân

        </Link>

        <h1 style={{
          fontSize: '1.85rem',
          marginBottom: '8px'
        }}>
          Xác nhận thông tin đặt sân
        </h1>

        <p style={{
          color: 'var(--sb-text-secondary)',
          marginBottom: '32px'
        }}>
          Kiểm tra thông tin người đặt sân
          và các khung giờ đã chọn.
        </p>

        <div style={{
          display: 'grid',
          gridTemplateColumns:
            'repeat(auto-fit, minmax(min(100%, 320px), 1fr))',
          gap: '32px',
          alignItems: 'start'
        }}>

          {/* Cột trái */}
          <div>

            <div className="card" style={{
              padding: '24px',
              marginBottom: '24px'
            }}>

              <h3 style={{
                marginBottom: '20px',
                fontSize: '1.15rem'
              }}>
                Thông tin người đặt sân
              </h3>

              
              {/* Họ và tên */}
              <div className="form-group">
                <label
                  htmlFor="booking-fullname"
                  className="form-label"
                >
                  Họ và tên <span className="required">*</span>
                </label>

                <input
                  id="booking-fullname"
                  type="text"
                  className="form-control"
                  value={contact.fullName}
                  onChange={(e) =>
                    handleContactChange('fullName', e.target.value)
                  }
                  placeholder="Nhập họ và tên người nhận sân"
                  maxLength={100}
                  autoComplete="name"
                  required
                  aria-invalid={checked && Boolean(contactErrors.fullName)}
                  style={{
                    borderColor:
                      checked && contactErrors.fullName
                        ? '#DC2626'
                        : undefined
                  }}
                />

                {checked && contactErrors.fullName && (
                  <div style={{
                    color: '#DC2626',
                    fontSize: '0.8rem',
                    marginTop: '6px'
                  }}>
                    {contactErrors.fullName}
                  </div>
                )}
              </div>

              {/* Số điện thoại */}
              <div className="form-group">
                <label
                  htmlFor="booking-phone"
                  className="form-label"
                >
                  Số điện thoại <span className="required">*</span>
                </label>

                <input
                  id="booking-phone"
                  type="tel"
                  className="form-control"
                  value={contact.phone}
                  onChange={(e) =>
                    handleContactChange('phone', e.target.value)
                  }
                  placeholder="Nhập số điện thoại liên hệ"
                  maxLength={20}
                  autoComplete="tel"
                  required
                  aria-invalid={checked && Boolean(contactErrors.phone)}
                  style={{
                    borderColor:
                      checked && contactErrors.phone
                        ? '#DC2626'
                        : undefined
                  }}
                />

                {checked && contactErrors.phone && (
                  <div style={{
                    color: '#DC2626',
                    fontSize: '0.8rem',
                    marginTop: '6px'
                  }}>
                    {contactErrors.phone}
                  </div>
                )}
              </div>

              {/* Email */}
              <div className="form-group">
                <label
                  htmlFor="booking-email"
                  className="form-label"
                >
                  Email
                </label>

                <input
                  id="booking-email"
                  type="email"
                  className="form-control"
                  value={contact.email}
                  onChange={(e) =>
                    handleContactChange('email', e.target.value)
                  }
                  placeholder="Nhập địa chỉ email"
                  autoComplete="email"
                  maxLength={254}
                  aria-invalid={checked && Boolean(contactErrors.email)}
                  style={{
                    borderColor:
                      checked && contactErrors.email
                        ? '#DC2626'
                        : undefined
                  }}
                />

                {checked && contactErrors.email && (
                  <div style={{
                    color: '#DC2626',
                    fontSize: '0.8rem',
                    marginTop: '6px'
                  }}>
                    {contactErrors.email}
                  </div>
                )}
              </div>

              {/* Ghi chú */}
              <div className="form-group">
                <label
                  htmlFor="booking-note"
                  className="form-label"
                >
                  Ghi chú cho chủ sân
                </label>

                <textarea
                  id="booking-note"
                  className="form-control"
                  rows={4}
                  value={contact.note}
                  onChange={(e) =>
                    handleContactChange('note', e.target.value)
                  }
                  placeholder="Ví dụ: Chuẩn bị bóng, áo tập..."
                  maxLength={500}
                  style={{ resize: 'vertical' }}
                />

                <div style={{
                  display: 'flex',
                  justifyContent: 'flex-end',
                  color: 'var(--sb-text-muted)',
                  fontSize: '0.75rem',
                  marginTop: '6px'
                }}>
                  {contact.note.length}/500 ký tự
                </div>
              </div>

              {/* Kiểm tra thông tin */}
              <button
                type="button"
                className="btn btn-secondary"
                onClick={handleCheckContact}
                style={{ width: '100%' }}
              >
                Kiểm tra thông tin
              </button>

              {/* Thông báo kết quả */}
              {checked && (
                <div
                  role="status"
                  style={{
                    padding: '12px',
                    marginTop: '16px',
                    borderRadius: '8px',
                    fontSize: '0.85rem',
                    lineHeight: 1.6,
                    backgroundColor: isContactValid
                      ? '#DCFCE7'
                      : '#FEE2E2',
                    color: isContactValid
                      ? '#166534'
                      : '#B91C1C'
                  }}
                >
                  {isContactValid
                    ? 'Thông tin hợp lệ. Bạn chưa tạo đơn đặt sân.'
                    : 'Vui lòng kiểm tra lại các thông tin chưa hợp lệ.'
                  }
                </div>
              )}

              <p style={{
                fontSize: '0.75rem',
                color: 'var(--sb-text-muted)',
                marginTop: '12px',
                marginBottom: 0
              }}>
                Đơn đặt sân sử dụng thông tin liên hệ từ hồ sơ tài khoản.
                Nếu cần thay đổi, vui lòng cập nhật hồ sơ trước khi đặt sân.
              </p>
              {!contactMatchesAccount && (
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => setContactDraft({
                    userId: user?.id,
                    values: {
                      ...defaultContact,
                      note: contact.note
                    },
                    checked: true
                  })}
                  style={{ marginTop: '12px' }}
                >
                  Dùng thông tin tài khoản
                </button>
              )}

              <div style={{ marginTop: '10px' }}>
                <Link to="/account/profile">
                  Cập nhật hồ sơ tài khoản
                </Link>
              </div>

            </div>

            {/* Ghi chú về giữ chỗ */}
            <div className="card" style={{
              padding: '20px',
              display: 'flex',
              alignItems: 'flex-start',
              gap: '12px'
            }}>

              <ShieldCheck
                size={24}
                color="var(--sb-primary-600)"
                style={{ flexShrink: 0 }}
              />

              <div style={{
                fontSize: '0.85rem',
                lineHeight: 1.6
              }}>

                <strong>Lưu ý đặt sân</strong>

                <p>
                  Các khung giờ hiện tại đã được
                  kiểm tra lại từ hệ thống.
                </p>

                <p>
                  Bạn chưa tạo đơn đặt sân
                  và chưa giữ chỗ.
                </p>

                <p>
                  Khi tạo đơn thành công, hệ thống sẽ giữ
                  các khung giờ đã chọn trong vòng 1 giờ
                  để bạn thực hiện thanh toán.
                </p>

              </div>

            </div>

          </div>

          {/* Cột phải */}
          <div className="card" style={{
            padding: '24px',
            position: 'sticky',
            top: '96px'
          }}>

            <h3 style={{
              fontSize: '1.15rem',
              marginBottom: '16px'
            }}>

              Chi tiết đặt sân
              ({slots.length} khung giờ)

            </h3>

            {/* Thông tin sân */}
            <div style={{
              display: 'flex',
              alignItems: 'center',
              gap: '12px',
              borderBottom:
                '1px solid var(--sb-border)',
              paddingBottom: '16px',
              marginBottom: '16px'
            }}>

              <img

                src={resolveAssetUrl(
                  court.images?.[0] ||
                  court.facility?.images?.[0],
                  'https://images.unsplash.com/photo-1574629810360-7efbbe195018?auto=format&fit=crop&w=150&q=80'
                )}

                alt={court.name}

                style={{
                  width: '64px',
                  height: '64px',
                  objectFit: 'cover',
                  borderRadius: '8px'
                }}

              />

              <div>

                <h4>{court.name}</h4>

                <div style={{
                  fontSize: '0.8rem',
                  display: 'flex',
                  gap: '4px',
                  alignItems: 'center',
                  color: 'var(--sb-text-muted)'
                }}>

                  <MapPin size={14} />

                  {court.facility?.name}

                </div>

                <div style={{
                  fontSize: '0.85rem',
                  marginTop: '6px'
                }}>

                  Ngày: <strong>
                    {formatDate(dateParam)}
                  </strong>

                </div>

              </div>

            </div>

            {/* Các khung giờ đã chọn */}
            <div style={{
              display: 'flex',
              flexDirection: 'column',
              gap: '8px',
              marginBottom: '20px'
            }}>

              {slots.map((slot) => (

                <div

                  key={slot.id}

                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    flexWrap: 'wrap',
                    gap: '8px',
                    padding: '12px',
                    backgroundColor:
                      'var(--sb-background)',
                    borderRadius: '8px',
                    fontSize: '0.85rem'
                  }}

                >

                  <span style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: '6px',
                    fontWeight: 600
                  }}>

                    <Clock size={15} />

                    {slot.start} - {slot.end}

                  </span>

                  <strong style={{
                    color: 'var(--sb-primary-700)'
                  }}>

                    {formatCurrency(slot.price)}

                  </strong>

                </div>

              ))}

            </div>

            {/* Tổng tiền */}
            <div style={{
              borderTop:
                '1px solid var(--sb-border)',
              paddingTop: '16px',
              marginBottom: '20px'
            }}>

              <div style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                flexWrap: 'wrap',
                gap: '8px'
              }}>

                <strong>Tổng tiền dự kiến:</strong>

                <strong style={{
                  fontSize: '1.35rem',
                  color: 'var(--sb-primary-700)'
                }}>

                  {formatCurrency(totalAmount)}

                </strong>

              </div>

              <div style={{
                display: 'flex',
                justifyContent: 'space-between',
                flexWrap: 'wrap',
                gap: '8px',
                fontSize: '0.85rem',
                marginTop: '12px'
              }}>

                <span>Tiền cọc dự kiến (20%):</span>

                <strong>

                  {formatCurrency(depositRequired)}

                </strong>

              </div>

            </div>

            
{/* Làm mới lịch trước khi tạo đơn */}
<button
  type="button"
  className="btn btn-secondary"
  disabled={submitting}
  onClick={() => setRetry(
    previous => previous + 1
  )}
  style={{
    width: '100%',
    marginBottom: '12px'
  }}
>
  Kiểm tra lại lịch sân
</button>

{/* Tạo booking và giữ chỗ */}
<button
  type="button"
  className="btn btn-primary btn-lg"
  disabled={submitting || slots.length === 0}
  onClick={handleProceedToPayment}
  style={{ width: '100%' }}
>
  {submitting
    ? 'Đang tạo đơn đặt sân...'
    : 'Đến thanh toán'}

  <ArrowRight size={18} />
</button>

<p style={{
  fontSize: '0.75rem',
  color: 'var(--sb-text-muted)',
  textAlign: 'center',
  marginTop: '12px'
}}>
  Khi tiếp tục, hệ thống sẽ kiểm tra lại lịch sân,
  tính lại giá và tạo đơn giữ chỗ trong 1 giờ.
</p>


          </div>

        </div>

      </div>

    </div>
  );
}

export default CheckoutPage;


import React, { useState, useEffect } from 'react';

import {
  useParams,
  useSearchParams,
  Link
} from 'react-router-dom';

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

              <div className="form-group">

                <label className="form-label">
                  Họ và tên
                </label>

                <input
                  type="text"
                  className="form-control"
                  value={user?.fullName || ''}
                  placeholder="Chưa cập nhật họ tên"
                  readOnly
                />

              </div>

              <div className="form-group">

                <label className="form-label">
                  Số điện thoại
                </label>

                <input
                  type="tel"
                  className="form-control"
                  value={user?.phone || ''}
                  placeholder="Chưa cập nhật số điện thoại"
                  readOnly
                />

              </div>

              <div className="form-group">

                <label className="form-label">
                  Email
                </label>

                <input
                  type="email"
                  className="form-control"
                  value={user?.email || ''}
                  readOnly
                />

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
                  Sau khi chức năng tạo đơn
                  được tích hợp, thời gian giữ
                  chỗ sẽ là 1 giờ.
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

            {/* Chưa kích hoạt tạo booking */}
            <button

              type="button"

              className="btn btn-primary btn-lg"

              disabled

              style={{ width: '100%' }}

            >

              Đến thanh toán

              <ArrowRight size={18} />

            </button>

            <p style={{
              fontSize: '0.75rem',
              color: 'var(--sb-text-muted)',
              textAlign: 'center',
              marginTop: '12px'
            }}>

              Chức năng tạo đơn đặt sân
              đang được hoàn thiện.

            </p>

          </div>

        </div>

      </div>

    </div>
  );
}

export default CheckoutPage;

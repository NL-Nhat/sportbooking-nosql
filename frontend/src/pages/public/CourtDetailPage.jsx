
import React, { useState, useEffect, useRef } from 'react';

import {useParams, useSearchParams, useNavigate, Link } from 'react-router-dom';

import { publicCourtService } from '../../services/publicCourtService.js';

import { favoriteService } from '../../services/favoriteService.js';

import { useAuth } from '../../contexts/AuthContext.jsx';

import { useToast } from '../../contexts/ToastContext.jsx';

import {
  formatCurrency,
  formatDate,
  getDayName
} from '../../utils/formatters.js';

import { resolveAssetUrl } from '../../utils/fileUploadHelper.js';

import { EmptyState } from '../../components/ui/EmptyState.jsx';

import {
  MapPin,
  Clock,
  Star,
  Heart,
  Calendar,
  ShieldCheck,
  Users,
  Sun,
  ArrowRight,
  Info,
  Building2,
  Trophy,
  CheckCircle,
  MessageSquare
} from 'lucide-react';

// Lấy ngày hiện tại theo múi giờ Việt Nam
function getToday() {

  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Ho_Chi_Minh',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit'
  }).formatToParts(new Date());

  const year = parts.find(p => p.type === 'year').value;

  const month = parts.find(p => p.type === 'month').value;

  const day = parts.find(p => p.type === 'day').value;

  return `${year}-${month}-${day}`;
}
// Kiểm tra ngày truyền từ trang tìm kiếm
function getPreferredDate(value) {

  const today = getToday();

  // Kiểm tra định dạng ngày
  if (!value || !/^\d{4}-\d{2}-\d{2}$/.test(value)) {
    return today;
  }

  const date = new Date(`${value}T00:00:00Z`);

  // Kiểm tra ngày không hợp lệ
  if (Number.isNaN(date.getTime())) {
    return today;
  }

  if (date.toISOString().slice(0, 10) !== value) {
    return today;
  }

  // Không sử dụng ngày trong quá khứ
  return value >= today ? value : today;
}
// Cấu hình hiển thị trạng thái khung giờ
const slotStatusConfig = {

  AVAILABLE: {
    label: 'Còn trống',
    background: '#FFFFFF',
    border: '#27836E',
    color: '#27836E'
  },

  SELECTED: {
    label: 'Đang chọn',
    background: '#27836E',
    border: '#27836E',
    color: '#FFFFFF'
  },

  BOOKED: {
    label: 'Đã đặt',
    background: '#E5E7EB',
    border: '#9CA3AF',
    color: '#6B7280'
  },

  HOLD: {
    label: 'Đang giữ chỗ',
    background: '#FEF3C7',
    border: '#D97706',
    color: '#92400E'
  },

  BLOCKED: {
    label: 'Không thể đặt',
    background: '#FEE2E2',
    border: '#DC2626',
    color: '#B91C1C'
  }
};

// Kiểm tra khung giờ có được phép chọn không
function canSelectSlot(slot) {

  return (
    slot.status === 'AVAILABLE' &&
    typeof slot.price === 'number' &&
    Number.isFinite(slot.price) &&
    slot.price > 0
  );
}
// Chuyển tên thuộc tính sân sang tiếng Việt
const attributeLabels = {

  surfaceType: 'Mặt sân',

  indoor: 'Không gian sân',

  lighting: 'Hệ thống chiếu sáng',

  size: 'Kích thước sân',

  courtSize: 'Kích thước sân',

  courtType: 'Loại sân',

  airConditioned: 'Điều hòa',

  roof: 'Mái che'

};

// Chuyển tên tiện ích sang tiếng Việt
const amenityLabels = {

  PARKING: 'Bãi đỗ xe',

  CHANGING_ROOM: 'Phòng thay đồ',

  WIFI: 'Wi-Fi',

  SHOWER: 'Phòng tắm',

  RESTROOM: 'Nhà vệ sinh',

  CANTEEN: 'Căn tin'

};

// Hiển thị giá trị thuộc tính
function formatAttribute(key, value) {

  if (value === null || value === undefined) {
    return 'Chưa cập nhật';
  }

  if (key === 'indoor') {

    if (value === true) {
      return 'Trong nhà';
    }

    if (value === false) {
      return 'Ngoài trời';
    }
  }

  if (typeof value === 'boolean') {
    return value ? 'Có' : 'Không';
  }

  if (Array.isArray(value)) {
    return value.join(', ');
  }

  if (typeof value === 'object') {
    return JSON.stringify(value);
  }

  return String(value);
}

// Nút yêu thích sử dụng API có sẵn
function FavoriteCourtButton({ courtId }) {

  const { user, isAuthenticated } = useAuth();

  const { showToast } = useToast();

  const [isFav, setIsFav] = useState(false);

  const [favoriteLoading, setFavoriteLoading] = useState(false);

  const [favoriteError, setFavoriteError] = useState(false);

  useEffect(() => {

    let active = true;

    setIsFav(false);
    setFavoriteError(false);

    if (!user) {

      setFavoriteLoading(false);

      return () => {
        active = false;
      };
    }

    setFavoriteLoading(true);

    favoriteService.checkFavorite('COURT', courtId)

      .then((response) => {

        if (active) {
          setIsFav(Boolean(response?.favorited));
        }

      })

      .catch(() => {

        if (active) {
          setFavoriteError(true);
        }

      })

      .finally(() => {

        if (active) {
          setFavoriteLoading(false);
        }

      });

    return () => {
      active = false;
    };

  }, [courtId, user]);

  // Thêm hoặc bỏ yêu thích sân
  const handleToggleFavorite = async () => {

    if (!isAuthenticated) {

      showToast(
        'Vui lòng đăng nhập để lưu sân yêu thích.',
        'warning'
      );

      return;
    }

    setFavoriteLoading(true);

    try {

      // Kiểm tra lại trạng thái nếu lần tải trước bị lỗi
      let currentFavorite = isFav;

      if (favoriteError) {

        const response = await favoriteService.checkFavorite(
          'COURT',
          courtId
        );

        currentFavorite = Boolean(response?.favorited);

        setFavoriteError(false);
      }

      if (currentFavorite) {

        await favoriteService.deleteFavoriteByTarget(
          'COURT',
          courtId
        );

        setIsFav(false);

        showToast('Đã bỏ yêu thích sân.', 'info');

      } else {

        await favoriteService.addFavorite(
          'COURT',
          courtId
        );

        setIsFav(true);

        showToast(
          'Đã thêm sân vào yêu thích!',
          'success'
        );

      }

    } catch (err) {

      showToast(
        err.message || 'Không thể cập nhật yêu thích.',
        'error'
      );

    } finally {

      setFavoriteLoading(false);

    }
  };

  return (

    <button

      type="button"

      className={`btn ${
        isFav ? 'btn-danger' : 'btn-secondary'
      }`}

      disabled={favoriteLoading}

      onClick={handleToggleFavorite}

      style={{
        display: 'flex',
        alignItems: 'center',
        gap: '8px'
      }}

    >

      <Heart
        size={18}
        fill={isFav ? 'currentColor' : 'none'}
      />

      {favoriteLoading

        ? 'Đang xử lý...'

        : isFav

          ? 'Đã yêu thích'

          : 'Yêu thích'

      }

    </button>

  );
}

export function CourtDetailPage() {

  const { id } = useParams();
  const [searchParams] = useSearchParams();

  const requestedDate = searchParams.get('date') || '';

  const requestedTime = searchParams.get('time') || '';

  const preferredDate = getPreferredDate(requestedDate);

  const {
    user,
    isAuthenticated,
    isCustomer,
    loading: authLoading
  } = useAuth();

  const navigate = useNavigate();

  const { showToast } = useToast();

  // Dữ liệu sân
  const [court, setCourt] = useState(null);

  // Trạng thái giao diện
  const [loading, setLoading] = useState(true);

  const [error, setError] = useState('');

  const [errorStatus, setErrorStatus] = useState(null);

  const [retry, setRetry] = useState(0);

  // Ngày muốn đặt sân
  const [selectedDate, setSelectedDate] = useState(preferredDate);

  // Hình ảnh đang hiển thị
  const [selectedImage, setSelectedImage] = useState(0);

  // Dữ liệu lịch sân theo ngày
const [availabilityResult, setAvailabilityResult] =
  useState(null);

// Danh sách ID khung giờ đã chọn
const [selectedSlotIds, setSelectedSlotIds] =
  useState([]);
// Lưu các khung giờ được truyền về từ Checkout
const restoreSelectionRef = useRef({
  courtId: id,
  date: requestedDate,
  slotIds: searchParams.getAll('slot')
});

// Làm mới lịch sân
const [availabilityRetry, setAvailabilityRetry] =
  useState(0);
  // Cập nhật ngày khi thay đổi sân hoặc URL
useEffect(() => {

  setSelectedDate(preferredDate);

}, [id, preferredDate]);

// Giờ mong muốn chưa phải khung giờ đã được đặt
const preferredTime =
  selectedDate === requestedDate &&
  /^(?:[01]\d|2[0-3]):[0-5]\d$/.test(requestedTime)
    ? requestedTime
    : '';

  // Lấy thông tin chi tiết sân từ Backend
  useEffect(() => {

    let active = true;

    setLoading(true);

    setError('');

    setErrorStatus(null);

    setCourt(null);

    setSelectedImage(0);

    publicCourtService.getById(id)

      .then((data) => {

        if (active) {
          setCourt(data);
        }

      })

      .catch((err) => {

        if (active) {

          setError(
            err.message || 'Không thể tải thông tin sân.'
          );

          setErrorStatus(err.status);

        }

      })

      .finally(() => {

        if (active) {
          setLoading(false);
        }

      });

    return () => {
      active = false;
    };

  }, [id, retry]);

  // Xác định dữ liệu lịch thuộc đúng sân và ngày đang chọn
const availabilityKey = JSON.stringify([
  id,
  selectedDate,
  availabilityRetry,
  retry
]);

const loadedCourtId = court?._id;

// Lấy lịch sân thật từ Backend
useEffect(() => {

  let active = true;

  // Xóa dữ liệu và lựa chọn của lần tải trước
  setAvailabilityResult(null);

  setSelectedSlotIds([]);

  // Chỉ tải lịch khi thông tin sân đã được tải
  if (
    loading ||
    loadedCourtId !== id ||
    !selectedDate
  ) {

    return () => {
      active = false;
    };
  }

  publicCourtService
    .getAvailability(id, selectedDate)

    .then((data) => {

  if (active) {

    setAvailabilityResult({
      key: availabilityKey,
      slots: data.slots,
      error: ''
    });

    // Khôi phục các khung giờ đã chọn từ Checkout
    const savedSelection = restoreSelectionRef.current;

    if (
      savedSelection &&
      savedSelection.courtId === id &&
      savedSelection.date === selectedDate
    ) {

      const validSlotIds = data.slots

        .filter((slot) =>
          savedSelection.slotIds.includes(slot.id) &&
          canSelectSlot(slot)
        )

        .map((slot) => slot.id);

      setSelectedSlotIds(validSlotIds);

    }

    // Chỉ khôi phục một lần
    restoreSelectionRef.current = null;

  }

})

    .catch((err) => {

      if (active) {

        setAvailabilityResult({
          key: availabilityKey,
          slots: [],
          error:
            err.message ||
            'Không thể tải lịch sân.'
        });

      }

    });

  // Không sử dụng kết quả cũ nếu đã đổi ngày hoặc đổi sân
  return () => {
    active = false;
  };

}, [
  id,
  loadedCourtId,
  selectedDate,
  loading,
  availabilityKey
]);

// Chỉ sử dụng kết quả thuộc đúng lần truy vấn hiện tại
const currentAvailability =
  !loading &&
  loadedCourtId === id &&
  availabilityResult?.key === availabilityKey
    ? availabilityResult
    : null;

const slots = currentAvailability?.slots ?? [];

const slotsError = currentAvailability?.error || '';

const slotsLoading =
  Boolean(selectedDate) && !currentAvailability;

// Lấy danh sách khung giờ hợp lệ đang được chọn
const selectedSlots = slots.filter((slot) =>

  selectedSlotIds.includes(slot.id) &&
  canSelectSlot(slot)

);

// Tính tổng số tiền dự kiến
const totalAmount = selectedSlots.reduce(
  (sum, slot) => sum + slot.price,
  0
);

// Đếm số khung giờ còn trống
const availableCount =
  slots.filter(canSelectSlot).length;

// Xử lý chọn và bỏ chọn khung giờ
const handleSlotClick = (slot) => {

  if (
    slotsLoading ||
    slotsError ||
    !canSelectSlot(slot)
  ) {
    return;
  }

  setSelectedSlotIds((previous) => {

    if (previous.includes(slot.id)) {

      return previous.filter(
        (slotId) => slotId !== slot.id
      );

    }

    return [...previous, slot.id];

  });
};

// Xử lý khi người dùng thay đổi ngày
const handleDateChange = (e) => {

  const value = e.target.value;

  restoreSelectionRef.current = null;

  setSelectedSlotIds([]);

  setSelectedDate(
    value ? getPreferredDate(value) : ''
  );
};

// Làm mới lịch sân
const handleRefreshAvailability = () => {

  restoreSelectionRef.current = null;

  setSelectedSlotIds([]);

  setAvailabilityRetry(
    (previous) => previous + 1
  );
};
// Xử lý khi người dùng tiến hành đặt sân
const handleProceedToCheckout = () => {

  if (authLoading || slotsLoading || slotsError) {
    return;
  }

  if (!selectedDate || selectedSlots.length === 0) {

    showToast(
      'Vui lòng chọn ít nhất một khung giờ.',
      'warning'
    );

    return;
  }

  // Chỉ chuyển ID khung giờ và ngày đã chọn
  const params = new URLSearchParams();

  params.set('date', selectedDate);

  selectedSlots.forEach((slot) => {

    params.append('slot', slot.id);

  });

  const checkoutUrl =
    `/checkout/${encodeURIComponent(id)}?${params.toString()}`;

  // Khách chưa đăng nhập
    if (!isAuthenticated) {

      showToast(
        'Vui lòng đăng nhập để tiếp tục đặt sân.',
        'warning'
      );

      navigate(
        `/login?redirect=${encodeURIComponent(checkoutUrl)}`
      );

      return;
    }

    // Kiểm tra quyền khách hàng
    if (!isCustomer) {

      showToast(
        'Tài khoản không có quyền đặt sân.',
        'warning'
      );

      return;
    }

    // Chuyển sang trang xác nhận đặt sân
    navigate(checkoutUrl);
  };

  // Đang tải dữ liệu
  if (loading) {

    return (

      <div style={{
        textAlign: 'center',
        padding: '80px'
      }}>

        Đang tải thông tin sân thể thao...

      </div>

    );
  }

  // Xử lý lỗi API
  if (error || !court) {

    const notFound =
      errorStatus === 404 || errorStatus === 400;

    return (

      <div
        className="container"
        style={{ padding: '60px 0' }}
      >

        <EmptyState

          title={
            notFound

              ? 'Không tìm thấy sân thể thao'

              : 'Không thể tải thông tin sân'
          }

          description={
            error || 'Sân không tồn tại hoặc không còn hoạt động.'
          }

          action={

            <div style={{
              display: 'flex',
              justifyContent: 'center',
              gap: '12px',
              flexWrap: 'wrap'
            }}>

              {!notFound && (

                <button

                  className="btn btn-primary btn-sm"

                  onClick={() => setRetry(n => n + 1)}

                >

                  Thử lại

                </button>

              )}

              <Link
                to="/search"
                className="btn btn-secondary btn-sm"
              >

                Tìm sân khác

              </Link>

            </div>

          }

        />

      </div>

    );
  }

  // Dữ liệu cơ sở
  const facility = court.facility;

  const category = court.category;

  const attributes = court.attributes ?? {};

  const operatingHours = court.operatingHours;

  const priceRules = court.priceRules ?? [];

  const timeSlots = operatingHours?.timeSlots ?? [];

  // Ưu tiên ảnh sân, sau đó ảnh cơ sở
  const images = court.images?.length > 0

    ? court.images

    : facility?.images ?? [];

  // Ảnh dự phòng khi chưa tải ảnh lên
  const fallbackImage =
    'https://images.unsplash.com/photo-1574629810360-7efbbe195018?auto=format&fit=crop&w=1200&q=80';

  // Ghép địa chỉ đầy đủ
  const address = [

    facility?.address?.detail,

    facility?.address?.ward,

    facility?.address?.district,

    facility?.address?.province

  ].filter(Boolean).join(', ');

  // Tên môn thể thao
  const sportName = category?.name || 'Thể thao';

  // Tọa độ GeoJSON
  const coordinates = facility?.location?.coordinates;

  const hasCoordinates =

    Array.isArray(coordinates) &&

    coordinates.length === 2 &&

    coordinates.every(
      value => typeof value === 'number' &&
      Number.isFinite(value)
    );

  return (

    <div style={{ padding: '32px 0 64px' }}>

      <div className="container">

        {/* BREADCRUMB */}
        <div style={{
          display: 'flex',
          alignItems: 'center',
          flexWrap: 'wrap',
          gap: '8px',
          fontSize: '0.85rem',
          color: 'var(--sb-text-muted)',
          marginBottom: '20px'
        }}>

          <Link to="/">
            Trang chủ
          </Link>

          <span>/</span>

          <Link to="/courts">
            Sân thể thao
          </Link>

          <span>/</span>

          {category?.code && (

            <>

              <Link to={`/sports/${category.code.toLowerCase()}`}>

                {sportName}

              </Link>

              <span>/</span>

            </>

          )}

          <span style={{
            color: 'var(--sb-text-primary)',
            fontWeight: 600
          }}>

            {court.name}

          </span>

        </div>

        {/* HÌNH ẢNH SÂN */}
        <div style={{
          height: 'clamp(220px, 35vw, 360px)',
          borderRadius: 'var(--sb-radius-xl)',
          overflow: 'hidden',
          position: 'relative',
          marginBottom: '16px'
        }}>

          <img

            src={resolveAssetUrl(
              images[selectedImage],
              fallbackImage
            )}

            alt={court.name}

            style={{
              width: '100%',
              height: '100%',
              objectFit: 'cover'
            }}

          />

          {/* Môn thể thao */}
          <div style={{
            position: 'absolute',
            top: '20px',
            left: '20px',
            backgroundColor: 'rgba(23,43,37,0.9)',
            color: '#FFFFFF',
            padding: '8px 16px',
            borderRadius: 'var(--sb-radius-md)',
            display: 'flex',
            alignItems: 'center',
            gap: '8px',
            fontSize: '0.875rem'
          }}>

            <Trophy size={16} />

            {sportName}

          </div>

          {/* Không gian sân */}
          {typeof attributes.indoor === 'boolean' && (

            <div style={{
              position: 'absolute',
              bottom: '20px',
              left: '20px',
              backgroundColor: 'rgba(23,43,37,0.9)',
              color: '#FFFFFF',
              padding: '8px 16px',
              borderRadius: 'var(--sb-radius-md)',
              fontSize: '0.875rem',
              display: 'flex',
              alignItems: 'center',
              gap: '8px'
            }}>

              <Sun size={16} />

              {attributes.indoor
                ? 'Trong nhà'
                : 'Ngoài trời'
              }

            </div>

          )}

        </div>

        {/* Thông báo ảnh minh họa */}
        {images.length === 0 && (

          <p style={{
            fontSize: '0.75rem',
            color: 'var(--sb-text-muted)',
            marginBottom: '20px'
          }}>

            Hình ảnh minh họa. Sân chưa cập nhật hình ảnh.

          </p>

        )}

        {/* Danh sách ảnh nhỏ */}
        {images.length > 1 && (

          <div style={{
            display: 'flex',
            gap: '12px',
            overflowX: 'auto',
            marginBottom: '28px'
          }}>

            {images.map((image, index) => (

              <button

                key={index}

                type="button"

                aria-label={`Xem ảnh ${index + 1}`}

                onClick={() => setSelectedImage(index)}

                style={{
                  width: '110px',
                  height: '75px',
                  flexShrink: 0,
                  padding: 0,
                  overflow: 'hidden',
                  borderRadius: '8px',
                  border: selectedImage === index

                    ? '2px solid var(--sb-primary-600)'

                    : '2px solid transparent'
                }}

              >

                <img

                  src={resolveAssetUrl(image, fallbackImage)}

                  alt={`${court.name} - ảnh ${index + 1}`}

                  style={{
                    width: '100%',
                    height: '100%',
                    objectFit: 'cover'
                  }}

                />

              </button>

            ))}

          </div>

        )}

        {/* TÊN SÂN VÀ THÔNG TIN CƠ BẢN */}
        <div style={{
          display: 'flex',
          flexWrap: 'wrap',
          alignItems: 'start',
          justifyContent: 'space-between',
          gap: '20px',
          borderBottom: '1px solid var(--sb-border)',
          paddingBottom: '24px',
          marginBottom: '32px'
        }}>

          <div>

            {/* Trạng thái và đánh giá */}
            <div style={{
              display: 'flex',
              alignItems: 'center',
              flexWrap: 'wrap',
              gap: '12px',
              marginBottom: '12px'
            }}>

              <span className="badge badge-success">

                Đang hoạt động

              </span>

              <div style={{
                display: 'flex',
                alignItems: 'center',
                gap: '6px',
                fontSize: '0.85rem',
                color: 'var(--sb-warning)'
              }}>

                <Star size={16} fill="currentColor" />

                <span style={{
                  fontWeight: 600,
                  color: 'var(--sb-text-primary)'
                }}>

                  {facility?.reviewCount > 0

                    ? `Cơ sở: ${Number(
                        facility.avgRating
                      ).toFixed(1)}/5`

                    : 'Cơ sở chưa có đánh giá'

                  }

                </span>

                {facility?.reviewCount > 0 && (

                  <span style={{
                    color: 'var(--sb-text-muted)'
                  }}>

                    ({facility.reviewCount} đánh giá)

                  </span>

                )}

              </div>

            </div>

            <h1 style={{
              fontSize: '2rem',
              marginBottom: '12px'
            }}>

              {court.name}

            </h1>

            {/* Tên cơ sở */}
            <div style={{
              display: 'flex',
              alignItems: 'center',
              gap: '8px',
              marginBottom: '8px'
            }}>

              <Building2
                size={17}
                color="var(--sb-primary-600)"
              />

              <Link

                to={`/facilities/${court.facilityId}`}

                style={{
                  fontWeight: 600,
                  color: 'var(--sb-primary-700)'
                }}

              >

                {facility?.name || 'Cơ sở thể thao'}

              </Link>

            </div>

            {/* Địa chỉ */}
            <div style={{
              display: 'flex',
              alignItems: 'center',
              gap: '8px',
              color: 'var(--sb-text-secondary)',
              fontSize: '0.9rem'
            }}>

              <MapPin size={16} />

              {address || 'Chưa cập nhật địa chỉ'}

            </div>

          </div>

          {/* YÊU THÍCH */}
          <FavoriteCourtButton

            key={`${id}-${user?.id || 'guest'}`}

            courtId={id}

          />

        </div>

        {/* BỐ CỤC HAI CỘT */}
        <div

          className="court-content-grid"

          style={{
            display: 'grid',
            gridTemplateColumns: 'minmax(0, 2fr) minmax(0, 1fr)',
            gap: '32px',
            alignItems: 'start'
          }}

        >

          {/* CỘT TRÁI */}
          <div>

            {/* THÔNG TIN CHI TIẾT SÂN */}
            <div
              className="card"
              style={{
                padding: '24px',
                marginBottom: '24px'
              }}
            >

              <h3 style={{ marginBottom: '16px' }}>

                Thông tin sân thể thao

              </h3>

              <p style={{
                lineHeight: 1.6,
                marginBottom: '24px'
              }}>

                {court.description || 'Chưa cập nhật mô tả sân.'}

              </p>

              <div style={{
                display: 'grid',
                gridTemplateColumns:
                  'repeat(auto-fit, minmax(min(100%, 180px), 1fr))',
                gap: '20px'
              }}>

                {/* Môn thể thao */}
                <div style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: '12px'
                }}>

                  <Trophy
                    size={20}
                    color="var(--sb-primary-600)"
                  />

                  <div>

                    <div style={{
                      fontSize: '0.8rem',
                      color: 'var(--sb-text-muted)'
                    }}>

                      Môn thể thao

                    </div>

                    <strong>{sportName}</strong>

                  </div>

                </div>

                {/* Sức chứa */}
                <div style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: '12px'
                }}>

                  <Users
                    size={20}
                    color="var(--sb-primary-600)"
                  />

                  <div>

                    <div style={{
                      fontSize: '0.8rem',
                      color: 'var(--sb-text-muted)'
                    }}>

                      Sức chứa tối đa

                    </div>

                    <strong>

                      {court.capacity != null

                        ? `${court.capacity} người`

                        : 'Chưa cập nhật'

                      }

                    </strong>

                  </div>

                </div>

                {/* Thuộc tính thực tế trong MongoDB */}
                {Object.entries(attributes).map(([key, value]) => (

                  <div

                    key={key}

                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      gap: '12px'
                    }}

                  >

                    <ShieldCheck
                      size={20}
                      color="var(--sb-primary-600)"
                    />

                    <div>

                      <div style={{
                        fontSize: '0.8rem',
                        color: 'var(--sb-text-muted)'
                      }}>

                        {attributeLabels[key] || key}

                      </div>

                      <strong>

                        {formatAttribute(key, value)}

                      </strong>

                    </div>

                  </div>

                ))}

              </div>

            </div>

            {/* GIỜ HOẠT ĐỘNG */}
            <div

              className="card"

              style={{
                padding: '24px',
                marginBottom: '24px'
              }}

            >

              <h3 style={{
                display: 'flex',
                alignItems: 'center',
                gap: '8px',
                marginBottom: '16px'
              }}>

                <Clock
                  size={20}
                  color="var(--sb-primary-600)"
                />

                Giờ hoạt động

              </h3>

              {!operatingHours || timeSlots.length === 0 ? (

                <p>Chưa cập nhật giờ hoạt động.</p>

              ) : (

                <>

                  <p style={{
                    color: 'var(--sb-text-secondary)',
                    fontSize: '0.875rem'
                  }}>

                    Lịch hoạt động: {

                      operatingHours.repeatMode === 'DAILY'

                        ? 'Hằng ngày'

                        : operatingHours.repeatMode || 'Chưa xác định'

                    }

                  </p>

                  {operatingHours.effectiveFrom && (

                    <p style={{ fontSize: '0.85rem' }}>

                      Hiệu lực từ:{' '}

                      {formatDate(operatingHours.effectiveFrom)}

                      {operatingHours.effectiveTo

                        ? ` đến ${formatDate(
                            operatingHours.effectiveTo
                          )}`

                        : ''

                      }

                    </p>

                  )}

                  <div style={{
                    display: 'grid',
                    gridTemplateColumns:
                      'repeat(auto-fit, minmax(140px, 1fr))',
                    gap: '12px',
                    marginTop: '16px'
                  }}>

                    {timeSlots.map((slot, index) => (

                      <div

                        key={index}

                        style={{
                          padding: '14px',
                          border: '1px solid var(--sb-border)',
                          borderRadius: 'var(--sb-radius-md)',
                          textAlign: 'center'
                        }}

                      >

                        <Clock
                          size={18}
                          color="var(--sb-primary-600)"
                        />

                        <div style={{
                          fontWeight: 700,
                          marginTop: '6px'
                        }}>

                          {slot.startTime} - {slot.endTime}

                        </div>

                      </div>

                    ))}

                  </div>

                  <p style={{
                    fontSize: '0.8rem',
                    color: 'var(--sb-text-muted)',
                    marginTop: '16px',
                    marginBottom: 0
                  }}>

                    Đây là cấu hình giờ mở cửa,
                    không phải danh sách giờ còn trống.

                  </p>

                </>

              )}

            </div>

            {/* BẢNG GIÁ THUÊ SÂN */}
            <div

              className="card"

              style={{
                padding: '24px',
                marginBottom: '24px'
              }}

            >

              <h3 style={{ marginBottom: '16px' }}>

                Bảng giá thuê sân

              </h3>

              {priceRules.length === 0 ? (

                <p>Chưa có bảng giá thuê sân.</p>

              ) : (

                <div style={{ overflowX: 'auto' }}>

                  <table style={{
                    width: '100%',
                    borderCollapse: 'collapse',
                    fontSize: '0.85rem',
                    textAlign: 'left',
                    minWidth: '500px'
                  }}>

                    <thead>

                      <tr style={{
                        backgroundColor: 'var(--sb-background)'
                      }}>

                        {[
                          'Quy tắc giá',
                          'Ngày áp dụng',
                          'Khung giờ',
                          'Giá/slot'
                        ].map(label => (

                          <th

                            key={label}

                            style={{ padding: '12px' }}

                          >

                            {label}

                          </th>

                        ))}

                      </tr>

                    </thead>

                    <tbody>

                      {priceRules.map((rule, index) => (

                        <tr

                          key={rule.id || index}

                          style={{
                            borderBottom:
                              '1px solid var(--sb-border)'
                          }}

                        >

                          {/* Tên và hiệu lực bảng giá */}
                          <td style={{ padding: '12px' }}>

                            <strong>

                              {rule.name || 'Giá thuê sân'}

                            </strong>

                            {rule.validFrom && (

                              <div style={{
                                fontSize: '0.75rem',
                                color: 'var(--sb-text-muted)',
                                marginTop: '4px'
                              }}>

                                Từ {formatDate(rule.validFrom)}

                                {rule.validTo

                                  ? ` đến ${formatDate(
                                      rule.validTo
                                    )}`

                                  : ''

                                }

                              </div>

                            )}

                          </td>

                          {/* Ngày áp dụng */}
                          <td style={{ padding: '12px' }}>

                            {rule.specificDates?.length > 0

                              ? rule.specificDates
                                  .map(date => formatDate(date))
                                  .join(', ')

                              : rule.daysOfWeek?.length > 0

                                ? rule.daysOfWeek
                                    .map(day => getDayName(day))
                                    .join(', ')

                                : 'Không giới hạn thứ'

                            }

                          </td>

                          {/* Khung giờ áp dụng */}
                          <td style={{ padding: '12px' }}>

                            {rule.startTime && rule.endTime

                              ? `${rule.startTime} - ${rule.endTime}`

                              : 'Chưa xác định'

                            }

                          </td>

                          {/* Giá thuê */}
                          <td style={{
                            padding: '12px',
                            fontWeight: 700,
                            color: 'var(--sb-primary-700)',
                            whiteSpace: 'nowrap'
                          }}>

                            {rule.pricePerSlot != null

                              ? formatCurrency(rule.pricePerSlot)

                              : 'Chưa cập nhật'

                            }

                          </td>

                        </tr>

                      ))}

                    </tbody>

                  </table>

                </div>

              )}

              <p style={{
                fontSize: '0.8rem',
                color: 'var(--sb-text-muted)',
                marginTop: '16px',
                marginBottom: 0
              }}>

                Giá thực tế phụ thuộc vào ngày, giờ và
                quy tắc giá được áp dụng khi đặt sân.

              </p>

            </div>
            
            {/* CHỌN NGÀY VÀ KIỂM TRA LỊCH */}
            <div
              className="card"
              style={{
                padding: '24px',
                marginBottom: '24px'
              }}
            >

              {/* Tiêu đề */}
              <div style={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                flexWrap: 'wrap',
                gap: '12px',
                marginBottom: '20px'
              }}>

                <h3 style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: '8px',
                  margin: 0
                }}>

                  <Calendar
                    size={20}
                    color="var(--sb-primary-600)"
                  />

                  Chọn ngày và khung giờ

                </h3>

                <span className="badge badge-info">

                  Có thể chọn nhiều khung giờ

                </span>

              </div>

              {/* Chọn ngày */}
              <div style={{
                display: 'flex',
                alignItems: 'flex-end',
                flexWrap: 'wrap',
                gap: '12px',
                marginBottom: '20px'
              }}>

                <div>

                  <label
                    htmlFor="court-booking-date"
                    className="form-label"
                  >

                    Ngày muốn đặt sân

                  </label>

                  <input

                    id="court-booking-date"

                    type="date"

                    className="form-control"

                    min={getToday()}

                    value={selectedDate}

                    onChange={handleDateChange}

                    style={{
                      width: '220px',
                      maxWidth: '100%'
                    }}

                  />

                </div>

                <button

                  type="button"

                  className="btn btn-secondary btn-sm"

                  disabled={!selectedDate || slotsLoading}

                  onClick={handleRefreshAvailability}

                >

                  {slotsLoading
                    ? 'Đang tải...'
                    : 'Làm mới lịch'}

                </button>

              </div>

              {/* Ngày đã chọn */}
              {selectedDate && (

                <p style={{
                  fontSize: '0.875rem',
                  color: 'var(--sb-text-secondary)',
                  marginBottom: '12px'
                }}>

                  Ngày đã chọn: {formatDate(selectedDate)}

                </p>

              )}

              {/* Giữ giờ mong muốn từ trang tìm kiếm */}
              {preferredTime && (

                <p style={{
                  fontSize: '0.85rem',
                  color: 'var(--sb-text-secondary)'
                }}>

                  Giờ mong muốn: {preferredTime}.
                  Vui lòng chọn khung giờ phù hợp bên dưới.

                </p>

              )}

              {/* Chú thích trạng thái */}
              <div style={{
                display: 'flex',
                flexWrap: 'wrap',
                gap: '14px',
                padding: '14px',
                borderRadius: '8px',
                backgroundColor: 'var(--sb-background)',
                marginBottom: '20px'
              }}>

                {Object.entries(slotStatusConfig)
                  .map(([status, config]) => (

                    <div

                      key={status}

                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        gap: '6px',
                        fontSize: '0.75rem'
                      }}

                    >

                      <span style={{
                        width: '14px',
                        height: '14px',
                        borderRadius: '4px',
                        backgroundColor: config.background,
                        border: `1px solid ${config.border}`
                      }}/>

                      {config.label}

                    </div>

                  ))}

              </div>

              {/* Kết quả kiểm tra lịch sân */}
              {!selectedDate ? (

                <div style={{
                  padding: '32px',
                  textAlign: 'center',
                  color: 'var(--sb-text-muted)'
                }}>

                  Vui lòng chọn ngày muốn đặt sân.

                </div>

              ) : slotsLoading ? (

                <div style={{
                  padding: '32px',
                  textAlign: 'center'
                }}>

                  Đang kiểm tra lịch sân trống...

                </div>

              ) : slotsError ? (

                <div style={{
                  padding: '24px',
                  textAlign: 'center',
                  borderRadius: '8px',
                  backgroundColor: 'var(--sb-danger-bg)'
                }}>

                  <strong style={{
                    color: '#B91C1C'
                  }}>

                    Không thể tải lịch sân

                  </strong>

                  <p style={{
                    fontSize: '0.875rem',
                    marginTop: '8px'
                  }}>

                    {slotsError}

                  </p>

                  <button

                    type="button"

                    className="btn btn-secondary btn-sm"

                    onClick={handleRefreshAvailability}

                  >

                    Thử lại

                  </button>

                </div>

              ) : slots.length === 0 ? (

                <div style={{
                  padding: '32px',
                  textAlign: 'center',
                  color: 'var(--sb-text-muted)'
                }}>

                  Sân chưa có khung giờ hoạt động
                  vào ngày đã chọn.

                </div>

              ) : (

                <>

                  {/* Tổng số khung giờ */}
                  <div style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    flexWrap: 'wrap',
                    gap: '10px',
                    fontSize: '0.85rem',
                    marginBottom: '16px'
                  }}>

                    <span style={{
                      color: 'var(--sb-primary-700)',
                      fontWeight: 600
                    }}>

                      {availableCount}/{slots.length}
                      {' '}khung giờ còn trống

                    </span>

                    <span>

                      Đã chọn: {selectedSlots.length}

                    </span>

                  </div>

                  {/* Danh sách khung giờ */}
                  <div style={{
                    display: 'grid',
                    gridTemplateColumns:
                      'repeat(auto-fill, minmax(min(100%, 150px), 1fr))',
                    gap: '12px'
                  }}>

                    {slots.map((slot) => {

                      const selectable = canSelectSlot(slot);

                      const isSelected =
                        selectedSlots.some(
                          (item) => item.id === slot.id
                        );

                      const displayStatus = isSelected

                        ? 'SELECTED'

                        : selectable

                          ? 'AVAILABLE'

                          : slot.status === 'AVAILABLE'

                            ? 'BLOCKED'

                            : slot.status;

                      const config =
                        slotStatusConfig[displayStatus] ||
                        slotStatusConfig.BLOCKED;

                      return (

                        <button

                          key={slot.id}

                          type="button"

                          disabled={!selectable}

                          aria-pressed={isSelected}

                          onClick={() => handleSlotClick(slot)}

                          title={slot.reason || config.label}

                          style={{
                            padding: '16px 10px',
                            borderRadius: '8px',
                            border: `1.5px solid ${config.border}`,
                            backgroundColor: config.background,
                            color: config.color,
                            textAlign: 'center',
                            cursor: selectable
                              ? 'pointer'
                              : 'not-allowed',
                            opacity: 1,
                            transition: 'all 0.2s ease',
                            overflowWrap: 'anywhere'
                          }}

                        >

                          {/* Khung giờ */}
                          <div style={{
                            fontSize: '0.95rem',
                            fontWeight: 700,
                            marginBottom: '6px'
                          }}>

                            {slot.start} - {slot.end}

                          </div>

                          {/* Giá thuê */}
                          <div style={{
                            fontSize: '0.8rem',
                            fontWeight: 600,
                            marginBottom: '6px'
                          }}>

                            {slot.price != null

                              ? formatCurrency(slot.price)

                              : 'Chưa có giá'

                            }

                          </div>

                          {/* Trạng thái */}
                          <div style={{
                            fontSize: '0.75rem',
                            fontWeight: 500
                          }}>

                            {isSelected && (
                              <CheckCircle
                                size={13}
                                style={{
                                  verticalAlign: 'middle',
                                  marginRight: '4px'
                                }}
                              />
                            )}

                            {config.label}

                          </div>

                          {/* Lý do không thể đặt */}
                          {!selectable && slot.reason && (

                            <div style={{
                              fontSize: '0.7rem',
                              marginTop: '8px',
                              lineHeight: 1.4
                            }}>

                              {slot.reason}

                            </div>

                          )}

                        </button>

                      );

                    })}

                  </div>

                  {availableCount === 0 && (

                    <p style={{
                      marginTop: '16px',
                      color: 'var(--sb-text-secondary)',
                      fontSize: '0.85rem'
                    }}>

                      Không có khung giờ có thể đặt
                      trong ngày này. Vui lòng chọn ngày khác.

                    </p>

                  )}

                </>

              )}

              {/* Ghi chú */}
              <div style={{
                display: 'flex',
                alignItems: 'flex-start',
                gap: '10px',
                padding: '14px',
                marginTop: '20px',
                borderRadius: '8px',
                backgroundColor: 'var(--sb-background)',
                fontSize: '0.8rem',
                lineHeight: 1.6
              }}>

                <Info
                  size={18}
                  color="var(--sb-primary-600)"
                  style={{ flexShrink: 0 }}
                />

                <div>

                  Bạn có thể chọn nhiều khung giờ còn trống.
                  Nhấn lại vào khung giờ đang chọn để bỏ chọn.

                  <br />

                  Lịch sân và giá thuê được lấy từ hệ thống.
                  Việc lựa chọn chưa tạo đơn hoặc giữ chỗ.

                </div>

              </div>

            </div>

            {/* ĐÁNH GIÁ */}
            <div
              className="card"
              style={{ padding: '24px' }}
            >

              <h3 style={{
                display: 'flex',
                alignItems: 'center',
                gap: '8px',
                marginBottom: '12px'
              }}>

                <MessageSquare size={20} />

                Đánh giá

              </h3>

              <p style={{
                fontSize: '0.875rem',
                color: 'var(--sb-text-secondary)'
              }}>

                Danh sách đánh giá thực tế
                sẽ được cập nhật sau.

              </p>

            </div>

          </div>

          {/* CỘT PHẢI */}
          <aside>

            {/* THÔNG TIN ĐẶT SÂN */}
            <div

              className="card court-booking-summary"

              style={{
                padding: '24px',
                marginBottom: '24px'
              }}

            >

              <h3 style={{ marginBottom: '16px' }}>

                Thông tin đặt sân

              </h3>

              <div style={{
                backgroundColor: 'var(--sb-background)',
                padding: '16px',
                borderRadius: '8px',
                marginBottom: '20px'
              }}>

                <span style={{
                  fontSize: '0.8rem',
                  color: 'var(--sb-text-muted)'
                }}>

                  Giá thuê tham khảo

                </span>

                <div style={{
                  color: 'var(--sb-primary-700)',
                  fontSize: '1.5rem',
                  fontWeight: 800,
                  marginTop: '6px'
                }}>

                  {court.priceMin != null

                    ? formatCurrency(court.priceMin)

                    : 'Chưa cập nhật giá'

                  }

                  {court.priceMin != null && (

                    <span style={{
                      fontSize: '0.8rem',
                      fontWeight: 400
                    }}>

                      /slot

                    </span>

                  )}

                </div>

              </div>

              {/* Thông tin đã chọn */}
              {[
                ['Sân', court.name],
                ['Cơ sở', facility?.name],
                ['Môn thể thao', sportName],
                ['Ngày muốn đặt', formatDate(selectedDate)],

                ...(preferredTime
                  ? [['Giờ mong muốn', preferredTime]]
                  : []),

                [
                  'Số khung giờ đã chọn',
                  selectedSlots.length
                ],
              ].map(([label, value]) => (

                <div

                  key={label}

                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    gap: '12px',
                    marginBottom: '14px',
                    fontSize: '0.85rem'
                  }}

                >

                  <span style={{
                    color: 'var(--sb-text-muted)'
                  }}>

                    {label}

                  </span>

                  <strong style={{ textAlign: 'right' }}>

                    {value || 'Chưa cập nhật'}

                  </strong>

                </div>

              ))}

                {/* Danh sách khung giờ đã chọn */}
                <div style={{
                  marginTop: '16px',
                  marginBottom: '16px'
                }}>

                  <div style={{
                    fontSize: '0.85rem',
                    color: 'var(--sb-text-muted)',
                    marginBottom: '10px'
                  }}>

                    Khung giờ đã chọn:

                  </div>

                  {selectedSlots.length === 0 ? (

                    <div style={{
                      padding: '12px',
                      fontSize: '0.85rem',
                      color: 'var(--sb-text-muted)',
                      backgroundColor: 'var(--sb-background)',
                      borderRadius: '8px'
                    }}>

                      Chưa chọn khung giờ nào

                    </div>

                  ) : (

                    <div style={{
                      display: 'flex',
                      flexDirection: 'column',
                      gap: '8px'
                    }}>

                      {selectedSlots.map((slot) => (

                        <div

                          key={slot.id}

                          style={{
                            display: 'flex',
                            alignItems: 'center',
                            justifyContent: 'space-between',
                            flexWrap: 'wrap',
                            gap: '8px',
                            padding: '10px',
                            borderRadius: '8px',
                            backgroundColor: 'var(--sb-primary-50)'
                          }}

                        >

                          <div>

                            <div style={{
                              fontSize: '0.85rem',
                              fontWeight: 700,
                              color: 'var(--sb-primary-700)'
                            }}>

                              {slot.start} - {slot.end}

                            </div>

                            <div style={{
                              fontSize: '0.8rem',
                              marginTop: '4px'
                            }}>

                              {formatCurrency(slot.price)}

                            </div>

                          </div>

                          <button

                            type="button"

                            aria-label={`Bỏ chọn ${slot.start} - ${slot.end}`}

                            onClick={() => handleSlotClick(slot)}

                            style={{
                              border: 'none',
                              background: 'transparent',
                              color: '#DC2626',
                              cursor: 'pointer',
                              fontSize: '0.75rem',
                              fontWeight: 600
                            }}

                          >

                            Bỏ chọn

                          </button>

                        </div>

                      ))}

                    </div>

                  )}

                </div>

                {/* Tổng tiền dự kiến */}
                <div style={{
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  flexWrap: 'wrap',
                  gap: '12px',
                  borderTop: '1px solid var(--sb-border)',
                  paddingTop: '16px',
                  marginBottom: '16px'
                }}>

                  <strong style={{
                    fontSize: '0.95rem'
                  }}>

                    Tổng tiền dự kiến:

                  </strong>

                  <span style={{
                    fontSize: '1.4rem',
                    fontWeight: 800,
                    color: 'var(--sb-primary-700)'
                  }}>

                    {formatCurrency(totalAmount)}

                  </span>

                </div>

              <div style={{
                borderTop: '1px solid var(--sb-border)',
                paddingTop: '16px',
                marginTop: '16px'
              }}>

                <button

                  type="button"

                  className="btn btn-primary btn-lg"

                  disabled={
                    authLoading ||
                    slotsLoading ||
                    Boolean(slotsError) ||
                    selectedSlots.length === 0
                  }

                  onClick={handleProceedToCheckout}

                  style={{ width: '100%' }}

                >

                  Tiến hành đặt sân ({selectedSlots.length} slot)

                  <ArrowRight size={18} />

                </button>

                <p style={{
                  fontSize: '0.75rem',
                  color: 'var(--sb-text-muted)',
                  marginTop: '10px',
                  textAlign: 'center'
                }}>

                  Vui lòng chọn khung giờ muốn đặt.
                  Bạn sẽ được kiểm tra lại lịch sân và xác nhận
                  thông tin ở bước tiếp theo.

                </p>

              </div>

            </div>

            {/* THÔNG TIN CƠ SỞ */}
            <div

              className="card"

              style={{
                padding: '24px',
                marginBottom: '24px'
              }}

            >

              <h3 style={{ marginBottom: '16px' }}>

                Thông tin cơ sở

              </h3>

              <strong>

                {facility?.name}

              </strong>

              <p style={{
                fontSize: '0.85rem',
                lineHeight: 1.6,
                marginTop: '10px'
              }}>

                {address || 'Chưa cập nhật địa chỉ'}

              </p>

              <Link

                to={`/facilities/${court.facilityId}`}

                className="btn btn-secondary"

                style={{
                  width: '100%',
                  marginBottom: '12px'
                }}

              >

                Xem chi tiết cơ sở

              </Link>

              {hasCoordinates && (

                <a

                  href={`https://maps.google.com/?q=${coordinates[1]},${coordinates[0]}`}

                  target="_blank"

                  rel="noopener noreferrer"

                  className="btn btn-secondary"

                  style={{ width: '100%' }}

                >

                  <MapPin size={16} />

                  Xem vị trí trên bản đồ

                </a>

              )}

            </div>

            {/* TIỆN ÍCH CƠ SỞ */}
            <div

              className="card"

              style={{ padding: '24px' }}

            >

              <h3 style={{ marginBottom: '16px' }}>

                Tiện ích cơ sở

              </h3>

              {facility?.amenities?.length > 0 ? (

                <div style={{
                  display: 'flex',
                  flexDirection: 'column',
                  gap: '12px'
                }}>

                  {facility.amenities.map((amenity) => (

                    <div

                      key={amenity}

                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        gap: '8px',
                        fontSize: '0.875rem'
                      }}

                    >

                      <CheckCircle
                        size={16}
                        color="var(--sb-primary-600)"
                      />

                      {amenityLabels[amenity] || amenity}

                    </div>

                  ))}

                </div>

              ) : (

                <p style={{ fontSize: '0.875rem' }}>

                  Chưa cập nhật tiện ích.

                </p>

              )}

            </div>

          </aside>

        </div>

      </div>

      {/* RESPONSIVE */}
      <style>{`

        @media (max-width: 860px) {

          .court-content-grid {

            grid-template-columns: 1fr !important;

          }

        }

      `}</style>

    </div>

  );

}

export default CourtDetailPage;


import React, { useState, useEffect } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { publicFacilityService } from '../../services/publicFacilityService.js';
import { formatCurrency } from '../../utils/formatters.js';
import { resolveAssetUrl } from '../../utils/fileUploadHelper.js';
import { ROUTES } from '../../constants/routes.js';

import {
  Search,
  MapPin,
  Calendar,
  Clock,
  Trophy,
  Activity,
  Target,
  Zap,
  Star,
  ArrowRight
} from 'lucide-react';

// Cấu hình biểu tượng cho từng môn thể thao
const sportStyles = {
  FOOTBALL: {
    icon: Trophy,
    bg: '#E5F4EE',
    color: '#216B59'
  },
  BADMINTON: {
    icon: Activity,
    bg: '#EAF3FC',
    color: '#3478B8'
  },
  TENNIS: {
    icon: Target,
    bg: '#FFF5DF',
    color: '#C78319'
  },
  PICKLEBALL: {
    icon: Zap,
    bg: '#FFF3D9',
    color: '#D98E20'
  }
};

const districts = [
  'Hải Châu',
  'Sơn Trà',
  'Ngũ Hành Sơn',
  'Thanh Khê',
  'Cẩm Lệ',
  'Liên Chiểu'
];

// Lấy ngày hiện tại theo múi giờ Việt Nam
const getToday = () =>
  new Date().toLocaleDateString('sv-SE', {
    timeZone: 'Asia/Ho_Chi_Minh'
  });

// Chuyển tên tiện ích sang tiếng Việt
const formatAmenity = (amenity) => {
  const names = {
    PARKING: 'Bãi đỗ xe',
    CHANGING_ROOM: 'Phòng thay đồ',
    WIFI: 'Wi-Fi',
    RESTROOM: 'Nhà vệ sinh',
    CANTEEN: 'Căng tin',
    LIGHTING: 'Đèn chiếu sáng'
  };

  return names[amenity] || amenity;
};

export function HomePage() {
  const navigate = useNavigate();

  // Dữ liệu lấy từ Backend
  const [sports, setSports] = useState([]);
  const [featuredCourts, setFeaturedCourts] = useState([]);
  const [featuredFacilities, setFeaturedFacilities] = useState([]);

  // Trạng thái tải dữ liệu và lỗi
  const [loadingSports, setLoadingSports] = useState(true);
  const [loadingFacilities, setLoadingFacilities] = useState(true);
  const [loadingCourts, setLoadingCourts] = useState(true);

  const [sportError, setSportError] = useState('');
  const [facilityError, setFacilityError] = useState('');
  const [courtError, setCourtError] = useState('');

  // Dữ liệu bộ lọc tìm kiếm
  const [selectedSport, setSelectedSport] = useState('');
  const [selectedDistrict, setSelectedDistrict] = useState('');
  const [selectedDate, setSelectedDate] = useState(getToday);
  const [selectedTime, setSelectedTime] = useState('18:00');

  // Lấy danh mục môn thể thao từ MongoDB
  useEffect(() => {
    let active = true;

    publicFacilityService.getCategories()
      .then((categories) => {
        if (active) {
          setSports(categories);
        }
      })
      .catch((err) => {
        if (active) {
          setSportError(
            err.message || 'Không thể tải danh mục môn thể thao.'
          );
        }
      })
      .finally(() => {
        if (active) {
          setLoadingSports(false);
        }
      });

    return () => {
      active = false;
    };
  }, []);

  // Lấy cơ sở và danh sách sân từ Backend
  useEffect(() => {
    let active = true;

    const loadHomeData = async () => {
      try {
        // Lấy 3 cơ sở đã được duyệt
        const response = await publicFacilityService.getAll({
          page: 0,
          size: 3,
          sort: 'avgRating,desc'
        });

        if (!active) return;

        const facilities = response.data ?? [];

        setFeaturedFacilities(facilities);
        setLoadingFacilities(false);

        // Lấy danh sách sân thuộc các cơ sở đã tải
        const results = await Promise.allSettled(
          facilities.map((facility) =>
            publicFacilityService.getById(facility._id)
          )
        );

        if (!active) return;

        const courts = results
          .filter((result) => result.status === 'fulfilled')
          .flatMap((result) => {
            const facility = result.value;

            return (facility.courts ?? []).map((court) => ({
              ...court,
              facility: {
                _id: facility._id,
                name: facility.name,
                address: facility.address
              }
            }));
          });

        setFeaturedCourts(courts.slice(0, 4));

        if (results.some((result) => result.status === 'rejected')) {
          setCourtError('Không thể tải đầy đủ danh sách sân.');
        }

      } catch (err) {
        if (active) {
          setFacilityError(
            err.message || 'Không thể tải danh sách cơ sở.'
          );

          setCourtError(
            'Không thể tải danh sách sân thể thao.'
          );
        }
      } finally {
        if (active) {
          setLoadingFacilities(false);
          setLoadingCourts(false);
        }
      }
    };

    loadHomeData();

    return () => {
      active = false;
    };
  }, []);

  // Chuyển sang trang tìm kiếm sân
  const handleSearchSubmit = (e) => {
    e.preventDefault();

    const params = new URLSearchParams();

    if (selectedSport) {
      params.set('category', selectedSport);
    }

    if (selectedDistrict) {
      params.set('district', selectedDistrict);
    }

    if (selectedDate) {
      params.set('date', selectedDate);
    }

    if (selectedTime) {
      params.set('time', selectedTime);
    }

    navigate(`/search?${params.toString()}`);
  };

  return (
    <div>

      {/* 1. PHẦN GIỚI THIỆU TRANG CHỦ */}
      <section style={{
        position: 'relative',
        minHeight: '520px',
        backgroundImage: `linear-gradient(rgba(18,59,50,0.72), rgba(18,59,50,0.85)), url('https://images.unsplash.com/photo-1574629810360-7efbbe195018?auto=format&fit=crop&w=1920&q=80')`,
        backgroundSize: 'cover',
        backgroundPosition: 'center',
        color: '#FFFFFF',
        display: 'flex',
        alignItems: 'center',
        padding: '60px 0 80px'
      }}>
        <div className="container">

          <div style={{
            maxWidth: '640px',
            marginBottom: '32px'
          }}>

            <span style={{
              display: 'inline-block',
              padding: '6px 14px',
              backgroundColor: 'rgba(242,169,59,0.2)',
              color: 'var(--sb-accent-500)',
              borderRadius: 'var(--sb-radius-full)',
              fontSize: '0.8rem',
              fontWeight: 700,
              textTransform: 'uppercase',
              letterSpacing: '0.05em',
              marginBottom: '16px'
            }}>
              ⚽ Hệ thống đặt sân trực tuyến tại Đà Nẵng
            </span>

            <h1 style={{
              color: '#FFFFFF',
              fontSize: '2.5rem',
              fontWeight: 800,
              lineHeight: 1.2,
              marginBottom: '16px'
            }}>
              Tìm sân tập & giao lưu thể thao dễ dàng
            </h1>

            <p style={{
              color: 'rgba(255,255,255,0.85)',
              fontSize: '1.05rem',
              lineHeight: 1.6
            }}>
              Khám phá các sân bóng đá, cầu lông,
              tennis và pickleball. Tìm kiếm sân,
              xem giá thuê và lựa chọn khung giờ phù hợp.
            </p>

          </div>

          {/* Bộ lọc tìm kiếm nhanh */}
          <div className="card" style={{
            backgroundColor: '#FFFFFF',
            padding: '24px',
            boxShadow: 'var(--sb-shadow-lg)',
            borderRadius: 'var(--sb-radius-xl)'
          }}>

            <form
              onSubmit={handleSearchSubmit}
              style={{
                display: 'grid',
                gridTemplateColumns:
                  'repeat(auto-fit, minmax(160px, 1fr))',
                gap: '16px',
                alignItems: 'end'
              }}
            >

              {/* Môn thể thao */}
              <div>
                <label className="form-label"
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: '6px'
                  }}
                >
                  <Trophy
                    size={15}
                    color="var(--sb-primary-600)"
                  />
                  Môn thể thao
                </label>

                <select
                  className="form-control"
                  value={selectedSport}
                  onChange={(e) =>
                    setSelectedSport(e.target.value)
                  }
                >
                  <option value="">
                    Tất cả các môn
                  </option>

                  {sports.map((sport) => (
                    <option
                      key={sport._id}
                      value={sport._id}
                    >
                      {sport.name}
                    </option>
                  ))}

                </select>
              </div>

              {/* Khu vực */}
              <div>
                <label className="form-label"
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: '6px'
                  }}
                >
                  <MapPin
                    size={15}
                    color="var(--sb-primary-600)"
                  />
                  Khu vực quận
                </label>

                <select
                  className="form-control"
                  value={selectedDistrict}
                  onChange={(e) =>
                    setSelectedDistrict(e.target.value)
                  }
                >
                  <option value="">
                    Toàn thành phố
                  </option>

                  {districts.map((district) => (
                    <option
                      key={district}
                      value={district}
                    >
                      {district}
                    </option>
                  ))}
                </select>
              </div>

              {/* Ngày đặt sân */}
              <div>
                <label className="form-label"
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: '6px'
                  }}
                >
                  <Calendar
                    size={15}
                    color="var(--sb-primary-600)"
                  />
                  Ngày đặt
                </label>

                <input
                  type="date"
                  className="form-control"
                  min={getToday()}
                  value={selectedDate}
                  onChange={(e) =>
                    setSelectedDate(e.target.value)
                  }
                />
              </div>

              {/* Giờ đặt sân */}
              <div>
                <label className="form-label"
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: '6px'
                  }}
                >
                  <Clock
                    size={15}
                    color="var(--sb-primary-600)"
                  />
                  Giờ bắt đầu
                </label>

                <select
                  className="form-control"
                  value={selectedTime}
                  onChange={(e) =>
                    setSelectedTime(e.target.value)
                  }
                >
                  {Array.from({ length: 17 }, (_, i) => {
                    const hour =
                      `${String(i + 6).padStart(2, '0')}:00`;

                    return (
                      <option key={hour} value={hour}>
                        {hour}
                      </option>
                    );
                  })}
                </select>
              </div>

              {/* Nút tìm kiếm */}
              <div>
                <button
                  type="submit"
                  className="btn btn-primary"
                  style={{
                    width: '100%',
                    height: '44px'
                  }}
                >
                  <Search size={18} />
                  Tìm sân
                </button>
              </div>

            </form>
          </div>

        </div>
      </section>

      {/* 2. DANH MỤC MÔN THỂ THAO */}
      <section style={{ padding: '60px 0 30px' }}>
        <div className="container">

          <div style={{
            textAlign: 'center',
            marginBottom: '40px'
          }}>
            <h2 style={{ marginBottom: '8px' }}>
              Các bộ môn thể thao sôi động
            </h2>

            <p>
              Chọn bộ môn bạn quan tâm để khám phá
              danh sách sân tập đạt chuẩn
            </p>
          </div>

          {loadingSports ? (
            <p style={{ textAlign: 'center' }}>
              Đang tải danh mục môn thể thao...
            </p>
          ) : sportError ? (
            <p style={{
              textAlign: 'center',
              color: '#DC2626'
            }}>
              {sportError}
            </p>
          ) : sports.length === 0 ? (
            <p style={{ textAlign: 'center' }}>
              Chưa có môn thể thao đang hoạt động.
            </p>
          ) : (

            <div style={{
              display: 'grid',
              gridTemplateColumns:
                'repeat(auto-fit, minmax(220px, 1fr))',
              gap: '20px'
            }}>

              {sports.map((sport) => {

                const config =
                  sportStyles[sport.code] || {
                    icon: Trophy,
                    bg: '#E5F4EE',
                    color: '#216B59'
                  };

                const Icon = config.icon;

                return (
                  <Link
                    key={sport._id}
                    to={`/sports/${sport.code}`}
                    className="card card-hover"
                    style={{
                      padding: '24px',
                      display: 'flex',
                      alignItems: 'center',
                      gap: '16px',
                      textDecoration: 'none'
                    }}
                  >

                    <div style={{
                      width: '56px',
                      height: '56px',
                      borderRadius: '16px',
                      backgroundColor: config.bg,
                      color: config.color,
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                      flexShrink: 0
                    }}>
                      <Icon size={28} />
                    </div>

                    <div>
                      <h3 style={{
                        fontSize: '1.1rem',
                        margin: '0 0 4px',
                        color: 'var(--sb-text-primary)'
                      }}>
                        {sport.name}
                      </h3>

                      <div style={{
                        fontSize: '0.825rem',
                        color: 'var(--sb-text-muted)'
                      }}>
                        Khám phá danh sách sân
                      </div>
                    </div>

                  </Link>
                );
              })}

            </div>
          )}

        </div>
      </section>

      {/* 3. DANH SÁCH SÂN NỔI BẬT */}
      <section style={{ padding: '40px 0' }}>
        <div className="container">

          <div style={{
            display: 'flex',
            flexWrap: 'wrap',
            gap: '16px',
            alignItems: 'center',
            justifyContent: 'space-between',
            marginBottom: '32px'
          }}>
            <div>
              <h2 style={{ marginBottom: '6px' }}>
                Sân thể thao nổi bật
              </h2>

              <p>
                Khám phá các sân thể thao đang hoạt động
                tại các cơ sở được kiểm duyệt
              </p>
            </div>

            <Link
                to={ROUTES.COURTS}
                className="btn btn-outline-primary btn-sm"
              >
                Xem tất cả sân
                <ArrowRight size={16} />
          </Link>
          </div>

          {courtError && (
            <p style={{ color: '#DC2626' }}>
              {courtError}
            </p>
          )}

          {loadingCourts ? (
            <p style={{ textAlign: 'center' }}>
              Đang tải danh sách sân...
            </p>
          ) : featuredCourts.length === 0 ? (
            !courtError && (
              <p style={{ textAlign: 'center' }}>
                Chưa có sân thể thao đang hoạt động.
              </p>
            )
          ) : (

            <div style={{
              display: 'grid',
              gridTemplateColumns:
                'repeat(auto-fill, minmax(280px, 1fr))',
              gap: '24px'
            }}>

              {featuredCourts.map((court) => (

                <div
                  key={court._id}
                  className="card card-hover"
                  style={{ padding: 0, overflow: 'hidden' }}
                >

                  {/* Hình ảnh sân */}
                  <div style={{
                    position: 'relative',
                    width: '100%',
                    height: '180px',
                    overflow: 'hidden'
                  }}>

                    <img
                      src={resolveAssetUrl(
                        court.images?.[0],
                        'https://images.unsplash.com/photo-1574629810360-7efbbe195018?auto=format&fit=crop&w=600&q=80'
                      )}
                      alt={court.name}
                      style={{
                        width: '100%',
                        height: '100%',
                        objectFit: 'cover'
                      }}
                    />

                    <div style={{
                      position: 'absolute',
                      top: '12px',
                      left: '12px',
                      backgroundColor: 'rgba(23,43,37,0.85)',
                      color: '#FFF',
                      padding: '4px 10px',
                      borderRadius: 'var(--sb-radius-full)',
                      fontSize: '0.75rem',
                      fontWeight: 600
                    }}>
                      {court.category?.name || 'Sân thể thao'}
                    </div>

                  </div>

                  <div style={{ padding: '20px' }}>

                    <span className="badge badge-success">
                      Đang hoạt động
                    </span>

                    <h3 style={{
                      fontSize: '1.05rem',
                      margin: '10px 0 6px',
                      color: 'var(--sb-text-primary)'
                    }}>
                      <Link to={`/courts/${court._id}`}>
                        {court.name}
                      </Link>
                    </h3>

                    <div style={{
                      display: 'flex',
                      alignItems: 'center',
                      gap: '6px',
                      fontSize: '0.85rem',
                      color: 'var(--sb-text-muted)',
                      marginBottom: '12px'
                    }}>
                      <MapPin size={14} />

                      {court.facility?.address?.district
                        || 'Chưa cập nhật địa chỉ'}
                    </div>

                    <p style={{
                      fontSize: '0.85rem',
                      marginBottom: '12px'
                    }}>
                      {court.facility?.name}
                    </p>

                    <p style={{
                      fontSize: '0.85rem',
                      color: 'var(--sb-text-secondary)'
                    }}>
                      {court.description}
                    </p>

                    <div style={{
                        display: 'grid',
                        gridTemplateColumns: 'minmax(0, 1fr) auto',
                        alignItems: 'center',
                        columnGap: '8px',
                        rowGap: '4px',
                        borderTop: '1px solid var(--sb-border)',
                        paddingTop: '14px',
                        marginTop: '12px'
                      }}>

                        <span style={{
                          gridColumn: '1 / -1',
                          fontSize: '0.725rem',
                          color: 'var(--sb-text-muted)'
                        }}>
                          Giá tham khảo
                        </span>

                        <div style={{
                          fontSize: '0.95rem',
                          fontWeight: 700,
                          color: 'var(--sb-primary-700)'
                        }}>
                          {court.priceMin != null
                            ? `${formatCurrency(court.priceMin)}/slot`
                            : 'Chưa cập nhật giá'}
                        </div>

                        <Link
                          to={`/courts/${court._id}`}
                          className="btn btn-primary btn-sm"
                          style={{
                            whiteSpace: 'nowrap',
                            justifySelf: 'end'
                          }}
                        >
                          Xem chi tiết
                        </Link>

                      </div>
                  </div>
                </div>

              ))}

            </div>
          )}

        </div>
      </section>

      {/* 4. DANH SÁCH CƠ SỞ THỂ THAO */}
      <section style={{
        padding: '40px 0',
        backgroundColor: 'var(--sb-surface)'
      }}>
        <div className="container">

          <div style={{
            display: 'flex',
            flexWrap: 'wrap',
            gap: '16px',
            alignItems: 'center',
            justifyContent: 'space-between',
            marginBottom: '32px'
          }}>
            <div>
              <h2 style={{ marginBottom: '6px' }}>
                Cơ sở thể thao uy tín
              </h2>

              <p>
                Khám phá các cơ sở thể thao
                đã được hệ thống kiểm duyệt
              </p>
            </div>

            <Link
              to={ROUTES.FACILITIES}
              className="btn btn-outline-primary btn-sm"
            >
              Xem tất cả cơ sở
              <ArrowRight size={16} />
            </Link>
          </div>

          {loadingFacilities ? (
            <p style={{ textAlign: 'center' }}>
              Đang tải danh sách cơ sở...
            </p>
          ) : facilityError ? (
            <p style={{
              textAlign: 'center',
              color: '#DC2626'
            }}>
              {facilityError}
            </p>
          ) : featuredFacilities.length === 0 ? (
            <p style={{ textAlign: 'center' }}>
              Chưa có cơ sở thể thao được duyệt.
            </p>
          ) : (

            <div style={{
              display: 'grid',
              gridTemplateColumns:
                'repeat(auto-fill, minmax(300px, 1fr))',
              gap: '24px'
            }}>

              {featuredFacilities.map((fac) => (

                <div
                  key={fac._id}
                  className="card card-hover"
                  style={{ padding: '20px' }}
                >

                  <div style={{
                    display: 'flex',
                    gap: '16px',
                    marginBottom: '16px'
                  }}>

                    <img
                      src={resolveAssetUrl(
                        fac.images?.[0],
                        'https://images.unsplash.com/photo-1534438327276-14e5300c3a48?auto=format&fit=crop&w=300&q=80'
                      )}
                      alt={fac.name}
                      style={{
                        width: '100px',
                        height: '100px',
                        borderRadius: '12px',
                        objectFit: 'cover'
                      }}
                    />

                    <div>

                      <div style={{
                        display: 'flex',
                        alignItems: 'center',
                        gap: '6px',
                        fontSize: '0.8rem',
                        color: 'var(--sb-warning)',
                        marginBottom: '4px'
                      }}>

                        <Star size={14} fill="currentColor" />

                        <span style={{ fontWeight: 700 }}>
                          {fac.reviewCount > 0
                            ? Number(fac.rating).toFixed(1)
                            : 'Chưa có đánh giá'}
                        </span>

                        <span style={{
                          color: 'var(--sb-text-muted)'
                        }}>
                          ({fac.reviewCount ?? 0})
                        </span>
                      </div>

                      <h3 style={{
                        fontSize: '1rem',
                        margin: '0 0 6px'
                      }}>
                        <Link
                          to={`/facilities/${fac._id}`}
                          style={{
                            color: 'var(--sb-text-primary)'
                          }}
                        >
                          {fac.name}
                        </Link>
                      </h3>

                      <div style={{
                        fontSize: '0.8rem',
                        color: 'var(--sb-text-muted)',
                        display: 'flex',
                        alignItems: 'center',
                        gap: '4px'
                      }}>
                        <MapPin size={13} />

                        {fac.address?.detail},
                        {' '}{fac.address?.district}
                      </div>

                    </div>
                  </div>

                  {/* Mô tả */}
                  <p style={{
                    fontSize: '0.85rem',
                    color: 'var(--sb-text-secondary)',
                    marginBottom: '12px'
                  }}>
                    {fac.description}
                  </p>

                  {/* Giá thuê */}
                  <p style={{
                    fontWeight: 700,
                    color: 'var(--sb-primary-600)',
                    marginBottom: '16px'
                  }}>
                    {fac.priceMin != null
                      ? `Giá từ ${formatCurrency(fac.priceMin)} / slot`
                      : 'Chưa cập nhật giá'}
                  </p>

                  {/* Tiện ích */}
                  <div style={{
                    display: 'flex',
                    flexWrap: 'wrap',
                    gap: '6px',
                    marginBottom: '16px'
                  }}>

                    {fac.amenities?.slice(0, 3).map((a, i) => (
                      <span
                        key={i}
                        style={{
                          fontSize: '0.75rem',
                          backgroundColor: 'var(--sb-background)',
                          padding: '3px 8px',
                          borderRadius: '4px',
                          color: 'var(--sb-text-secondary)'
                        }}
                      >
                        {formatAmenity(a)}
                      </span>
                    ))}

                    {fac.amenities?.length > 3 && (
                      <span style={{
                        fontSize: '0.75rem',
                        color: 'var(--sb-text-muted)'
                      }}>
                        +{fac.amenities.length - 3} tiện ích
                      </span>
                    )}

                  </div>

                  <Link
                    to={`/facilities/${fac._id}`}
                    className="btn btn-secondary btn-sm"
                    style={{ width: '100%' }}
                  >
                    Xem danh sách sân
                    ({fac.courtCount ?? 0} sân)
                  </Link>

                </div>

              ))}

            </div>
          )}

        </div>
      </section>

      {/* 5. HƯỚNG DẪN ĐẶT SÂN */}
      <section style={{ padding: '60px 0' }}>
        <div className="container">

          <div style={{
            textAlign: 'center',
            marginBottom: '48px'
          }}>
            <h2 style={{ marginBottom: '8px' }}>
              Đặt sân trong 3 bước đơn giản
            </h2>

            <p>
              Trải nghiệm đặt sân thông minh,
              không cần gọi điện hỏi giờ trống
            </p>
          </div>

          <div style={{
            display: 'grid',
            gridTemplateColumns:
              'repeat(auto-fit, minmax(260px, 1fr))',
            gap: '32px'
          }}>

            {[
              {
                number: 1,
                title: 'Tìm kiếm sân phù hợp',
                description:
                  'Lọc theo môn thể thao, khu vực và mức giá thuê sân phù hợp.'
              },
              {
                number: 2,
                title: 'Chọn khung giờ & Xác nhận',
                description:
                  'Lựa chọn khung giờ, kiểm tra thông tin và xác nhận đơn đặt sân.'
              },
              {
                number: 3,
                title: 'Ra sân thi đấu',
                description:
                  'Nhận thông tin đặt sân và tận hưởng trận đấu cùng đồng đội.'
              }
            ].map((step) => (

              <div
                key={step.number}
                style={{
                  textAlign: 'center',
                  padding: '16px'
                }}
              >

                <div style={{
                  width: '64px',
                  height: '64px',
                  borderRadius: '50%',
                  backgroundColor: 'var(--sb-primary-100)',
                  color: 'var(--sb-primary-700)',
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  fontSize: '1.5rem',
                  fontWeight: 800,
                  margin: '0 auto 16px'
                }}>
                  {step.number}
                </div>

                <h3 style={{
                  fontSize: '1.15rem',
                  marginBottom: '8px'
                }}>
                  {step.title}
                </h3>

                <p style={{ fontSize: '0.9rem' }}>
                  {step.description}
                </p>

              </div>

            ))}

          </div>
        </div>
      </section>

      {/* 6. ĐĂNG KÝ TRỞ THÀNH CHỦ SÂN */}
      <section style={{ padding: '0 0 60px' }}>
        <div className="container">

          <div style={{
            background:
              'linear-gradient(135deg, var(--sb-primary-800) 0%, var(--sb-primary-900) 100%)',
            borderRadius: 'var(--sb-radius-xl)',
            padding: '48px 36px',
            color: '#FFFFFF',
            display: 'flex',
            flexWrap: 'wrap',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: '32px'
          }}>

            <div style={{ maxWidth: '580px' }}>

              <span style={{
                color: 'var(--sb-accent-500)',
                fontWeight: 700,
                fontSize: '0.85rem',
                textTransform: 'uppercase',
                letterSpacing: '0.04em'
              }}>
                Dành cho chủ cơ sở sân bãi
              </span>

              <h2 style={{
                color: '#FFFFFF',
                fontSize: '1.85rem',
                margin: '8px 0 16px'
              }}>
                Bạn sở hữu sân bóng, cầu lông,
                tennis hoặc pickleball?
              </h2>

              <p style={{
                color: 'rgba(255,255,255,0.85)',
                fontSize: '0.95rem',
                lineHeight: 1.6
              }}>
                Gia nhập mạng lưới SportBooking ngay hôm nay
                để quản lý lịch đặt sân và phát triển
                hoạt động kinh doanh của bạn.
              </p>

            </div>

            <div>
              <Link
                to={ROUTES.OWNER_APPLICATION}
                className="btn btn-accent btn-lg"
              >
                Đăng ký làm Chủ sân
                <ArrowRight size={18} />
              </Link>
            </div>

          </div>
        </div>
      </section>

    </div>
  );
}

export default HomePage;

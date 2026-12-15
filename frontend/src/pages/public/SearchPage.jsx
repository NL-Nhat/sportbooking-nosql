
import React, { useState, useEffect } from 'react';

import { useSearchParams, Link } from 'react-router-dom';

import { publicCourtService } from '../../services/publicCourtService.js';

import { formatCurrency } from '../../utils/formatters.js';

import { resolveAssetUrl } from '../../utils/fileUploadHelper.js';

import { EmptyState } from '../../components/ui/EmptyState.jsx';

import { Pagination } from '../../components/ui/Pagination.jsx';

import {
  Search,
  MapPin,
  Filter,
  Star,
  X
} from 'lucide-react';

export function SearchPage() {

  const [searchParams, setSearchParams] = useSearchParams();

  // Dữ liệu lấy từ Backend
  const [courts, setCourts] = useState([]);
  const [sports, setSports] = useState([]);
  const [meta, setMeta] = useState(null);

  // Trạng thái giao diện
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [categoryError, setCategoryError] = useState('');
  const [retry, setRetry] = useState(0);

  // Bộ lọc lấy từ URL
  const searchQuery = searchParams.get('q') || '';

  const categoryFilter =
    searchParams.get('category') || '';

  const districtFilter =
    searchParams.get('district') || '';

  const indoorFilter =
    searchParams.get('indoor') || '';

  const priceRange =
    searchParams.get('price') || '';

  const sortBy =
    searchParams.get('sort') || 'createdAt,desc';

  const selectedDate =
    searchParams.get('date') || '';

  const selectedTime =
    searchParams.get('time') || '';
    // Giữ ngày giờ mong muốn khi mở chi tiết sân
  const detailParams = new URLSearchParams();

  if (selectedDate) {
    detailParams.set('date', selectedDate);
  }

  if (selectedTime) {
    detailParams.set('time', selectedTime);
  }

  const detailQuery = detailParams.toString();

  // Tạo đường dẫn đến trang chi tiết sân
  const courtDetailUrl = (courtId) =>
    `/courts/${courtId}${detailQuery ? `?${detailQuery}` : ''}`;

  // Phân trang giao diện bắt đầu từ 1
  const pageParam = Number(searchParams.get('page'));

  const currentPage =
    Number.isSafeInteger(pageParam) && pageParam >= 1
      ? pageParam
      : 1;

  const pageSize = 8;

  // Danh sách khu vực
  const districts = [
    'Hải Châu',
    'Sơn Trà',
    'Ngũ Hành Sơn',
    'Thanh Khê',
    'Cẩm Lệ',
    'Liên Chiểu'
  ];

  // Lấy danh mục môn thể thao từ MongoDB
  useEffect(() => {

    let active = true;

    setCategoryError('');

    publicCourtService.getCategories()

      .then((data) => {
        if (active) {
          setSports(data);
        }
      })

      .catch((err) => {
        if (active) {
          setCategoryError(
            err.message || 'Không thể tải môn thể thao.'
          );
        }
      });

    return () => {
      active = false;
    };

  }, [retry]);

  // Lấy danh sách sân theo bộ lọc
  useEffect(() => {

    let active = true;

    setLoading(true);
    setError('');

    // Chuyển khoảng giá thành tham số API
    let minPrice;
    let maxPrice;

    if (priceRange === 'under150') {

      maxPrice = 149999;

    } else if (priceRange === '150to250') {

      minPrice = 150000;
      maxPrice = 250000;

    } else if (priceRange === 'above250') {

      minPrice = 250001;
    }

    // Đợi 300ms để tránh gọi API liên tục khi nhập
    const timer = setTimeout(async () => {

      try {

        const response = await publicCourtService.getAll({

          keyword: searchQuery.trim(),

          categoryId: categoryFilter,

          district: districtFilter,

          indoor: indoorFilter,

          minPrice,

          maxPrice,

          sort: sortBy,

          page: currentPage - 1,

          size: pageSize

        });

        if (active) {

          setCourts(response.data);
          setMeta(response.meta);
        }

      } catch (err) {

        if (active) {

          setError(
            err.message || 'Không thể tải danh sách sân.'
          );

          setCourts([]);
          setMeta(null);
        }

      } finally {

        if (active) {
          setLoading(false);
        }
      }

    }, 300);

    return () => {

      active = false;

      clearTimeout(timer);
    };

  }, [
    searchQuery,
    categoryFilter,
    districtFilter,
    indoorFilter,
    priceRange,
    sortBy,
    currentPage,
    retry
  ]);

  // Thay đổi bộ lọc và quay về trang đầu
  const changeFilter = (key, value) => {

    const params = new URLSearchParams(searchParams);

    if (value === '') {
      params.delete(key);
    } else {
      params.set(key, value);
    }

    params.delete('page');

    setSearchParams(params, { replace: true });
  };

  // Xóa toàn bộ bộ lọc
  const clearAllFilters = () => {

    setSearchParams({}, { replace: true });
  };

  // Thay đổi trang
  const changePage = (page) => {

    const params = new URLSearchParams(searchParams);

    if (page === 1) {
      params.delete('page');
    } else {
      params.set('page', String(page));
    }

    setSearchParams(params);

    window.scrollTo({
      top: 0,
      behavior: 'smooth'
    });
  };

  // Lấy tên môn thể thao đang được lọc
  const selectedSportName = sports.find(
    (sport) => sport.id === categoryFilter
  )?.name;

  const hasFilters =
    searchQuery ||
    categoryFilter ||
    districtFilter ||
    indoorFilter ||
    priceRange ||
    selectedDate ||
    selectedTime ||
    sortBy !== 'createdAt,desc';

  return (

    <div style={{ padding: '32px 0' }}>

      <div className="container">

        {/* Tiêu đề */}
        <div style={{ marginBottom: '24px' }}>

          <h1 style={{
            fontSize: '1.75rem',
            marginBottom: '8px'
          }}>
            Tìm kiếm sân thể thao
          </h1>

          <p>
            Khám phá các sân thể thao chất lượng
            tại Đà Nẵng
          </p>

        </div>

        {/* Bố cục trang tìm kiếm */}
        <div
          className="search-layout-grid"
          style={{
            display: 'grid',
            gridTemplateColumns: '260px minmax(0, 1fr)',
            gap: '32px',
            alignItems: 'start'
          }}
        >

          {/* KHU VỰC BỘ LỌC */}
          <aside className="card" style={{ padding: '20px' }}>

            <div style={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              marginBottom: '20px'
            }}>

              <h3 style={{
                fontSize: '1.1rem',
                margin: 0,
                display: 'flex',
                alignItems: 'center',
                gap: '8px'
              }}>

                <Filter size={18} />
                Bộ lọc

              </h3>

              {hasFilters && (

                <button
                  onClick={clearAllFilters}
                  style={{
                    fontSize: '0.8rem',
                    color: 'var(--sb-danger)',
                    fontWeight: 600
                  }}
                >
                  Xóa lọc
                </button>

              )}

            </div>

            {/* Tìm kiếm theo từ khóa */}
            <div className="form-group">

              <label className="form-label">
                Tìm tên sân hoặc cơ sở
              </label>

              <div style={{ position: 'relative' }}>

                <input
                  type="text"
                  className="form-control"
                  placeholder="Ví dụ: Sân bóng, Sport Center..."
                  value={searchQuery}
                  onChange={(e) =>
                    changeFilter('q', e.target.value)
                  }
                  style={{ paddingRight: '36px' }}
                />

                <Search
                  size={16}
                  style={{
                    position: 'absolute',
                    right: '12px',
                    top: '14px',
                    color: 'var(--sb-text-muted)'
                  }}
                />

              </div>

            </div>

            {/* Lọc môn thể thao */}
            <div
              className="form-group"
              style={{ marginTop: '16px' }}
            >

              <label className="form-label">
                Môn thể thao
              </label>

              <select
                className="form-control"
                value={categoryFilter}
                onChange={(e) =>
                  changeFilter('category', e.target.value)
                }
              >

                <option value="">
                  Tất cả các môn
                </option>

                {sports.map((sport) => (

                  <option
                    key={sport.id}
                    value={sport.id}
                  >
                    {sport.name}
                  </option>

                ))}

              </select>

              {categoryError && (

                <div style={{
                  color: 'var(--sb-danger)',
                  fontSize: '0.8rem',
                  marginTop: '8px'
                }}>

                  {categoryError}

                  <button
                    className="btn btn-secondary btn-sm"
                    onClick={() => setRetry((n) => n + 1)}
                  >
                    Thử lại
                  </button>

                </div>

              )}

            </div>

            {/* Lọc khu vực */}
            <div
              className="form-group"
              style={{ marginTop: '16px' }}
            >

              <label className="form-label">
                Quận / Huyện
              </label>

              <select
                className="form-control"
                value={districtFilter}
                onChange={(e) =>
                  changeFilter('district', e.target.value)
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

            {/* Lọc không gian sân */}
            <div
              className="form-group"
              style={{ marginTop: '16px' }}
            >

              <label className="form-label">
                Không gian sân
              </label>

              <div style={{
                display: 'flex',
                flexDirection: 'column',
                gap: '8px',
                fontSize: '0.875rem'
              }}>

                <label style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: '8px'
                }}>

                  <input
                    type="radio"
                    name="indoorOpt"
                    checked={indoorFilter === ''}
                    onChange={() =>
                      changeFilter('indoor', '')
                    }
                  />

                  Tất cả

                </label>

                <label style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: '8px'
                }}>

                  <input
                    type="radio"
                    name="indoorOpt"
                    checked={indoorFilter === 'true'}
                    onChange={() =>
                      changeFilter('indoor', 'true')
                    }
                  />

                  Trong nhà (Có mái che)

                </label>

                <label style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: '8px'
                }}>

                  <input
                    type="radio"
                    name="indoorOpt"
                    checked={indoorFilter === 'false'}
                    onChange={() =>
                      changeFilter('indoor', 'false')
                    }
                  />

                  Ngoài trời

                </label>

              </div>

            </div>

            {/* Lọc khoảng giá */}
            <div
              className="form-group"
              style={{ marginTop: '16px' }}
            >

              <label className="form-label">
                Mức giá tham khảo
              </label>

              <select
                className="form-control"
                value={priceRange}
                onChange={(e) =>
                  changeFilter('price', e.target.value)
                }
              >

                <option value="">
                  Tất cả mức giá
                </option>

                <option value="under150">
                  Dưới 150.000 đ/slot
                </option>

                <option value="150to250">
                  150.000 - 250.000 đ/slot
                </option>

                <option value="above250">
                  Trên 250.000 đ/slot
                </option>

              </select>

            </div>

          </aside>

          {/* KHU VỰC KẾT QUẢ */}
          <div>

            {/* Ngày giờ truyền từ trang chủ */}
            {(selectedDate || selectedTime) && (

              <div
                className="card"
                style={{
                  padding: '12px 16px',
                  marginBottom: '20px',
                  fontSize: '0.875rem'
                }}
              >

                <strong>Thời gian mong muốn: </strong>

                {selectedDate}
                {' '}
                {selectedTime}

                <p style={{
                  marginTop: '6px',
                  marginBottom: 0,
                  color: 'var(--sb-text-muted)'
                }}>

                  Danh sách hiện tại chưa được lọc
                  theo tình trạng sân trống.

                </p>

              </div>

            )}

            {/* Số lượng kết quả và sắp xếp */}
            <div style={{
              display: 'flex',
              flexWrap: 'wrap',
              alignItems: 'center',
              justifyContent: 'space-between',
              marginBottom: '20px',
              gap: '12px'
            }}>

              <div style={{
                fontSize: '0.95rem',
                color: 'var(--sb-text-secondary)'
              }}>

                {loading
                  ? 'Đang tìm kiếm...'
                  : error
                    ? 'Không thể tải kết quả'
                    : (
                      <>
                        Tìm thấy{' '}
                        <strong>
                          {meta?.totalElements ?? courts.length}
                        </strong>
                        {' '}sân thể thao phù hợp
                      </>
                    )
                }

              </div>

              <div style={{
                display: 'flex',
                alignItems: 'center',
                gap: '8px'
              }}>

                <span style={{
                  fontSize: '0.85rem',
                  color: 'var(--sb-text-muted)'
                }}>
                  Sắp xếp theo:
                </span>

                <select
                  className="form-control"
                  value={sortBy}
                  onChange={(e) =>
                    changeFilter('sort', e.target.value)
                  }
                  style={{
                    height: '36px',
                    fontSize: '0.85rem',
                    width: 'auto'
                  }}
                >

                  <option value="createdAt,desc">
                    Mới nhất
                  </option>

                  <option value="avgRating,desc">
                    Đánh giá cơ sở cao nhất
                  </option>

                  <option value="priceMin,asc">
                    Giá tăng dần
                  </option>

                  <option value="priceMin,desc">
                    Giá giảm dần
                  </option>

                  <option value="name,asc">
                    Tên sân A - Z
                  </option>

                  <option value="name,desc">
                    Tên sân Z - A
                  </option>

                </select>

              </div>

            </div>

            {/* Hiển thị bộ lọc đang áp dụng */}
            <div style={{
              display: 'flex',
              flexWrap: 'wrap',
              gap: '8px',
              marginBottom: '20px'
            }}>

              {searchQuery && (

                <button
                  className="badge badge-default"
                  onClick={() => changeFilter('q', '')}
                >

                  Từ khóa: {searchQuery}
                  <X size={14} />

                </button>

              )}

              {categoryFilter && (

                <button
                  className="badge badge-default"
                  onClick={() => changeFilter('category', '')}
                >

                  Môn: {selectedSportName || 'Đã chọn'}
                  <X size={14} />

                </button>

              )}

              {districtFilter && (

                <button
                  className="badge badge-default"
                  onClick={() => changeFilter('district', '')}
                >

                  Khu vực: {districtFilter}
                  <X size={14} />

                </button>

              )}

              {indoorFilter && (

                <button
                  className="badge badge-default"
                  onClick={() => changeFilter('indoor', '')}
                >

                  {indoorFilter === 'true'
                    ? 'Trong nhà'
                    : 'Ngoài trời'
                  }

                  <X size={14} />

                </button>

              )}

              {priceRange && (

                <button
                  className="badge badge-default"
                  onClick={() => changeFilter('price', '')}
                >

                  Giá: {
                    priceRange === 'under150'
                      ? 'Dưới 150k'
                      : priceRange === '150to250'
                        ? '150k - 250k'
                        : 'Trên 250k'
                  }

                  <X size={14} />

                </button>

              )}

            </div>

            {/* Trạng thái tải dữ liệu */}
            {loading ? (

              <div style={{
                textAlign: 'center',
                padding: '60px'
              }}>
                Đang tải danh sách sân...
              </div>

            ) : error ? (

              /* Trạng thái lỗi API */
              <EmptyState

                title="Không thể tải danh sách sân"

                description={error}

                action={

                  <button
                    className="btn btn-primary btn-sm"
                    onClick={() => setRetry((n) => n + 1)}
                  >
                    Thử lại
                  </button>

                }

              />

            ) : courts.length === 0 ? (

              /* Không có kết quả */
              <EmptyState

                title="Không tìm thấy sân phù hợp"

                description="Hãy thử thay đổi bộ lọc hoặc từ khóa tìm kiếm."

                action={

                  <button
                    className="btn btn-primary btn-sm"
                    onClick={clearAllFilters}
                  >
                    Xóa toàn bộ bộ lọc
                  </button>

                }

              />

            ) : (

              <>

                {/* Danh sách sân thật từ MongoDB */}
                <div style={{
                  display: 'grid',
                  gridTemplateColumns:
                    'repeat(auto-fill, minmax(min(100%, 260px), 1fr))',
                  gap: '24px'
                }}>

                  {courts.map((court) => (

                    <div
                      key={court._id}
                      className="card card-hover"
                      style={{
                        padding: 0,
                        overflow: 'hidden'
                      }}
                    >

                      {/* Hình ảnh sân */}
                      <div style={{
                        position: 'relative',
                        width: '100%',
                        height: '170px'
                      }}>

                        <img

                          src={resolveAssetUrl(

                            court.images?.[0] ||
                            court.facility?.images?.[0],

                            'https://images.unsplash.com/photo-1574629810360-7efbbe195018?auto=format&fit=crop&w=600&q=80'

                          )}

                          alt={court.name}

                          style={{
                            width: '100%',
                            height: '100%',
                            objectFit: 'cover'
                          }}

                        />

                        {/* Tên môn thể thao */}
                        <div style={{
                          position: 'absolute',
                          top: '10px',
                          left: '10px',
                          backgroundColor: 'rgba(23,43,37,0.85)',
                          color: '#FFF',
                          padding: '3px 8px',
                          borderRadius: '4px',
                          fontSize: '0.725rem',
                          fontWeight: 600
                        }}>

                          {court.category?.name}

                        </div>

                        {court.attributes?.indoor === true && (

                          <div style={{
                            position: 'absolute',
                            top: '10px',
                            right: '10px',
                            backgroundColor: 'var(--sb-primary-600)',
                            color: '#FFF',
                            padding: '3px 8px',
                            borderRadius: '4px',
                            fontSize: '0.7rem',
                            fontWeight: 600
                          }}>
                            Trong nhà
                          </div>

                        )}

                      </div>

                      {/* Thông tin sân */}
                      <div style={{ padding: '16px' }}>

                        {/* Đánh giá của cơ sở */}
                        <div style={{
                          display: 'flex',
                          alignItems: 'center',
                          gap: '6px',
                          fontSize: '0.8rem',
                          color: 'var(--sb-warning)',
                          marginBottom: '6px'
                        }}>

                          <Star size={14} fill="currentColor" />

                          <span style={{
                            color: 'var(--sb-text-primary)',
                            fontWeight: 600
                          }}>

                            {court.facility?.reviewCount > 0
                              ? `Cơ sở: ${Number(
                                  court.facility.avgRating
                                ).toFixed(1)}/5`
                              : 'Cơ sở chưa có đánh giá'
                            }

                          </span>

                        </div>

                        {/* Tên sân */}
                        <h3 style={{
                          fontSize: '1rem',
                          margin: '0 0 4px'
                        }}>

                          <Link
                            to={courtDetailUrl(court._id)}
                            style={{
                              color: 'var(--sb-text-primary)'
                            }}
                          >
                            {court.name}
                          </Link>

                        </h3>

                        {/* Tên cơ sở */}
                        <div style={{
                          fontSize: '0.825rem',
                          color: 'var(--sb-text-muted)',
                          marginBottom: '6px'
                        }}>

                          {court.facility?.name}

                        </div>

                        {/* Địa chỉ */}
                        <div style={{
                          display: 'flex',
                          alignItems: 'center',
                          gap: '4px',
                          fontSize: '0.8rem',
                          color: 'var(--sb-text-muted)',
                          marginBottom: '10px'
                        }}>

                          <MapPin size={13} />

                          {[
                            court.facility?.address?.district,
                            court.facility?.address?.province
                          ].filter(Boolean).join(', ')
                          || 'Chưa cập nhật địa chỉ'}

                        </div>

                        {/* Sức chứa */}
                        {court.capacity != null && (

                          <p style={{
                            fontSize: '0.8rem',
                            marginBottom: '12px'
                          }}>

                            Sức chứa: {court.capacity} người

                          </p>

                        )}

                        {/* Giá và nút xem chi tiết */}
                        <div style={{
                          display: 'grid',
                          gridTemplateColumns: 'minmax(0, 1fr) auto',
                          alignItems: 'center',
                          columnGap: '8px',
                          rowGap: '4px',
                          borderTop: '1px solid var(--sb-border)',
                          paddingTop: '12px'
                        }}>

                          <span style={{
                            gridColumn: '1 / -1',
                            fontSize: '0.7rem',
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
                              : 'Chưa cập nhật giá'
                            }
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

              </>

            )}

            {/* Phân trang bằng dữ liệu Backend */}
            {!loading && !error && meta?.totalPages > 0 && (

              <Pagination
                currentPage={currentPage}
                totalPages={meta.totalPages}
                onPageChange={changePage}
              />

            )}

          </div>

        </div>

      </div>

      {/* Responsive cho màn hình nhỏ */}
      <style>{`

        @media (max-width: 860px) {

          .search-layout-grid {

            grid-template-columns: 1fr !important;

          }

        }

      `}</style>

    </div>

  );

}

export default SearchPage;

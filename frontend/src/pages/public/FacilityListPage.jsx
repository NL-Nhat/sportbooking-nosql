
import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { publicFacilityService } from '../../services/publicFacilityService.js';
import { resolveAssetUrl } from '../../utils/fileUploadHelper.js';
import { MapPin, Star, Search } from 'lucide-react';

export function FacilityListPage() {

  const [facilities, setFacilities] = useState([]);
  const [categories, setCategories] = useState([]);

  const [search, setSearch] = useState('');
  const [district, setDistrict] = useState('');
  const [categoryId, setCategoryId] = useState('');
  const [amenity, setAmenity] = useState('');
  const [sort, setSort] = useState('createdAt,desc');

  const [page, setPage] = useState(0);
  const [meta, setMeta] = useState(null);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const districts = [
    'Hải Châu',
    'Sơn Trà',
    'Ngũ Hành Sơn',
    'Thanh Khê',
    'Cẩm Lệ',
    'Liên Chiểu'
  ];

  // Lay danh muc mon the thao tu API
  useEffect(() => {
    publicFacilityService.getCategories()
      .then(setCategories)
      .catch((err) => console.error(err));
  }, []);

  // Lay danh sach co so tu Backend
  useEffect(() => {

    let active = true;

    setLoading(true);
    setError('');

    const timer = setTimeout(async () => {
      try {
        const response = await publicFacilityService.getAll({
          keyword: search.trim(),
          district,
          categoryId,
          amenity,
          sort,
          page,
          size: 12
        });

        if (active) {
          setFacilities(response.data);
          setMeta(response.meta);
        }

      } catch (err) {
        if (active) {
          setError(err.message || 'Không thể tải danh sách cơ sở.');
          setFacilities([]);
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

  }, [search, district, categoryId, amenity, sort, page]);

  // Thay doi bo loc va quay ve trang dau
  const changeFilter = (setter, value) => {
    setter(value);
    setPage(0);
  };

  // Xoa bo loc
  const resetFilters = () => {
    setSearch('');
    setDistrict('');
    setCategoryId('');
    setAmenity('');
    setSort('createdAt,desc');
    setPage(0);
  };

  return (
    <div style={{ padding: '32px 0' }}>
      <div className="container">

        {/* Tieu de */}
        <div style={{ marginBottom: '28px' }}>
          <h1 style={{
            fontSize: '1.85rem',
            marginBottom: '8px'
          }}>
            Cơ sở thể thao tại Đà Nẵng
          </h1>

          <p>
            Các trung tâm phức hợp, câu lạc bộ thể thao
            uy tín có nhiều sân bãi hiện đại
          </p>
        </div>

        {/* Bo loc */}
        <div className="card" style={{
          padding: '16px 20px',
          marginBottom: '24px'
        }}>

          <div style={{
            display: 'flex',
            flexWrap: 'wrap',
            gap: '16px',
            alignItems: 'center'
          }}>

            {/* Tim kiem */}
            <div style={{
              flex: '1 1 240px',
              position: 'relative'
            }}>
              <input
                type="text"
                className="form-control"
                placeholder="Tìm tên hoặc địa chỉ cơ sở..."
                value={search}
                onChange={(e) =>
                  changeFilter(setSearch, e.target.value)
                }
                style={{ paddingRight: '36px' }}
              />

              <Search size={16} style={{
                position: 'absolute',
                right: '12px',
                top: '14px',
                color: 'var(--sb-text-muted)'
              }} />
            </div>

            {/* Loc khu vuc */}
            <select
              className="form-control"
              style={{ flex: '1 1 150px' }}
              value={district}
              onChange={(e) =>
                changeFilter(setDistrict, e.target.value)
              }
            >
              <option value="">Tất cả khu vực</option>

              {districts.map((d) => (
                <option key={d} value={d}>{d}</option>
              ))}
            </select>

            {/* Loc mon the thao */}
            <select
              className="form-control"
              style={{ flex: '1 1 150px' }}
              value={categoryId}
              onChange={(e) =>
                changeFilter(setCategoryId, e.target.value)
              }
            >
              <option value="">Tất cả môn thể thao</option>

              {categories.map((category) => (
                <option
                  key={category._id}
                  value={category._id}
                >
                  {category.name}
                </option>
              ))}
            </select>

            {/* Loc tien ich */}
            <select
              className="form-control"
              style={{ flex: '1 1 150px' }}
              value={amenity}
              onChange={(e) =>
                changeFilter(setAmenity, e.target.value)
              }
            >
              <option value="">Tất cả tiện ích</option>
              <option value="PARKING">Bãi đỗ xe</option>
              <option value="CHANGING_ROOM">Phòng thay đồ</option>
            </select>

            {/* Sap xep */}
            <select
              className="form-control"
              style={{ flex: '1 1 150px' }}
              value={sort}
              onChange={(e) =>
                changeFilter(setSort, e.target.value)
              }
            >
              <option value="createdAt,desc">Mới nhất</option>
              <option value="createdAt,asc">Cũ nhất</option>
              <option value="avgRating,desc">Đánh giá cao nhất</option>
              <option value="avgRating,asc">Đánh giá thấp nhất</option>
            </select>

            <button
              className="btn btn-secondary"
              onClick={resetFilters}
            >
              Xóa bộ lọc
            </button>

          </div>
        </div>

        {/* So luong ket qua */}
        {!loading && !error && (
          <p style={{ marginBottom: '20px' }}>
            Tìm thấy {meta?.totalElements ?? facilities.length}
            {' '}cơ sở thể thao
          </p>
        )}

        {/* Trang thai dang tai */}
        {loading ? (
          <div style={{
            textAlign: 'center',
            padding: '60px'
          }}>
            Đang tải danh sách cơ sở...
          </div>

        ) : error ? (

          <div style={{
            textAlign: 'center',
            padding: '60px',
            color: '#DC2626'
          }}>
            {error}
          </div>

        ) : facilities.length === 0 ? (

          <div style={{
            textAlign: 'center',
            padding: '60px'
          }}>
            <h3>Không tìm thấy cơ sở thể thao</h3>
            <p>Vui lòng thử thay đổi bộ lọc tìm kiếm.</p>

            <button
              className="btn btn-secondary"
              onClick={resetFilters}
            >
              Xóa bộ lọc
            </button>
          </div>

        ) : (

          <div style={{
            display: 'grid',
            gridTemplateColumns:
              'repeat(auto-fill, minmax(min(100%, 340px), 1fr))',
            gap: '24px'
          }}>

            {facilities.map((fac) => (

              <div
                key={fac._id}
                className="card card-hover"
                style={{ padding: 0, overflow: 'hidden' }}
              >

                {/* Hinh anh co so */}
                <div style={{
                  height: '200px',
                  width: '100%',
                  position: 'relative'
                }}>

                  <img
                    src={resolveAssetUrl(
                      fac.images?.[0],
                      'https://images.unsplash.com/photo-1534438327276-14e5300c3a48?auto=format&fit=crop&w=600&q=80'
                    )}
                    alt={fac.name}
                    style={{
                      width: '100%',
                      height: '100%',
                      objectFit: 'cover'
                    }}
                  />

                  <div style={{
                    position: 'absolute',
                    bottom: '12px',
                    left: '12px',
                    backgroundColor: 'rgba(23,43,37,0.9)',
                    color: '#FFF',
                    padding: '4px 10px',
                    borderRadius: 'var(--sb-radius-full)',
                    fontSize: '0.75rem',
                    fontWeight: 600
                  }}>
                    {fac.courtCount ?? 0} sân đang hoạt động
                  </div>

                </div>

                <div style={{ padding: '20px' }}>

                  {/* Danh gia */}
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
                      fontWeight: 700,
                      color: 'var(--sb-text-primary)'
                    }}>
                      {fac.reviewCount > 0
                        ? fac.rating.toFixed(1)
                        : 'Chưa có đánh giá'}
                    </span>

                    <span style={{
                      color: 'var(--sb-text-muted)'
                    }}>
                      ({fac.reviewCount} đánh giá)
                    </span>
                  </div>

                  {/* Ten co so */}
                  <h3 style={{
                    fontSize: '1.15rem',
                    margin: '0 0 8px'
                  }}>
                    <Link
                      to={`/facilities/${fac._id}`}
                      style={{ color: 'var(--sb-text-primary)' }}
                    >
                      {fac.name}
                    </Link>
                  </h3>

                  {/* Dia chi */}
                  <div style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: '6px',
                    fontSize: '0.85rem',
                    color: 'var(--sb-text-muted)',
                    marginBottom: '14px'
                  }}>
                    <MapPin size={14} />

                    {fac.address?.detail},
                    {' '}{fac.address?.district}
                  </div>

                  {/* Mo ta */}
                  <p style={{
                    fontSize: '0.85rem',
                    color: 'var(--sb-text-secondary)',
                    marginBottom: '16px',
                    display: '-webkit-box',
                    WebkitLineClamp: 2,
                    WebkitBoxOrient: 'vertical',
                    overflow: 'hidden'
                  }}>
                    {fac.description}
                  </p>
                  <p style={{
                      fontWeight: 700,
                      color: 'var(--sb-primary-600)',
                      marginBottom: '16px'
                  }}>
                      {fac.priceMin != null
                          ? `Giá từ ${Number(fac.priceMin).toLocaleString('vi-VN')} đ/slot`
                          : 'Chưa cập nhật giá'}
                  </p>

                  {/* Tien ich */}
                  <div style={{
                    display: 'flex',
                    flexWrap: 'wrap',
                    gap: '6px',
                    marginBottom: '20px'
                  }}>
                    {fac.amenities?.map((a) => (
                      <span
                        key={a}
                        style={{
                          fontSize: '0.725rem',
                          backgroundColor: 'var(--sb-background)',
                          padding: '3px 8px',
                          borderRadius: '4px',
                          color: 'var(--sb-text-secondary)'
                        }}
                      >
                        {a === 'PARKING'
                          ? 'Bãi đỗ xe'
                          : a === 'CHANGING_ROOM'
                            ? 'Phòng thay đồ'
                            : a}
                      </span>
                    ))}
                  </div>

                  <Link
                    to={`/facilities/${fac._id}`}
                    className="btn btn-primary"
                    style={{ width: '100%' }}
                  >
                    Xem chi tiết & Chọn sân
                  </Link>

                </div>
              </div>
            ))}
          </div>
        )}

        {/* Phan trang */}
        {!loading && !error && meta?.totalPages > 0 && (
          <div style={{
            display: 'flex',
            justifyContent: 'center',
            alignItems: 'center',
            gap: '16px',
            marginTop: '32px'
          }}>

            <button
              className="btn btn-secondary"
              disabled={page === 0}
              onClick={() => setPage(page - 1)}
            >
              Trang trước
            </button>

            <span>
              Trang {page + 1} / {meta.totalPages}
            </span>

            <button
              className="btn btn-secondary"
              disabled={!meta.hasNext}
              onClick={() => setPage(page + 1)}
            >
              Trang sau
            </button>

          </div>
        )}

      </div>
    </div>
  );
}

export default FacilityListPage;

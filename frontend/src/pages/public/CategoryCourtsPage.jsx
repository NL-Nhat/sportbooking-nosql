
import React, { useState, useEffect } from 'react';

import { useParams, Link } from 'react-router-dom';

import { publicCourtService } from '../../services/publicCourtService.js';

import { formatCurrency } from '../../utils/formatters.js';

import { resolveAssetUrl } from '../../utils/fileUploadHelper.js';

import { EmptyState } from '../../components/ui/EmptyState.jsx';

import { Pagination } from '../../components/ui/Pagination.jsx';

import {
  Trophy,
  Activity,
  Target,
  Zap,
  MapPin,
  Star,
  ArrowRight
} from 'lucide-react';

// Biểu tượng hiển thị theo môn thể thao
const categoryIcons = {
  FOOTBALL: Trophy,
  BADMINTON: Activity,
  TENNIS: Target,
  PICKLEBALL: Zap
};

export function CategoryCourtsPage() {

  const { code } = useParams();

  // Mã môn thể thao lấy từ URL
  const sportCode = code?.toUpperCase() || '';

  // Dữ liệu từ Backend
  const [courts, setCourts] = useState([]);
  const [categories, setCategories] = useState([]);
  const [meta, setMeta] = useState(null);

  // Trạng thái giao diện
  const [loading, setLoading] = useState(true);
  const [loadingCategories, setLoadingCategories] = useState(true);

  const [error, setError] = useState('');
  const [categoryError, setCategoryError] = useState('');

  const [retry, setRetry] = useState(0);

  // Phân trang và sắp xếp
  const [currentPage, setCurrentPage] = useState(1);
  const [sortBy, setSortBy] = useState('createdAt,desc');

  const pageSize = 8;

  // Lấy danh mục môn thể thao thật
  useEffect(() => {

    let active = true;

    setLoadingCategories(true);
    setCategoryError('');

    publicCourtService.getCategories()

      .then((data) => {

        if (active) {
          setCategories(data);
        }

      })

      .catch((err) => {

        if (active) {

          setCategoryError(
            err.message || 'Không thể tải danh mục môn thể thao.'
          );

          setCategories([]);
        }

      })

      .finally(() => {

        if (active) {
          setLoadingCategories(false);
        }

      });

    return () => {
      active = false;
    };

  }, [retry]);

  // Tìm thông tin môn thể thao theo mã
  const category = categories.find(
    (item) => item.code?.toUpperCase() === sportCode
  );

  // Kiểm tra mã môn không hợp lệ
  const invalidCategory =
    !loadingCategories &&
    !categoryError &&
    sportCode &&
    !category;

  // Biểu tượng của môn thể thao
  const Icon = categoryIcons[sportCode] || Trophy;

  // Quay về trang đầu khi chuyển môn
  useEffect(() => {

    setCurrentPage(1);

  }, [sportCode]);

  // Lấy danh sách sân từ API
  useEffect(() => {

    if (loadingCategories || categoryError) {
      return;
    }

    if (invalidCategory) {

      setCourts([]);
      setMeta(null);
      setError('');
      setLoading(false);

      return;
    }

    let active = true;

    setLoading(true);
    setError('');

    publicCourtService.getAll({

      sportCode,

      sort: sortBy,

      page: currentPage - 1,

      size: pageSize

    })

      .then((response) => {

        if (active) {

          setCourts(response.data);
          setMeta(response.meta);

        }

      })

      .catch((err) => {

        if (active) {

          setError(
            err.message || 'Không thể tải danh sách sân.'
          );

          setCourts([]);
          setMeta(null);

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

  }, [
    sportCode,
    currentPage,
    sortBy,
    retry,
    loadingCategories,
    categoryError,
    invalidCategory
  ]);

  // Tiêu đề trang
  const pageTitle = sportCode

    ? `Sân ${category?.name || sportCode} tại Đà Nẵng`

    : 'Danh sách sân thể thao tại Đà Nẵng';

  // Mô tả lấy từ danh mục MongoDB
  const pageDescription = sportCode

    ? category?.description ||
      `Khám phá các sân ${category?.name || sportCode} đang hoạt động.`

    : 'Khám phá các sân thể thao đang hoạt động và lựa chọn sân phù hợp.';

  // Thay đổi sắp xếp
  const changeSort = (value) => {

    setSortBy(value);
    setCurrentPage(1);

  };

  // Thay đổi trang
  const changePage = (page) => {

    setCurrentPage(page);

    window.scrollTo({
      top: 0,
      behavior: 'smooth'
    });

  };

  return (

    <div style={{ padding: '32px 0 64px' }}>

      <div className="container">

        {/* TIÊU ĐỀ TRANG */}
        <div style={{
          backgroundColor: 'var(--sb-surface)',
          borderRadius: 'var(--sb-radius-xl)',
          padding: '28px',
          border: '1px solid var(--sb-border)',
          display: 'flex',
          alignItems: 'center',
          gap: '20px',
          marginBottom: '24px',
          flexWrap: 'wrap'
        }}>

          {/* Biểu tượng môn thể thao */}
          <div style={{
            width: '64px',
            height: '64px',
            borderRadius: '16px',
            backgroundColor: 'var(--sb-primary-100)',
            color: 'var(--sb-primary-700)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            flexShrink: 0
          }}>

            <Icon size={32} />

          </div>

          <div style={{ flex: 1, minWidth: '200px' }}>

            <h1 style={{
              fontSize: '1.85rem',
              marginBottom: '8px'
            }}>

              {pageTitle}

            </h1>

            <p style={{
              margin: 0,
              fontSize: '0.95rem',
              color: 'var(--sb-text-secondary)'
            }}>

              {pageDescription}

            </p>

          </div>

        </div>

        {/* DANH MỤC MÔN THỂ THAO */}
        {!loadingCategories && !categoryError && (

          <div style={{
            display: 'flex',
            flexWrap: 'wrap',
            gap: '10px',
            marginBottom: '28px'
          }}>

            <Link
              to="/courts"
              className={
                !sportCode
                  ? 'btn btn-primary btn-sm'
                  : 'btn btn-secondary btn-sm'
              }
            >
              Tất cả các môn
            </Link>

            {categories.map((item) => {

              const SportIcon =
                categoryIcons[item.code?.toUpperCase()]
                || Trophy;

              return (

                <Link

                  key={item.id}

                  to={`/sports/${item.code.toLowerCase()}`}

                  className={
                    sportCode === item.code.toUpperCase()

                      ? 'btn btn-primary btn-sm'

                      : 'btn btn-secondary btn-sm'
                  }

                  style={{
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: '6px'
                  }}

                >

                  <SportIcon size={16} />

                  {item.name}

                </Link>

              );

            })}

          </div>

        )}

        {/* TRẠNG THÁI TẢI DANH MỤC */}
        {loadingCategories ? (

          <div style={{
            textAlign: 'center',
            padding: '60px'
          }}>
            Đang tải danh mục môn thể thao...
          </div>

        ) : categoryError ? (

          /* Lỗi tải danh mục */
          <EmptyState

            title="Không thể tải môn thể thao"

            description={categoryError}

            action={

              <button
                className="btn btn-primary btn-sm"
                onClick={() => setRetry((n) => n + 1)}
              >
                Thử lại
              </button>

            }

          />

        ) : invalidCategory ? (

          /* Môn thể thao không tồn tại */
          <EmptyState

            title="Không tìm thấy môn thể thao"

            description="Môn thể thao này không tồn tại hoặc hiện không hoạt động."

            action={

              <Link
                to="/courts"
                className="btn btn-primary btn-sm"
              >
                Xem tất cả sân
              </Link>

            }

          />

        ) : (

          <>

            {/* SỐ LƯỢNG KẾT QUẢ VÀ SẮP XẾP */}
            <div style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              flexWrap: 'wrap',
              gap: '12px',
              marginBottom: '20px'
            }}>

              <div style={{
                fontSize: '0.95rem',
                color: 'var(--sb-text-secondary)'
              }}>

                {loading

                  ? 'Đang tải danh sách sân...'

                  : error

                    ? 'Không thể tải kết quả'

                    : (

                      <>
                        Tìm thấy{' '}

                        <strong>
                          {meta?.totalElements ?? courts.length}
                        </strong>

                        {' '}sân thể thao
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
                    changeSort(e.target.value)
                  }

                  style={{
                    width: 'auto',
                    height: '36px',
                    fontSize: '0.85rem'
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

            {/* DANH SÁCH SÂN */}
            {loading ? (

              <div style={{
                textAlign: 'center',
                padding: '60px'
              }}>

                Đang tải danh sách sân...

              </div>

            ) : error ? (

              /* Lỗi API */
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

              /* Danh sách rỗng */
              <EmptyState

                title="Chưa có sân thể thao"

                description={
                  sportCode

                    ? `Hiện chưa có sân ${category?.name || sportCode} đang hoạt động.`

                    : 'Hiện chưa có sân thể thao được công khai.'
                }

                action={

                  <Link
                    to="/search"
                    className="btn btn-primary btn-sm"
                  >
                    Tìm kiếm sân khác
                  </Link>

                }

              />

            ) : (

              <div style={{
                display: 'grid',
                gridTemplateColumns:
                  'repeat(auto-fill, minmax(min(100%, 280px), 1fr))',
                gap: '24px'
              }}>

                {courts.map((court) => (

                  <div

                    key={court._id}

                    className="card card-hover"

                    style={{
                      padding: 0,
                      overflow: 'hidden',
                      display: 'flex',
                      flexDirection: 'column'
                    }}

                  >

                    {/* HÌNH ẢNH SÂN */}
                    <div style={{
                      height: '180px',
                      position: 'relative'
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

                      {/* Không gian sân */}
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

                    {/* THÔNG TIN SÂN */}
                    <div style={{
                      padding: '16px',
                      display: 'flex',
                      flexDirection: 'column',
                      flex: 1
                    }}>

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
                          fontWeight: 600,
                          color: 'var(--sb-text-primary)'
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
                        margin: '0 0 6px'
                      }}>

                        <Link

                          to={`/courts/${court._id}`}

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

                        <Link
                          to={`/facilities/${court.facilityId}`}
                          style={{
                            color: 'var(--sb-text-muted)'
                          }}
                        >

                          {court.facility?.name}

                        </Link>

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

                      {/* GIÁ VÀ NÚT XEM CHI TIẾT */}
                      <div style={{
                        display: 'grid',
                        gridTemplateColumns: 'minmax(0, 1fr) auto',
                        alignItems: 'center',
                        columnGap: '8px',
                        rowGap: '4px',
                        borderTop: '1px solid var(--sb-border)',
                        paddingTop: '12px',
                        marginTop: 'auto'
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

            )}

            {/* PHÂN TRANG */}
            {!loading && !error && meta?.totalPages > 0 && (

              <Pagination

                currentPage={currentPage}

                totalPages={meta.totalPages}

                onPageChange={changePage}

              />

            )}

            {/* Chuyển đến trang tìm kiếm nâng cao */}
            <div style={{
              display: 'flex',
              justifyContent: 'center',
              marginTop: '32px'
            }}>

              <Link

                to={
                  category

                    ? `/search?category=${category.id}`

                    : '/search'
                }

                className="btn btn-secondary"

              >

                Tìm kiếm và lọc nâng cao

                <ArrowRight size={16} />

              </Link>

            </div>

          </>

        )}

      </div>

    </div>

  );

}

export default CategoryCourtsPage;

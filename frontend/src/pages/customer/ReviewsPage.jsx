
import { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { customerReviewService } from '../../services/customerReviewService.js';
import { formatDate } from '../../utils/formatters.js';
import { resolveAssetUrl } from '../../utils/fileUploadHelper.js';
import { EmptyState } from '../../components/ui/EmptyState.jsx';
import { StatusBadge } from '../../components/ui/StatusBadge.jsx';

import {
  Star,
  MessageSquare,
  ChevronLeft,
  ChevronRight,
  RefreshCw
} from 'lucide-react';

export function ReviewsPage() {

  const {
    user,
    isCustomer,
    isAuthenticated,
    loading: authLoading
  } = useAuth();

  const [page, setPage] = useState(0);
  const [retry, setRetry] = useState(0);
  const [result, setResult] = useState(null);

  const size = 10;

  const canLoad =
    !authLoading &&
    isAuthenticated &&
    isCustomer &&
    Boolean(user?.id);

  const requestKey = JSON.stringify([
    user?.id,
    page,
    retry
  ]);

  // Lay danh gia tu Backend
  useEffect(() => {

    if (!canLoad) return;

    let active = true;

    const loadReviews = async () => {

      try {

        const response =
          await customerReviewService.getMyReviews({
            page,
            size
          });

        if (active) {

          setResult({
            key: requestKey,
            data: response.data,
            meta: response.meta,
            error: ''
          });
        }

      } catch (err) {

        if (active) {

          setResult({
            key: requestKey,
            data: [],
            meta: null,
            error: err.message ||
              'Không thể tải danh sách đánh giá.'
          });
        }
      }
    };

    loadReviews();

    return () => {
      active = false;
    };

  }, [canLoad, page, requestKey]);

  const currentResult =
    canLoad && result?.key === requestKey
      ? result
      : null;

  const reviews = currentResult?.data ?? [];
  const meta = currentResult?.meta;

  const loading =
    authLoading || (canLoad && !currentResult);

  const error = !authLoading && !canLoad
    ? 'Vui lòng đăng nhập bằng tài khoản khách hàng.'
    : currentResult?.error || '';

  return (
    <div>

      {/* Tieu de */}
      <div style={{ marginBottom: '24px' }}>

        <h1 style={{
          fontSize: '1.65rem',
          marginBottom: '6px'
        }}>
          Đánh giá của tôi
        </h1>

        <p>
          Lịch sử nhận xét và phản hồi từ các
          chủ cơ sở thể thao
        </p>

      </div>

      {loading ? (

        <div style={{
          textAlign: 'center',
          padding: '60px'
        }}>
          Đang tải đánh giá...
        </div>

      ) : error ? (

        <div className="card" style={{
          padding: '24px',
          textAlign: 'center'
        }}>

          <p role="alert" style={{
            color: 'var(--sb-danger)',
            marginBottom: '16px'
          }}>
            {error}
          </p>

          {canLoad && (
            <button
              className="btn btn-secondary"
              onClick={() => setRetry(v => v + 1)}
            >
              <RefreshCw size={16} />
              Thử lại
            </button>
          )}

        </div>

      ) : reviews.length === 0 ? (

        <>

          <EmptyState
            icon={Star}
            title={page === 0
              ? 'Bạn chưa có đánh giá nào'
              : 'Không có đánh giá ở trang này'}
            description="Bạn có thể gửi đánh giá sau khi hoàn thành buổi chơi."
          />

          {page === 0 ? (

            <Link
              to="/account/bookings"
              className="btn btn-primary"
            >
              Xem lịch sử đặt sân
            </Link>

          ) : (

            <button
              className="btn btn-secondary"
              onClick={() => setPage(0)}
            >
              Về trang đầu
            </button>

          )}

        </>

      ) : (

        <>

          <div style={{
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            marginBottom: '16px'
          }}>

            <span style={{
              color: 'var(--sb-text-secondary)'
            }}>
              Tổng cộng {meta?.totalElements ?? 0} đánh giá
            </span>

            <button
              className="btn btn-secondary btn-sm"
              onClick={() => setRetry(v => v + 1)}
            >
              <RefreshCw size={14} />
              Làm mới
            </button>

          </div>

          {/* Danh sach danh gia */}
          <div style={{
            display: 'flex',
            flexDirection: 'column',
            gap: '16px'
          }}>

            {reviews.map(rev => (

              <div
                key={rev.id}
                className="card"
                style={{ padding: '20px' }}
              >

                <div style={{
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'flex-start',
                  flexWrap: 'wrap',
                  gap: '12px',
                  marginBottom: '12px'
                }}>

                  <div>

                    <h3 style={{
                      fontSize: '1.05rem',
                      margin: '0 0 4px'
                    }}>
                      {rev.courtName || 'Sân thể thao'}
                    </h3>

                    <div style={{
                      fontSize: '0.8rem',
                      color: 'var(--sb-text-muted)'
                    }}>

                      Cơ sở: {rev.facilityName}

                      <br />

                      Ngày đánh giá: {
                        formatDate(rev.createdAt)
                      }

                    </div>

                  </div>

                  <StatusBadge status={rev.status} />

                </div>

                {/* Diem danh gia */}
                <div
                  aria-label={`${rev.rating} trên 5 sao`}
                  style={{
                    display: 'flex',
                    gap: '4px',
                    marginBottom: '12px',
                    color: 'var(--sb-warning)'
                  }}
                >

                  {[1, 2, 3, 4, 5].map(star => (

                    <Star
                      key={star}
                      size={18}
                      fill={
                        star <= rev.rating
                          ? 'currentColor'
                          : 'none'
                      }
                    />

                  ))}

                  <strong style={{
                    marginLeft: '8px'
                  }}>
                    {rev.rating}/5
                  </strong>

                </div>

                {/* Noi dung danh gia */}
                <p style={{
                  fontSize: '0.9rem',
                  color: 'var(--sb-text-primary)',
                  lineHeight: 1.6,
                  marginBottom: '14px',
                  whiteSpace: 'pre-wrap',
                  overflowWrap: 'anywhere'
                }}>

                  {rev.content}

                </p>

                {/* Anh dinh kem */}
                {rev.images?.length > 0 && (

                  <div style={{
                    display: 'flex',
                    gap: '8px',
                    flexWrap: 'wrap',
                    marginBottom: '14px'
                  }}>

                    {rev.images.map((img, index) => (

                      <img
                        key={`${img}-${index}`}
                        src={resolveAssetUrl(img)}
                        alt={`Ảnh đánh giá ${index + 1}`}
                        loading="lazy"
                        style={{
                          width: '100px',
                          height: '80px',
                          borderRadius: '6px',
                          objectFit: 'cover',
                          border: '1px solid var(--sb-border)'
                        }}
                      />

                    ))}

                  </div>

                )}

                {/* Thong bao danh gia bi an */}
                {rev.status === 'HIDDEN' && (

                  <p style={{
                    fontSize: '0.85rem',
                    color: 'var(--sb-text-secondary)'
                  }}>
                    Đánh giá này đã bị ẩn khỏi
                    danh sách công khai.
                  </p>

                )}

                {/* Phan hoi cua chu san */}
                {rev.ownerReply?.content && (

                  <div style={{
                    padding: '12px 16px',
                    backgroundColor: 'var(--sb-primary-50)',
                    borderRadius: 'var(--sb-radius-md)',
                    fontSize: '0.85rem',
                    marginBottom: '12px'
                  }}>

                    <div style={{
                      display: 'flex',
                      alignItems: 'center',
                      gap: '6px',
                      fontWeight: 600,
                      color: 'var(--sb-primary-900)',
                      marginBottom: '6px'
                    }}>

                      <MessageSquare size={16} />
                      Phản hồi từ chủ sân

                    </div>

                    <div style={{
                      whiteSpace: 'pre-wrap',
                      overflowWrap: 'anywhere'
                    }}>

                      {rev.ownerReply.content}

                    </div>

                    {rev.ownerReply.repliedAt && (

                      <small>
                        {formatDate(rev.ownerReply.repliedAt)}
                      </small>

                    )}

                  </div>

                )}

                {/* Xem lai don dat san */}
                {rev.bookingId && (

                  <Link
                    to={`/account/bookings/${rev.bookingId}`}
                    className="btn btn-secondary btn-sm"
                  >
                    Xem đơn đặt sân
                  </Link>

                )}

              </div>

            ))}

          </div>

          {/* Phan trang */}
          {meta && (meta.totalPages > 1 || page > 0) && (

            <div style={{
              display: 'flex',
              justifyContent: 'center',
              alignItems: 'center',
              gap: '16px',
              marginTop: '24px'
            }}>

              <button
                className="btn btn-secondary btn-sm"
                disabled={page === 0}
                onClick={() => setPage(v => Math.max(0, v - 1))}
              >
                <ChevronLeft size={16} />
                Trước
              </button>

              <span>
                Trang {page + 1}/{meta.totalPages}
              </span>

              <button
                className="btn btn-secondary btn-sm"
                disabled={!meta.hasNext}
                onClick={() => setPage(v => v + 1)}
              >
                Sau
                <ChevronRight size={16} />
              </button>

            </div>

          )}

        </>

      )}

    </div>
  );
}

export default ReviewsPage;

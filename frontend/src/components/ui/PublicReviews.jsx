
import { useState, useEffect } from 'react';
import { customerReviewService } from '../../services/customerReviewService.js';
import { formatDate } from '../../utils/formatters.js';
import { resolveAssetUrl } from '../../utils/fileUploadHelper.js';

import {
  Star,
  User,
  MessageSquare,
  ChevronLeft,
  ChevronRight,
  RefreshCw
} from 'lucide-react';

export function PublicReviews({
  facilityId,
  courtId,
  avgRating,
  reviewCount
}) {

  const [page, setPage] = useState(0);
  const [retry, setRetry] = useState(0);
  const [result, setResult] = useState(null);

  const size = 5;

  const requestKey = JSON.stringify([
    facilityId,
    courtId,
    page,
    retry
  ]);

  // Lay danh gia cong khai tu Backend
  useEffect(() => {

    let active = true;

    const loadReviews = async () => {

      try {

        const response =
          await customerReviewService.getPublicReviews({
            facilityId,
            courtId,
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

  }, [facilityId, courtId, page, requestKey]);

  const currentResult =
    result?.key === requestKey
      ? result
      : null;

  const loading = !currentResult;
  const error = currentResult?.error || '';
  const reviews = currentResult?.data ?? [];
  const meta = currentResult?.meta;

  return (

    <div className="card" style={{ padding: '24px' }}>

      {/* Tieu de danh gia */}
      <h3 style={{
        display: 'flex',
        alignItems: 'center',
        gap: '8px',
        marginBottom: '16px'
      }}>

        <MessageSquare
          size={20}
          color="var(--sb-primary-600)"
        />

        Đánh giá từ khách hàng

      </h3>

      {/* Diem trung binh cua co so */}
      <div style={{
        display: 'flex',
        alignItems: 'center',
        flexWrap: 'wrap',
        gap: '12px',
        padding: '16px',
        borderRadius: '8px',
        backgroundColor: 'var(--sb-background)',
        marginBottom: '20px'
      }}>

        <Star
          size={28}
          fill="var(--sb-warning)"
          color="var(--sb-warning)"
        />

        <div>

          <strong style={{ fontSize: '1.5rem' }}>
            {reviewCount > 0
              ? `${Number(avgRating ?? 0).toFixed(1)}/5`
              : 'Chưa có đánh giá'}
          </strong>

          <div style={{
            fontSize: '0.8rem',
            color: 'var(--sb-text-secondary)'
          }}>

            {reviewCount ?? 0} lượt đánh giá
            của toàn cơ sở

          </div>

        </div>

      </div>

      {loading ? (

        <p style={{
          textAlign: 'center',
          padding: '24px'
        }}>
          Đang tải đánh giá...
        </p>

      ) : error ? (

        <div style={{ textAlign: 'center' }}>

          <p role="alert" style={{
            color: 'var(--sb-danger)',
            marginBottom: '12px'
          }}>
            {error}
          </p>

          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => setRetry(v => v + 1)}
          >
            <RefreshCw size={14} />
            Thử lại
          </button>

        </div>

      ) : reviews.length === 0 ? (

        <div style={{
          textAlign: 'center',
          padding: '24px',
          color: 'var(--sb-text-muted)'
        }}>

          {page > 0
            ? 'Không có đánh giá ở trang này.'
            : courtId
              ? 'Chưa có đánh giá nào cho sân này.'
              : 'Chưa có đánh giá nào cho cơ sở này.'}

          {page > 0 && (
            <div style={{ marginTop: '12px' }}>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => setPage(0)}
              >
                Về trang đầu
              </button>
            </div>
          )}

        </div>

      ) : (

        <>

          <p style={{
            fontSize: '0.85rem',
            color: 'var(--sb-text-secondary)',
            marginBottom: '16px'
          }}>

            {meta?.totalElements ?? 0} đánh giá
            {courtId ? ' của sân này' : ' của cơ sở'}

          </p>

          {reviews.map(review => (

            <div key={review.id} style={{
              padding: '16px 0',
              borderBottom: '1px solid var(--sb-border)'
            }}>

              {/* Thong tin nguoi danh gia */}
              <div style={{
                display: 'flex',
                alignItems: 'center',
                gap: '12px',
                marginBottom: '10px'
              }}>

                {review.customerAvatar ? (

                  <img
                    src={resolveAssetUrl(
                      review.customerAvatar
                    )}
                    alt="Ảnh đại diện"
                    loading="lazy"
                    style={{
                      width: '42px',
                      height: '42px',
                      borderRadius: '50%',
                      objectFit: 'cover'
                    }}
                  />

                ) : (

                  <div style={{
                    width: '42px',
                    height: '42px',
                    borderRadius: '50%',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    backgroundColor: 'var(--sb-background)'
                  }}>
                    <User size={22} />
                  </div>

                )}

                <div>

                  <strong>
                    {review.customerName || 'Khách hàng'}
                  </strong>

                  <div style={{
                    fontSize: '0.75rem',
                    color: 'var(--sb-text-muted)'
                  }}>

                    {formatDate(review.createdAt)}

                    {!courtId && review.courtName
                      ? ` • ${review.courtName}`
                      : ''}

                  </div>

                </div>

              </div>

              {/* Hien thi so sao */}
              <div
                aria-label={`${review.rating} trên 5 sao`}
                style={{
                  display: 'flex',
                  gap: '4px',
                  color: 'var(--sb-warning)',
                  marginBottom: '10px'
                }}
              >

                {[1, 2, 3, 4, 5].map(star => (

                  <Star
                    key={star}
                    size={16}
                    fill={
                      star <= review.rating
                        ? 'currentColor'
                        : 'none'
                    }
                  />

                ))}

              </div>

              {/* Noi dung danh gia */}
              <p style={{
                fontSize: '0.9rem',
                lineHeight: 1.6,
                whiteSpace: 'pre-wrap',
                overflowWrap: 'anywhere',
                marginBottom: '12px'
              }}>

                {review.content}

              </p>

              {/* Anh dinh kem */}
              {review.images?.length > 0 && (

                <div style={{
                  display: 'flex',
                  flexWrap: 'wrap',
                  gap: '8px',
                  marginBottom: '12px'
                }}>

                  {review.images.map((image, index) => (

                    <img
                      key={`${image}-${index}`}
                      src={resolveAssetUrl(image)}
                      alt={`Ảnh đánh giá ${index + 1}`}
                      loading="lazy"
                      style={{
                        width: '110px',
                        height: '85px',
                        objectFit: 'cover',
                        borderRadius: '8px',
                        border: '1px solid var(--sb-border)'
                      }}
                    />

                  ))}

                </div>

              )}

              {/* Phan hoi cua chu san */}
              {review.ownerReply?.content && (

                <div style={{
                  padding: '12px',
                  backgroundColor: 'var(--sb-primary-50)',
                  borderRadius: '8px',
                  fontSize: '0.85rem'
                }}>

                  <strong style={{
                    color: 'var(--sb-primary-900)'
                  }}>
                    Phản hồi từ chủ sân:
                  </strong>

                  <p style={{
                    marginTop: '6px',
                    whiteSpace: 'pre-wrap',
                    overflowWrap: 'anywhere'
                  }}>

                    {review.ownerReply.content}

                  </p>

                  {review.ownerReply.repliedAt && (
                    <small>
                      {formatDate(
                        review.ownerReply.repliedAt
                      )}
                    </small>
                  )}

                </div>

              )}

            </div>

          ))}

          {/* Phan trang */}
          {meta && (meta.totalPages > 1 || page > 0) && (

            <div style={{
              display: 'flex',
              justifyContent: 'center',
              alignItems: 'center',
              gap: '12px',
              marginTop: '20px'
            }}>

              <button
                type="button"
                className="btn btn-secondary btn-sm"
                disabled={page === 0}
                onClick={() =>
                  setPage(v => Math.max(0, v - 1))
                }
              >
                <ChevronLeft size={16} />
                Trước
              </button>

              <span>
                Trang {page + 1}/{meta.totalPages}
              </span>

              <button
                type="button"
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

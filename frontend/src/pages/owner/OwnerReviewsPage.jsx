import React, { useState, useEffect, useCallback } from 'react';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { ownerReviewService } from '../../services/ownerReviewService.js';
import { ownerFacilityService } from '../../services/ownerFacilityService.js';
import { formatDate } from '../../utils/formatters.js';
import { resolveAssetUrl } from '../../utils/fileUploadHelper.js';
import { EmptyState } from '../../components/ui/EmptyState.jsx';
import { useToast } from '../../contexts/ToastContext.jsx';
import { Star, Send, AlertCircle, RefreshCw } from 'lucide-react';

export function OwnerReviewsPage() {
  const { user } = useAuth();
  const { showToast } = useToast();

  const [reviews, setReviews] = useState([]);
  const [facilities, setFacilities] = useState([]);
  const [selectedFacility, setSelectedFacility] = useState('');
  const [ratingFilter, setRatingFilter] = useState('ALL');
  const [replyText, setReplyText] = useState({});
  const [loading, setLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState('');
  const [submittingId, setSubmittingId] = useState('');

  useEffect(() => {
    if (!user) return;
    ownerFacilityService
      .getMyFacilities()
      .catch(() => [])
      .then((facList) => {
        setFacilities(facList);
      });
  }, [user]);

  const fetchReviews = useCallback(async () => {
    if (!user) return;
    setLoading(true);
    setErrorMessage('');
    try {
      const data = await ownerReviewService.getOwnerReviews({
        facilityId: selectedFacility,
        rating: ratingFilter
      });
      setReviews(data);
    } catch (err) {
      setErrorMessage(err?.message || 'Không thể tải danh sách đánh giá từ máy chủ.');
    } finally {
      setLoading(false);
    }
  }, [user, selectedFacility, ratingFilter]);

  useEffect(() => {
    fetchReviews();
  }, [fetchReviews]);

  const handleSendReply = async (reviewId) => {
    const content = replyText[reviewId];
    if (!content || !content.trim()) {
      showToast('Vui lòng nhập nội dung phản hồi trước khi gửi.', 'warning');
      return;
    }

    setSubmittingId(reviewId);
    try {
      const updated = await ownerReviewService.replyReview(reviewId, content.trim());
      setReviews((prev) =>
        prev.map((item) => ((item.id || item._id) === reviewId ? updated : item))
      );
      showToast('Đã gửi phản hồi đánh giá của khách hàng thành công!', 'success');
      setReplyText((prev) => ({ ...prev, [reviewId]: '' }));
    } catch (err) {
      showToast(err?.message || 'Không thể gửi phản hồi đánh giá.', 'error');
    } finally {
      setSubmittingId('');
    }
  };

  return (
    <div>
      <div
        style={{
          display: 'flex',
          flexWrap: 'wrap',
          alignItems: 'center',
          justifyContent: 'space-between',
          marginBottom: '24px',
          gap: '16px'
        }}
      >
        <div>
          <h1 style={{ fontSize: '1.65rem', marginBottom: '6px' }}>Đánh giá & Phản hồi từ khách</h1>
          <p style={{ color: 'var(--sb-text-secondary)' }}>
            Lắng nghe ý kiến người chơi và gửi phản hồi chăm sóc khách hàng
          </p>
        </div>

        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '12px' }}>
          <select
            className="form-control"
            style={{ minWidth: '210px' }}
            value={selectedFacility}
            onChange={(e) => setSelectedFacility(e.target.value)}
          >
            <option value="">Tất cả cơ sở</option>
            {facilities.map((f) => {
              const fId = f.id || f._id;
              return (
                <option key={fId} value={fId}>
                  {f.name}
                </option>
              );
            })}
          </select>

          <select
            className="form-control"
            style={{ minWidth: '170px' }}
            value={ratingFilter}
            onChange={(e) => setRatingFilter(e.target.value)}
          >
            <option value="ALL">Tất cả số sao</option>
            <option value="5">5 sao</option>
            <option value="4">4 sao</option>
            <option value="3">3 sao</option>
            <option value="2">2 sao</option>
            <option value="1">1 sao</option>
          </select>
        </div>
      </div>

      {loading ? (
        <div style={{ textAlign: 'center', padding: '60px' }}>
          Đang tải danh sách đánh giá từ máy chủ...
        </div>
      ) : errorMessage ? (
        <div className="card" style={{ padding: '32px', textAlign: 'center' }}>
          <div
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              justifyContent: 'center',
              width: '48px',
              height: '48px',
              borderRadius: '50%',
              backgroundColor: 'var(--sb-danger-bg)',
              color: 'var(--sb-danger)',
              marginBottom: '12px'
            }}
          >
            <AlertCircle size={24} />
          </div>
          <h3 style={{ fontSize: '1.1rem', marginBottom: '8px' }}>Không thể tải danh sách đánh giá</h3>
          <p style={{ color: 'var(--sb-text-secondary)', marginBottom: '16px' }}>{errorMessage}</p>
          <button type="button" onClick={fetchReviews} className="btn btn-primary btn-sm">
            <RefreshCw size={15} /> Thử lại
          </button>
        </div>
      ) : reviews.length === 0 ? (
        <EmptyState
          icon={Star}
          title="Chưa có đánh giá nào"
          description="Hiện chưa có đánh giá nào từ khách hàng khớp với bộ lọc của bạn."
        />
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
          {reviews.map((rev) => {
            const revId = rev.id || rev._id;
            const ratingCount = Math.min(5, Math.max(1, Number(rev.rating) || 5));
            const images = Array.isArray(rev.images) ? rev.images : [];

            return (
              <div key={revId} className="card" style={{ padding: '24px' }}>
                <div
                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'flex-start',
                    marginBottom: '12px'
                  }}
                >
                  <div>
                    <h3 style={{ fontSize: '1.05rem', margin: '0 0 4px' }}>
                      {rev.customer?.fullName || 'Khách hàng'}
                    </h3>
                    <div style={{ fontSize: '0.8rem', color: 'var(--sb-text-muted)' }}>
                      Đã đặt sân: <strong>{rev.court?.name || 'Sân thể thao'}</strong> (
                      {rev.facility?.name || 'Cơ sở thể thao'}) • Ngày: {formatDate(rev.createdAt)}
                    </div>
                  </div>

                  <div style={{ display: 'flex', gap: '2px', color: 'var(--sb-warning)' }}>
                    {[...Array(ratingCount)].map((_, i) => (
                      <Star key={i} size={16} fill="currentColor" />
                    ))}
                  </div>
                </div>

                <p
                  style={{
                    fontSize: '0.925rem',
                    color: 'var(--sb-text-primary)',
                    lineHeight: 1.6,
                    marginBottom: '16px'
                  }}
                >
                  {rev.content}
                </p>

                {images.length > 0 && (
                  <div style={{ display: 'flex', flexWrap: 'wrap', gap: '10px', marginBottom: '16px' }}>
                    {images.map((imgUrl, idx) => (
                      <img
                        key={idx}
                        src={resolveAssetUrl(imgUrl)}
                        alt={`Review ${idx}`}
                        style={{
                          width: '90px',
                          height: '70px',
                          objectFit: 'cover',
                          borderRadius: '8px',
                          border: '1px solid var(--sb-border)'
                        }}
                      />
                    ))}
                  </div>
                )}

                {/* Owner Reply Box */}
                {rev.ownerReply ? (
                  <div
                    style={{
                      padding: '14px 18px',
                      backgroundColor: 'var(--sb-primary-50)',
                      borderRadius: 'var(--sb-radius-md)',
                      borderLeft: '4px solid var(--sb-primary-600)',
                      fontSize: '0.85rem'
                    }}
                  >
                    <div style={{ fontWeight: 700, color: 'var(--sb-primary-900)', marginBottom: '4px' }}>
                      Phản hồi của bạn ({formatDate(rev.ownerReply.repliedAt)}):
                    </div>
                    <div style={{ color: 'var(--sb-text-secondary)', lineHeight: 1.5 }}>
                      {rev.ownerReply.content}
                    </div>
                  </div>
                ) : (
                  <div style={{ marginTop: '16px', display: 'flex', gap: '10px' }}>
                    <input
                      type="text"
                      className="form-control"
                      placeholder="Nhập câu trả lời phản hồi khách hàng..."
                      value={replyText[revId] || ''}
                      onChange={(e) => setReplyText({ ...replyText, [revId]: e.target.value })}
                    />
                    <button
                      type="button"
                      onClick={() => handleSendReply(revId)}
                      className="btn btn-primary btn-sm"
                      style={{ flexShrink: 0 }}
                      disabled={submittingId === revId}
                    >
                      <Send size={15} /> {submittingId === revId ? 'Đang gửi...' : 'Gửi phản hồi'}
                    </button>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}

export default OwnerReviewsPage;

import React, { useState, useEffect, useCallback, useRef } from 'react';
import { adminReviewService } from '../../services/adminReviewService.js';
import { useDebouncedValue } from '../../hooks/useDebouncedValue.js';
import { useToast } from '../../contexts/ToastContext.jsx';
import StatusBadge from '../../components/ui/StatusBadge.jsx';
import Pagination from '../../components/ui/Pagination.jsx';
import EmptyState from '../../components/ui/EmptyState.jsx';
import TableSkeleton from '../../components/ui/TableSkeleton.jsx';
import { MessageSquare, Search, Eye, EyeOff, Star } from 'lucide-react';
import { formatDateTime } from '../../utils/formatters.js';

export default function AdminReviewsPage() {
  const [reviews, setReviews] = useState([]);
  const [initialLoading, setInitialLoading] = useState(true);
  const [isFetching, setIsFetching] = useState(false);
  const [searchTerm, setSearchTerm] = useState('');
  const debouncedSearch = useDebouncedValue(searchTerm, 250);
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [ratingFilter, setRatingFilter] = useState('ALL');
  const [page, setPage] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const reqSeqRef = useRef(0);
  const { showToast } = useToast();
  const pageSize = 10;

  const loadData = useCallback(async () => {
    const seq = ++reqSeqRef.current;
    setIsFetching(true);
    try {
      const result = await adminReviewService.getReviews({
        keyword: debouncedSearch,
        status: statusFilter,
        rating: ratingFilter,
        page: page - 1,
        size: pageSize
      });
      if (seq !== reqSeqRef.current) return;
      setReviews(result.items);
      setTotalElements(result.meta?.totalElements ?? result.items.length);
    } catch (err) {
      if (seq === reqSeqRef.current) {
        showToast(err.message || 'Không thể tải danh sách đánh giá.', 'error');
      }
    } finally {
      if (seq === reqSeqRef.current) {
        setInitialLoading(false);
        setIsFetching(false);
      }
    }
  }, [debouncedSearch, statusFilter, ratingFilter, page, showToast]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleToggleStatus = async (review) => {
    const newStatus = review.status === 'VISIBLE' ? 'HIDDEN' : 'VISIBLE';
    try {
      await adminReviewService.updateStatus(review._id, newStatus);
      showToast(
        `Đã chuyển trạng thái đánh giá thành ${newStatus} và cập nhật lại điểm trung bình cơ sở.`,
        'success'
      );
      loadData();
    } catch (err) {
      showToast(err.message || 'Lỗi kiểm duyệt đánh giá', 'error');
    }
  };

  return (
    <div>
      <div className="sb-page-header">
        <div>
          <h1 className="sb-page-title">Kiểm duyệt đánh giá</h1>
          <p className="sb-page-subtitle sb-tabular">
            Quản lý và kiểm duyệt nội dung phản hồi từ khách hàng ({totalElements} đánh giá)
          </p>
        </div>
      </div>

      {/* Filter Card */}
      <div className="card" style={{ padding: '16px 20px', marginBottom: '20px' }}>
        <div style={{ display: 'flex', gap: '12px', flexWrap: 'wrap', alignItems: 'center' }}>
          <div style={{ flex: '1 1 240px', position: 'relative' }}>
            <Search size={18} aria-hidden="true" style={{ position: 'absolute', left: '12px', top: '50%', transform: 'translateY(-50%)', color: 'var(--sb-text-muted)', pointerEvents: 'none' }} />
            <input
              type="search"
              name="reviewSearch"
              autoComplete="off"
              aria-label="Tìm đánh giá theo nội dung, khách hàng hoặc cơ sở"
              className="form-control"
              placeholder="Tìm theo nội dung, khách hàng, cơ sở…"
              value={searchTerm}
              onChange={(e) => { setSearchTerm(e.target.value); setPage(1); }}
              style={{ width: '100%', paddingLeft: '38px' }}
            />
          </div>

          <div style={{ width: '190px' }}>
            <select
              aria-label="Lọc đánh giá theo trạng thái"
              className="form-control"
              value={statusFilter}
              onChange={(e) => { setStatusFilter(e.target.value); setPage(1); }}
              style={{ width: '100%' }}
            >
              <option value="ALL">Tất cả trạng thái</option>
              <option value="VISIBLE">Hiển thị (VISIBLE)</option>
              <option value="HIDDEN">Đã ẩn (HIDDEN)</option>
            </select>
          </div>

          <div style={{ width: '170px' }}>
            <select
              aria-label="Lọc đánh giá theo số sao"
              className="form-control"
              value={ratingFilter}
              onChange={(e) => { setRatingFilter(e.target.value); setPage(1); }}
              style={{ width: '100%' }}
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
      </div>

      {/* Reviews Table */}
      <div className="card sb-data-region" style={{ padding: '20px' }}>
        {isFetching && !initialLoading && <div className="sb-fetch-bar" aria-hidden="true" />}

        <div className={`sb-data-region-body${isFetching && !initialLoading ? ' is-fetching' : ''}`}>
          {initialLoading ? (
            <TableSkeleton rows={5} columns={6} />
          ) : reviews.length === 0 ? (
            <EmptyState
              icon={MessageSquare}
              title="Không có đánh giá nào phù hợp"
              description="Hãy thử thay đổi điều kiện tìm kiếm."
            />
          ) : (
            <div className="table-wrapper" tabIndex={0} role="region" aria-label="Bảng kiểm duyệt đánh giá">
              <table className="sb-table">
                <thead>
                  <tr>
                    <th>Khách hàng</th>
                    <th>Cơ sở & Sân</th>
                    <th>Số sao</th>
                    <th style={{ width: '38%' }}>Nội dung đánh giá</th>
                    <th>Thời gian</th>
                    <th>Trạng thái</th>
                    <th style={{ textAlign: 'right' }}>Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {reviews.map((rev) => (
                    <tr key={rev._id}>
                      <td>
                        <div style={{ fontWeight: 600, fontSize: '0.85rem' }}>
                          {rev.customer?.fullName || 'Khách hàng'}
                        </div>
                        <div style={{ fontSize: '0.75rem', color: 'var(--sb-text-muted)' }}>
                          {rev.customer?.email || ''}
                        </div>
                      </td>
                      <td>
                        <div style={{ fontWeight: 500, fontSize: '0.85rem' }}>
                          {rev.facility?.name || 'Cơ sở'}
                        </div>
                        <div style={{ fontSize: '0.75rem', color: 'var(--sb-text-muted)' }}>
                          {rev.court?.name || ''}
                        </div>
                      </td>
                      <td>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '2px', color: '#f59e0b' }} aria-label={`${rev.rating || 0} trên 5 sao`}>
                          {Array.from({ length: 5 }).map((_, i) => (
                            <Star
                              key={i}
                              size={14}
                              aria-hidden="true"
                              fill={i < (rev.rating || 0) ? '#f59e0b' : 'none'}
                              color={i < (rev.rating || 0) ? '#f59e0b' : '#d1d5db'}
                            />
                          ))}
                        </div>
                      </td>
                      <td>
                        <div style={{ fontSize: '0.85rem', lineHeight: 1.5, color: 'var(--sb-text-primary)' }}>
                          {rev.content}
                        </div>
                        {rev.ownerReply && (
                          <div style={{ marginTop: '6px', padding: '6px 10px', backgroundColor: 'var(--sb-background)', borderRadius: '6px', fontSize: '0.78rem' }}>
                            <span style={{ fontWeight: 600, color: 'var(--sb-primary-700)' }}>Chủ sân phản hồi: </span>
                            <span>{rev.ownerReply.content}</span>
                          </div>
                        )}
                      </td>
                      <td className="sb-tabular">
                        <div style={{ fontSize: '0.78rem', color: 'var(--sb-text-muted)' }}>
                          {formatDateTime(rev.createdAt)}
                        </div>
                      </td>
                      <td>
                        <StatusBadge status={rev.status} />
                      </td>
                      <td style={{ textAlign: 'right' }}>
                        <button
                          type="button"
                          className={`btn btn-sm ${rev.status === 'VISIBLE' ? 'btn-danger' : 'btn-primary'}`}
                          onClick={() => handleToggleStatus(rev)}
                          title={rev.status === 'VISIBLE' ? 'Ẩn đánh giá' : 'Hiển thị đánh giá'}
                          style={{ padding: '0 10px' }}
                        >
                          {rev.status === 'VISIBLE' ? (
                            <>
                              <EyeOff size={14} aria-hidden="true" />
                              <span>Ẩn</span>
                            </>
                          ) : (
                            <>
                              <Eye size={14} aria-hidden="true" />
                              <span>Hiện</span>
                            </>
                          )}
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          <Pagination
            currentPage={page}
            totalItems={totalElements}
            pageSize={pageSize}
            onPageChange={setPage}
          />
        </div>
      </div>
    </div>
  );
}

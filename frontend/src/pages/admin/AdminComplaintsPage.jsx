import React, { useState, useEffect, useCallback, useRef } from 'react';
import { Link } from 'react-router-dom';
import { adminComplaintService } from '../../services/adminComplaintService.js';
import { useDebouncedValue } from '../../hooks/useDebouncedValue.js';
import { useToast } from '../../contexts/ToastContext.jsx';
import StatusBadge from '../../components/ui/StatusBadge.jsx';
import Pagination from '../../components/ui/Pagination.jsx';
import EmptyState from '../../components/ui/EmptyState.jsx';
import TableSkeleton from '../../components/ui/TableSkeleton.jsx';
import { AlertCircle, Search, Eye } from 'lucide-react';
import { formatDateTime } from '../../utils/formatters.js';

export default function AdminComplaintsPage() {
  const { showToast } = useToast();
  const [complaints, setComplaints] = useState([]);
  const [initialLoading, setInitialLoading] = useState(true);
  const [isFetching, setIsFetching] = useState(false);
  const [searchTerm, setSearchTerm] = useState('');
  const debouncedSearch = useDebouncedValue(searchTerm, 250);
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [page, setPage] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const reqSeqRef = useRef(0);
  const pageSize = 10;

  const loadData = useCallback(async () => {
    const seq = ++reqSeqRef.current;
    setIsFetching(true);
    try {
      const result = await adminComplaintService.getComplaints({
        keyword: debouncedSearch,
        status: statusFilter,
        page: page - 1,
        size: pageSize
      });
      if (seq !== reqSeqRef.current) return;
      setComplaints(result.items);
      setTotalElements(result.meta?.totalElements ?? result.items.length);
    } catch (err) {
      if (seq === reqSeqRef.current) {
        showToast(err.message || 'Không thể tải danh sách khiếu nại.', 'error');
      }
    } finally {
      if (seq === reqSeqRef.current) {
        setInitialLoading(false);
        setIsFetching(false);
      }
    }
  }, [debouncedSearch, statusFilter, page, showToast]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  return (
    <div>
      <div className="sb-page-header">
        <div>
          <h1 className="sb-page-title">Quản lý khiếu nại & phản ánh</h1>
          <p className="sb-page-subtitle sb-tabular">
            Tiếp nhận và phân xử các khiếu nại giữa khách hàng và chủ sân ({totalElements} khiếu nại)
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
              name="complaintSearch"
              autoComplete="off"
              aria-label="Tìm khiếu nại theo tiêu đề, người gửi, cơ sở hoặc mã đơn"
              className="form-control"
              placeholder="Tìm theo tiêu đề, người gửi, cơ sở, mã đơn…"
              value={searchTerm}
              onChange={(e) => { setSearchTerm(e.target.value); setPage(1); }}
              style={{ width: '100%', paddingLeft: '38px' }}
            />
          </div>

          <div style={{ width: '210px' }}>
            <select
              aria-label="Lọc khiếu nại theo trạng thái"
              className="form-control"
              value={statusFilter}
              onChange={(e) => { setStatusFilter(e.target.value); setPage(1); }}
              style={{ width: '100%' }}
            >
              <option value="ALL">Tất cả trạng thái</option>
              <option value="OPEN">Mới gửi (OPEN)</option>
              <option value="IN_PROGRESS">Đang xử lý (IN_PROGRESS)</option>
              <option value="RESOLVED">Đã giải quyết (RESOLVED)</option>
              <option value="REJECTED">Bác bỏ (REJECTED)</option>
              <option value="CLOSED">Đã đóng (CLOSED)</option>
            </select>
          </div>
        </div>
      </div>

      {/* Complaints Table */}
      <div className="card sb-data-region" style={{ padding: '20px' }}>
        {isFetching && !initialLoading && <div className="sb-fetch-bar" aria-hidden="true" />}

        <div className={`sb-data-region-body${isFetching && !initialLoading ? ' is-fetching' : ''}`}>
          {initialLoading ? (
            <TableSkeleton rows={5} columns={6} />
          ) : complaints.length === 0 ? (
            <EmptyState
              icon={AlertCircle}
              title="Không tìm thấy khiếu nại nào"
              description="Hãy thử thay đổi điều kiện tìm kiếm."
            />
          ) : (
            <div className="table-wrapper" tabIndex={0} role="region" aria-label="Bảng danh sách khiếu nại">
              <table className="sb-table">
                <thead>
                  <tr>
                    <th>Tiêu đề khiếu nại</th>
                    <th>Người khiếu nại</th>
                    <th>Liên quan cơ sở / Đơn</th>
                    <th>Thời gian gửi</th>
                    <th>Trạng thái</th>
                    <th style={{ textAlign: 'right' }}>Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {complaints.map((comp) => (
                    <tr key={comp._id}>
                      <td>
                        <div style={{ fontWeight: 600, color: 'var(--sb-text-primary)' }}>
                          {comp.subject}
                        </div>
                        <div style={{ fontSize: '0.78rem', color: 'var(--sb-text-muted)', maxWidth: '300px', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                          {comp.content}
                        </div>
                      </td>
                      <td>
                        <div style={{ fontWeight: 500, fontSize: '0.85rem' }}>
                          {comp.user?.fullName || 'Người dùng'}
                        </div>
                        <div style={{ fontSize: '0.75rem', color: 'var(--sb-text-muted)' }}>
                          {comp.user?.phone || comp.user?.email || ''}
                        </div>
                      </td>
                      <td>
                        {comp.facility && (
                          <div style={{ fontSize: '0.85rem', fontWeight: 500 }}>
                            {comp.facility.name}
                          </div>
                        )}
                        {comp.booking && (
                          <div style={{ fontSize: '0.78rem', color: 'var(--sb-primary-700)' }}>
                            Đơn #{comp.booking.bookingCode}
                          </div>
                        )}
                        {!comp.facility && !comp.booking && (
                          <span style={{ fontSize: '0.78rem', color: 'var(--sb-text-muted)' }}>Khiếu nại chung</span>
                        )}
                      </td>
                      <td className="sb-tabular">
                        <div style={{ fontSize: '0.78rem', color: 'var(--sb-text-muted)' }}>
                          {formatDateTime(comp.createdAt)}
                        </div>
                      </td>
                      <td>
                        <StatusBadge status={comp.status} />
                      </td>
                      <td style={{ textAlign: 'right' }}>
                        <Link
                          to={`/admin/complaints/${comp._id}`}
                          className="btn btn-sm btn-primary"
                          style={{ padding: '0 12px' }}
                        >
                          <Eye size={14} aria-hidden="true" />
                          <span>Xử lý</span>
                        </Link>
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

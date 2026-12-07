import React, { useState, useEffect, useCallback, useRef } from 'react';
import { Link } from 'react-router-dom';
import { ownerApplicationService } from '../../services/ownerApplicationService.js';
import { useDebouncedValue } from '../../hooks/useDebouncedValue.js';
import { useToast } from '../../contexts/ToastContext.jsx';
import { formatDate } from '../../utils/formatters.js';
import { StatusBadge } from '../../components/ui/StatusBadge.jsx';
import EmptyState from '../../components/ui/EmptyState.jsx';
import Pagination from '../../components/ui/Pagination.jsx';
import TableSkeleton from '../../components/ui/TableSkeleton.jsx';
import { ShieldCheck, Eye, Search } from 'lucide-react';

export function AdminOwnerApplicationsPage() {
  const { showToast } = useToast();
  const [apps, setApps] = useState([]);
  const [statusFilter, setStatusFilter] = useState('');
  const [keyword, setKeyword] = useState('');
  const debouncedKeyword = useDebouncedValue(keyword, 250);
  const [page, setPage] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const [initialLoading, setInitialLoading] = useState(true);
  const [isFetching, setIsFetching] = useState(false);
  const reqSeqRef = useRef(0);
  const pageSize = 10;

  const loadApps = useCallback(async () => {
    const seq = ++reqSeqRef.current;
    setIsFetching(true);
    try {
      const result = await ownerApplicationService.getAdminApplications({
        status: statusFilter,
        keyword: debouncedKeyword,
        page: page - 1,
        size: pageSize
      });
      if (seq !== reqSeqRef.current) return;
      setApps(result.items);
      setTotalElements(result.meta?.totalElements ?? result.items.length);
    } catch (err) {
      if (seq === reqSeqRef.current) {
        showToast(err.message || 'Không thể tải danh sách hồ sơ đăng ký Chủ sân.', 'error');
      }
    } finally {
      if (seq === reqSeqRef.current) {
        setInitialLoading(false);
        setIsFetching(false);
      }
    }
  }, [statusFilter, debouncedKeyword, page, showToast]);

  useEffect(() => {
    loadApps();
  }, [loadApps]);

  return (
    <div>
      <div className="sb-page-header">
        <div>
          <h1 className="sb-page-title">Hồ sơ đăng ký Chủ sân</h1>
          <p className="sb-page-subtitle sb-tabular">
            Thẩm định giấy phép kinh doanh và phê duyệt quyền quản lý sân cho đối tác ({totalElements} hồ sơ)
          </p>
        </div>
      </div>

      {/* Bộ lọc & tìm kiếm */}
      <div className="card" style={{ padding: '16px 20px', marginBottom: '20px' }}>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '12px', alignItems: 'center' }}>
          <div style={{ flex: '1 1 260px', position: 'relative' }}>
            <input
              type="search"
              name="ownerAppSearch"
              autoComplete="off"
              aria-label="Tìm hồ sơ Chủ sân theo tên doanh nghiệp, người đại diện hoặc SĐT"
              className="form-control"
              placeholder="Tìm theo tên doanh nghiệp, người đại diện, SĐT…"
              value={keyword}
              onChange={(e) => { setKeyword(e.target.value); setPage(1); }}
              style={{ width: '100%', paddingRight: '36px' }}
            />
            <Search size={16} aria-hidden="true" style={{ position: 'absolute', right: '12px', top: '50%', transform: 'translateY(-50%)', color: 'var(--sb-text-muted)', pointerEvents: 'none' }} />
          </div>

          <div style={{ minWidth: '210px' }}>
            <select
              aria-label="Lọc hồ sơ theo trạng thái"
              className="form-control"
              value={statusFilter}
              onChange={(e) => { setStatusFilter(e.target.value); setPage(1); }}
              style={{ width: '100%' }}
            >
              <option value="">Tất cả trạng thái</option>
              <option value="PENDING">Chờ duyệt (PENDING)</option>
              <option value="APPROVED">Đã duyệt (APPROVED)</option>
              <option value="REJECTED">Đã từ chối (REJECTED)</option>
            </select>
          </div>
        </div>
      </div>

      <div className="card sb-data-region" style={{ padding: '20px' }}>
        {isFetching && !initialLoading && <div className="sb-fetch-bar" aria-hidden="true" />}

        <div className={`sb-data-region-body${isFetching && !initialLoading ? ' is-fetching' : ''}`}>
          {initialLoading ? (
            <TableSkeleton rows={5} columns={6} />
          ) : apps.length === 0 ? (
            <EmptyState
              icon={ShieldCheck}
              title="Chưa có hồ sơ đăng ký Chủ sân nào"
              description="Thử thay đổi bộ lọc trạng thái hoặc từ khóa tìm kiếm."
            />
          ) : (
            <div className="table-wrapper" tabIndex={0} role="region" aria-label="Bảng hồ sơ đăng ký Chủ sân">
              <table className="sb-table">
                <thead>
                  <tr>
                    <th>Tên doanh nghiệp / Hộ kinh doanh</th>
                    <th>Người đại diện</th>
                    <th>SĐT liên hệ</th>
                    <th>Địa chỉ kinh doanh</th>
                    <th>Ngày nộp</th>
                    <th>Trạng thái</th>
                    <th>Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {apps.map((a) => (
                    <tr key={a._id}>
                      <td style={{ fontWeight: 700 }}>{a.businessName}</td>
                      <td>
                        <div>{a.user?.fullName || 'N/A'}</div>
                        <div style={{ fontSize: '0.75rem', color: 'var(--sb-text-muted)' }}>{a.user?.email || ''}</div>
                      </td>
                      <td className="sb-tabular">{a.contactPhone}</td>
                      <td>
                        {[a.businessAddress?.detail, a.businessAddress?.district].filter(Boolean).join(', ')}
                      </td>
                      <td className="sb-tabular">{formatDate(a.createdAt)}</td>
                      <td><StatusBadge status={a.status} /></td>
                      <td>
                        <Link to={`/admin/owner-applications/${a._id}`} className="btn btn-secondary btn-sm">
                          <Eye size={14} aria-hidden="true" /> Thẩm định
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

export default AdminOwnerApplicationsPage;

import { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { customerComplaintService } from '../../services/customerComplaintService.js';
import { formatDateTime } from '../../utils/formatters.js';
import { StatusBadge } from '../../components/ui/StatusBadge.jsx';
import { EmptyState } from '../../components/ui/EmptyState.jsx';
import { MessageSquareWarning, Plus, ArrowRight, RefreshCw, ChevronLeft, ChevronRight } from 'lucide-react';
import { ROUTES } from '../../constants/routes.js';

const PAGE_SIZE = 10;
const STATUS_OPTIONS = [
  { value: 'ALL', label: 'Tất cả trạng thái' },
  { value: 'OPEN', label: 'Mới gửi' },
  { value: 'IN_PROGRESS', label: 'Đang xử lý' },
  { value: 'RESOLVED', label: 'Đã giải quyết' },
  { value: 'REJECTED', label: 'Bị từ chối' },
  { value: 'CLOSED', label: 'Đã đóng' }
];

export function ComplaintsPage() {
  const { user, isAuthenticated, isCustomer, loading } = useAuth();

  if (loading) {
    return <div style={{ textAlign: 'center', padding: '60px' }}>Đang tải tài khoản...</div>;
  }

  if (!isAuthenticated || !isCustomer || !user?.id) {
    return <div className="card" style={{ padding: '24px' }}>
      Vui lòng đăng nhập bằng tài khoản khách hàng. <Link to={ROUTES.LOGIN}>Đăng nhập</Link>
    </div>;
  }

  // Reset trang va du lieu khi doi tai khoan.
  return <ComplaintList key={user.id} />;
}

function ComplaintList() {
  const [status, setStatus] = useState('ALL');
  const [page, setPage] = useState(0);
  const [retry, setRetry] = useState(0);
  const [result, setResult] = useState(null);

  const requestKey = JSON.stringify([status, page, retry]);

  // Lay du lieu that, bo qua phan hoi cu khi doi bo loc hoac roi trang.
  useEffect(() => {
    let active = true;

    const loadComplaints = async () => {
      try {
        const response = await customerComplaintService.getMyComplaints({
          status, page, size: PAGE_SIZE
        });

        if (active) {
          setResult({ key: requestKey, ...response, error: '' });
        }
      } catch (err) {
        if (active) {
          setResult({
            key: requestKey,
            data: [],
            meta: null,
            error: err.message || 'Không thể tải danh sách khiếu nại.'
          });
        }
      }
    };

    loadComplaints();
    return () => { active = false; };
  }, [status, page, requestKey]);

  const currentResult = result?.key === requestKey ? result : null;
  const loading = !currentResult;
  const error = currentResult?.error || '';
  const complaints = currentResult?.data ?? [];
  const meta = currentResult?.meta;

  const handleStatusChange = event => {
    setStatus(event.target.value);
    setPage(0);
  };

  return (
    <div>
      <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', justifyContent: 'space-between', marginBottom: '24px', gap: '16px' }}>
        <div>
          <h1 style={{ fontSize: '1.65rem', marginBottom: '6px' }}>Khiếu nại & Phản ánh của tôi</h1>
          <p>Theo dõi trạng thái và kết quả xử lý các khiếu nại đã gửi.</p>
        </div>
        <Link to={ROUTES.CREATE_COMPLAINT} className="btn btn-primary btn-sm">
          <Plus size={16} /> Tạo khiếu nại mới
        </Link>
      </div>

      <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', justifyContent: 'space-between', gap: '12px', marginBottom: '16px' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
          <label htmlFor="complaint-status">Trạng thái:</label>
          <select id="complaint-status" className="form-control" value={status} onChange={handleStatusChange} style={{ width: 'auto', minWidth: '180px' }}>
            {STATUS_OPTIONS.map(option => <option key={option.value} value={option.value}>{option.label}</option>)}
          </select>
        </div>
        <button type="button" className="btn btn-secondary btn-sm" disabled={loading} onClick={() => setRetry(value => value + 1)}>
          <RefreshCw size={14} /> Làm mới
        </button>
      </div>

      {loading ? (
        <div role="status" style={{ textAlign: 'center', padding: '60px' }}>Đang tải danh sách khiếu nại...</div>
      ) : error ? (
        <div className="card" style={{ padding: '24px', textAlign: 'center' }}>
          <p role="alert" style={{ color: 'var(--sb-danger)', marginBottom: '16px' }}>{error}</p>
          <button type="button" className="btn btn-secondary" onClick={() => setRetry(value => value + 1)}>
            <RefreshCw size={16} /> Thử lại
          </button>
        </div>
      ) : (
        <>
          <p style={{ fontSize: '0.85rem', color: 'var(--sb-text-secondary)', marginBottom: '14px' }}>
            Tổng cộng {meta.totalElements} khiếu nại
          </p>

          {complaints.length === 0 ? (
            <EmptyState
              icon={MessageSquareWarning}
              title={page > 0 ? 'Không có khiếu nại ở trang này' : status === 'ALL' ? 'Không có khiếu nại nào' : 'Không có khiếu nại ở trạng thái này'}
              description={status === 'ALL' && page === 0 ? 'Bạn có thể tạo yêu cầu khi gặp vấn đề về dịch vụ sân bãi.' : 'Bạn có thể đổi bộ lọc hoặc quay về trang đầu.'}
              action={page > 0 ? (
                <button type="button" className="btn btn-secondary btn-sm" onClick={() => setPage(0)}>Về trang đầu</button>
              ) : status !== 'ALL' ? (
                <button type="button" className="btn btn-secondary btn-sm" onClick={() => { setStatus('ALL'); setPage(0); }}>Xem tất cả khiếu nại</button>
              ) : (
                <Link to={ROUTES.CREATE_COMPLAINT} className="btn btn-primary btn-sm">Tạo phản ánh mới</Link>
              )}
            />
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
              {complaints.map(complaint => (
                <div key={complaint.id} className="card card-hover" style={{ padding: '20px' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '8px', marginBottom: '8px' }}>
                    <StatusBadge status={complaint.status} customLabel={STATUS_OPTIONS.find(option => option.value === complaint.status)?.label} />
                    <span style={{ fontSize: '0.8rem', color: 'var(--sb-text-muted)' }}>Gửi lúc: {formatDateTime(complaint.createdAt) || 'Chưa xác định'}</span>
                  </div>

                  <h3 style={{ fontSize: '1.1rem', margin: '0 0 6px', overflowWrap: 'anywhere' }}>
                    <Link to={`/account/complaints/${encodeURIComponent(complaint.id)}`} style={{ color: 'var(--sb-text-primary)' }}>
                      {complaint.subject || 'Khiếu nại'}
                    </Link>
                  </h3>
                  <p style={{ fontSize: '0.875rem', color: 'var(--sb-text-secondary)', lineHeight: 1.5, marginBottom: '14px', display: '-webkit-box', WebkitLineClamp: 2, WebkitBoxOrient: 'vertical', overflow: 'hidden', overflowWrap: 'anywhere', whiteSpace: 'pre-wrap' }}>
                    {complaint.content}
                  </p>

                  <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', justifyContent: 'space-between', gap: '12px', borderTop: '1px solid var(--sb-border)', paddingTop: '12px' }}>
                    <div style={{ fontSize: '0.8rem', color: 'var(--sb-text-muted)', overflowWrap: 'anywhere' }}>
                      Cơ sở: {complaint.facilityName || 'Chưa có thông tin'}
                      <br />
                      Mã đơn: {complaint.bookingCode || 'Chưa có thông tin'}
                      <br />
                      {Array.isArray(complaint.images) ? complaint.images.length : 0} ảnh minh chứng
                      {(complaint.response || complaint.adminResolution) && ' • Đã có phản hồi xử lý'}
                    </div>
                    <Link to={`/account/complaints/${encodeURIComponent(complaint.id)}`} className="btn btn-secondary btn-sm">
                      Xem chi tiết & Phản hồi <ArrowRight size={14} />
                    </Link>
                  </div>
                </div>
              ))}
            </div>
          )}

          {meta.totalPages > 1 && page < meta.totalPages && (
            <div style={{ display: 'flex', justifyContent: 'center', alignItems: 'center', flexWrap: 'wrap', gap: '16px', marginTop: '24px' }}>
              <button type="button" className="btn btn-secondary btn-sm" disabled={page === 0} onClick={() => setPage(value => Math.max(0, value - 1))}>
                <ChevronLeft size={16} /> Trước
              </button>
              <span>Trang {page + 1}/{meta.totalPages}</span>
              <button type="button" className="btn btn-secondary btn-sm" disabled={!meta.hasNext} onClick={() => setPage(value => value + 1)}>
                Sau <ChevronRight size={16} />
              </button>
            </div>
          )}
        </>
      )}
    </div>
  );
}

export default ComplaintsPage;

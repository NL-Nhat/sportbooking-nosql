import { useState, useEffect } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { customerComplaintService } from '../../services/customerComplaintService.js';
import { formatDateTime } from '../../utils/formatters.js';
import { resolveAssetUrl } from '../../utils/fileUploadHelper.js';
import { StatusBadge } from '../../components/ui/StatusBadge.jsx';
import { ROUTES } from '../../constants/routes.js';
import { ArrowLeft, MessageSquare, Clock, RefreshCw, CheckCircle2 } from 'lucide-react';

const wrapText = { whiteSpace: 'pre-wrap', overflowWrap: 'anywhere', lineHeight: 1.6 };
const backStyle = { display: 'inline-flex', alignItems: 'center', gap: '6px', fontSize: '0.85rem', color: 'var(--sb-text-secondary)', fontWeight: 600 };

export function ComplaintDetailPage() {
  const { id } = useParams();
  const { user, isAuthenticated, isCustomer, loading } = useAuth();

  if (loading) {
    return <div role="status" style={{ textAlign: 'center', padding: '60px' }}>Đang tải tài khoản...</div>;
  }
  if (!isAuthenticated || !isCustomer || !user?.id) {
    return <div className="card" style={{ padding: '24px' }}>
      Vui lòng đăng nhập bằng tài khoản khách hàng. <Link to={ROUTES.LOGIN}>Đăng nhập</Link>
    </div>;
  }

  // Reset du lieu khi doi tai khoan hoac ID khieu nai.
  return <ComplaintDetail key={JSON.stringify([user.id, id])} id={id} />;
}

function ComplaintDetail({ id }) {
  const [retry, setRetry] = useState(0);
  const [result, setResult] = useState(null);

  useEffect(() => {
    let active = true;
    const loadComplaint = async () => {
      try {
        const complaint = await customerComplaintService.getById(id);
        if (active) setResult({ retry, complaint, error: '', notFound: false });
      } catch (err) {
        if (active) setResult({
          retry,
          complaint: null,
          error: err.status === 404 ? 'Không tìm thấy khiếu nại này.' : err.message || 'Không thể tải chi tiết khiếu nại.',
          notFound: err.status === 404
        });
      }
    };
    loadComplaint();
    return () => { active = false; };
  }, [id, retry]);

  const current = result?.retry === retry ? result : null;
  const complaint = current?.complaint;
  const response = complaint?.response;
  const resolution = complaint?.adminResolution;
  // Admin co the ghi de response bang cung noi dung xu ly.
  // Neu noi dung va thoi gian trung nhau, chi hien mot lan.
  const sameResponse = Boolean(response?.content && resolution?.note &&
    response.content === resolution.note && response.respondedAt && resolution.resolvedAt &&
    response.respondedAt === resolution.resolvedAt);
  const images = Array.isArray(complaint?.images)
    ? complaint.images.filter(path => typeof path === 'string' && path.startsWith('/uploads/'))
    : [];

  return (
    <div style={{ maxWidth: '720px' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px', marginBottom: '20px' }}>
        <Link to={ROUTES.COMPLAINTS} style={backStyle}>
          <ArrowLeft size={16} /> Quay lại danh sách khiếu nại
        </Link>
        <button type="button" className="btn btn-secondary btn-sm" disabled={!current} onClick={() => setRetry(value => value + 1)}>
          <RefreshCw size={14} /> Làm mới
        </button>
      </div>

      {!current ? (
        <div role="status" style={{ textAlign: 'center', padding: '60px' }}>Đang tải chi tiết khiếu nại...</div>
      ) : current.error ? (
        <div className="card" style={{ padding: '24px', textAlign: 'center' }}>
          <p role="alert" style={{ color: 'var(--sb-danger)', marginBottom: '16px' }}>{current.error}</p>
          {current.notFound ? (
            <Link to={ROUTES.COMPLAINTS} className="btn btn-secondary">Quay lại danh sách</Link>
          ) : (
            <button type="button" className="btn btn-secondary" onClick={() => setRetry(value => value + 1)}>Thử lại</button>
          )}
        </div>
      ) : complaint && (
        <div className="card" style={{ padding: '28px', marginBottom: '24px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '8px', marginBottom: '16px' }}>
            <StatusBadge status={complaint.status} />
            <span style={{ fontSize: '0.8rem', color: 'var(--sb-text-muted)' }}>Gửi lúc: {formatDateTime(complaint.createdAt) || 'Chưa xác định'}</span>
          </div>
          <h1 style={{ fontSize: '1.45rem', marginBottom: '12px', overflowWrap: 'anywhere' }}>{complaint.subject || 'Khiếu nại'}</h1>
          <div style={{ fontSize: '0.85rem', color: 'var(--sb-text-muted)', marginBottom: '20px', overflowWrap: 'anywhere' }}>
            <div>Cơ sở: <strong>{complaint.facilityName || 'Chưa có thông tin'}</strong></div>
            <div>Mã đơn đặt: <strong>{complaint.bookingCode || 'Chưa có thông tin'}</strong></div>
            {complaint.updatedAt && <div>Cập nhật: {formatDateTime(complaint.updatedAt)}</div>}
            {complaint.bookingId && complaint.bookingCode && <Link to={`/account/bookings/${encodeURIComponent(complaint.bookingId)}`} className="btn btn-secondary btn-sm" style={{ marginTop: '10px' }}>Xem đơn đặt sân</Link>}
          </div>
          <div style={{ backgroundColor: 'var(--sb-background)', borderRadius: 'var(--sb-radius-md)', padding: '18px', fontSize: '0.925rem', marginBottom: '24px', ...wrapText }}>
            {complaint.content}
          </div>

          {images.length > 0 && (
            <section style={{ marginBottom: '24px' }}>
              <h3 style={{ fontSize: '0.95rem', marginBottom: '10px' }}>Ảnh minh chứng ({images.length})</h3>
              <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
                {images.map((path, index) => (
                  <a key={`${path}-${index}`} href={resolveAssetUrl(path)} target="_blank" rel="noopener noreferrer" aria-label={`Mở ảnh minh chứng ${index + 1}`}>
                    <img src={resolveAssetUrl(path)} alt={`Ảnh minh chứng ${index + 1}`} loading="lazy" style={{ width: '120px', height: '90px', borderRadius: '8px', objectFit: 'cover', border: '1px solid var(--sb-border)' }} />
                  </a>
                ))}
              </div>
            </section>
          )}

          <section style={{ borderTop: '1px solid var(--sb-border)', paddingTop: '24px' }}>
            <h3 style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: '1.1rem', marginBottom: '16px' }}>
              <MessageSquare size={18} /> Phản hồi xử lý
            </h3>
            {response?.content && !sameResponse && (
              <div style={{ backgroundColor: 'var(--sb-background)', borderRadius: 'var(--sb-radius-md)', borderLeft: '4px solid var(--sb-primary-600)', padding: '18px', marginBottom: '16px' }}>
                <strong>Phản hồi mới nhất</strong>
                {response.respondedAt && <div style={{ fontSize: '0.8rem', color: 'var(--sb-text-muted)', margin: '6px 0' }}>{formatDateTime(response.respondedAt)}</div>}
                <p style={{ ...wrapText, margin: 0 }}>{response.content}</p>
              </div>
            )}
            {resolution && (
              <div style={{ backgroundColor: 'var(--sb-background)', borderRadius: 'var(--sb-radius-md)', padding: '18px', border: '1px solid var(--sb-border)' }}>
                <h4 style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '8px' }}><CheckCircle2 size={18} /> Kết quả xử lý của Admin</h4>
                {resolution.decision && <div style={{ ...wrapText, marginBottom: '8px' }}>Quyết định: <strong>{resolution.decision}</strong></div>}
                {resolution.note && <p style={{ ...wrapText, marginBottom: '8px' }}>{resolution.note}</p>}
                {resolution.resolvedAt && <div style={{ fontSize: '0.8rem', color: 'var(--sb-text-muted)' }}>Thời gian xử lý: {formatDateTime(resolution.resolvedAt)}</div>}
              </div>
            )}
            {!response?.content && !resolution && (
              <div style={{ padding: '20px', textAlign: 'center', backgroundColor: 'var(--sb-background)', borderRadius: 'var(--sb-radius-md)', color: 'var(--sb-text-secondary)', fontSize: '0.875rem' }}>
                <Clock size={18} style={{ display: 'inline', verticalAlign: 'text-bottom', marginRight: '6px' }} />
                Chưa có phản hồi xử lý cho khiếu nại này. Bạn có thể bấm Làm mới để kiểm tra lại.
              </div>
            )}
          </section>
        </div>
      )}
    </div>
  );
}

export default ComplaintDetailPage;

import React, { useState, useEffect, useCallback } from 'react';
import { useParams, useNavigate, Link } from 'react-router-dom';
import { adminComplaintService } from '../../services/adminComplaintService.js';
import { useToast } from '../../contexts/ToastContext.jsx';
import StatusBadge from '../../components/ui/StatusBadge.jsx';
import { ArrowLeft } from 'lucide-react';
import { formatDateTime } from '../../utils/formatters.js';
import { resolveAssetUrl } from '../../utils/fileUploadHelper.js';

export default function AdminComplaintDetailPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const { showToast } = useToast();

  const [complaint, setComplaint] = useState(null);
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [decision, setDecision] = useState('');
  const [replyContent, setReplyContent] = useState('');
  const [resolutionStatus, setResolutionStatus] = useState('RESOLVED');

  const loadData = useCallback(async () => {
    setLoading(true);
    try {
      const data = await adminComplaintService.getComplaintById(id);
      if (!data) {
        showToast('Không tìm thấy khiếu nại', 'error');
        navigate('/admin/complaints');
        return;
      }
      setComplaint(data);
      if (data.adminResolution?.decision) {
        setDecision(data.adminResolution.decision);
      }
      if (data.adminResolution?.note) {
        setReplyContent(data.adminResolution.note);
      } else if (data.response?.content) {
        setReplyContent(data.response.content);
      }
      if (['IN_PROGRESS', 'RESOLVED', 'REJECTED', 'CLOSED'].includes(data.status)) {
        setResolutionStatus(data.status);
      }
    } catch (err) {
      showToast(err.message || 'Không thể tải thông tin khiếu nại', 'error');
      navigate('/admin/complaints');
    } finally {
      setLoading(false);
    }
  }, [id, navigate, showToast]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleResolve = async (e) => {
    e.preventDefault();
    if (!replyContent.trim()) {
      showToast('Vui lòng nhập nội dung phản hồi xử lý', 'error');
      return;
    }

    setSubmitting(true);
    try {
      await adminComplaintService.resolveComplaint(complaint._id, {
        status: resolutionStatus,
        decision: decision.trim(),
        note: replyContent
      });
      showToast(`Đã cập nhật khiếu nại thành "${resolutionStatus}"`, 'success');
      loadData();
    } catch (err) {
      showToast(err.message || 'Lỗi khi xử lý khiếu nại', 'error');
    } finally {
      setSubmitting(false);
    }
  };

  if (loading || !complaint) {
    return <div style={{ padding: '40px', textAlign: 'center' }}>Đang tải thông tin khiếu nại...</div>;
  }

  return (
    <div>
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '24px' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: '16px', flexWrap: 'wrap' }}>
          <button
            className="btn btn-secondary"
            onClick={() => navigate('/admin/complaints')}
            style={{ padding: '8px 12px' }}
          >
            <ArrowLeft size={16} />
            <span>Quay lại</span>
          </button>
          <div>
            <h1 style={{ fontSize: '22px', fontWeight: 700, margin: '0 0 4px 0' }}>
              Xử lý khiếu nại: {complaint.subject}
            </h1>
            <div style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
              <StatusBadge status={complaint.status} />
              <span style={{ fontSize: '13px', color: 'var(--sb-text-muted)' }}>
                Gửi lúc: {formatDateTime(complaint.createdAt)}
              </span>
            </div>
          </div>
        </div>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(300px, 1fr))', gap: '20px', alignItems: 'start' }}>
        {/* Left Column */}
        <div style={{ gridColumn: 'span 2', display: 'flex', flexDirection: 'column', gap: '20px' }}>
          {/* Complaint Details */}
          <div className="card" style={{ padding: '24px' }}>
            <h2 style={{ fontSize: '16px', fontWeight: 600, margin: '0 0 16px 0', borderBottom: '1px solid var(--sb-border)', paddingBottom: '10px' }}>
              Nội dung khiếu nại
            </h2>
            <div style={{ fontSize: '15px', lineHeight: 1.6, color: 'var(--sb-text-primary)', whiteSpace: 'pre-wrap' }}>
              {complaint.content}
            </div>

            {complaint.images && complaint.images.length > 0 && (
              <div style={{ marginTop: '20px' }}>
                <div style={{ fontSize: '13px', fontWeight: 600, marginBottom: '8px', color: 'var(--sb-text-secondary)' }}>
                  Hình ảnh / Bằng chứng đính kèm:
                </div>
                <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
                  {complaint.images.map((img, idx) => (
                    <img
                      key={idx}
                      src={resolveAssetUrl(img)}
                      alt="Proof"
                      style={{ width: '120px', height: '120px', borderRadius: '8px', objectFit: 'cover', border: '1px solid var(--sb-border)' }}
                    />
                  ))}
                </div>
              </div>
            )}
          </div>

          {/* Admin Response Form */}
          <div className="card" style={{ padding: '24px' }}>
            <h2 style={{ fontSize: '16px', fontWeight: 600, margin: '0 0 16px 0', borderBottom: '1px solid var(--sb-border)', paddingBottom: '10px' }}>
              Phản hồi & Quyết định phân xử của Quản trị viên
            </h2>

            {complaint.response && (
              <div style={{ backgroundColor: 'var(--sb-background)', padding: '16px', borderRadius: '8px', marginBottom: '16px' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: '8px', flexWrap: 'wrap', gap: '6px' }}>
                  <span style={{ fontWeight: 600, color: 'var(--sb-primary-700)' }}>
                    Phản hồi gần nhất bởi: {complaint.responder?.fullName || 'Chủ sân / Quản trị viên'}
                  </span>
                  <span style={{ fontSize: '12px', color: 'var(--sb-text-muted)' }}>
                    {formatDateTime(complaint.response.respondedAt)}
                  </span>
                </div>
                <div style={{ fontSize: '14px', lineHeight: 1.6 }}>{complaint.response.content}</div>
              </div>
            )}

            {complaint.adminResolution && (
              <div style={{ backgroundColor: 'var(--sb-primary-50)', padding: '16px', borderRadius: '8px', marginBottom: '20px', border: '1px solid var(--sb-primary-200)' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: '6px', flexWrap: 'wrap', gap: '6px' }}>
                  <span style={{ fontWeight: 700, color: 'var(--sb-primary-900)' }}>
                    Quyết định Admin ({complaint.resolver?.fullName || 'Admin'}): {complaint.adminResolution.decision}
                  </span>
                  <span style={{ fontSize: '12px', color: 'var(--sb-text-muted)' }}>
                    {formatDateTime(complaint.adminResolution.resolvedAt)}
                  </span>
                </div>
                <div style={{ fontSize: '14px', lineHeight: 1.6 }}>{complaint.adminResolution.note}</div>
              </div>
            )}

            <form onSubmit={handleResolve}>
              <div style={{ marginBottom: '16px' }}>
                <label className="form-label">Quyết định trạng thái xử lý</label>
                <select
                  className="form-control"
                  value={resolutionStatus}
                  onChange={(e) => setResolutionStatus(e.target.value)}
                >
                  <option value="IN_PROGRESS">Đang tiếp tục xác minh (IN_PROGRESS)</option>
                  <option value="RESOLVED">Chấp thuận & Giải quyết xong (RESOLVED)</option>
                  <option value="REJECTED">Từ chối / Bác bỏ khiếu nại (REJECTED)</option>
                  <option value="CLOSED">Đóng khiếu nại (CLOSED)</option>
                </select>
              </div>

              <div style={{ marginBottom: '16px' }}>
                <label className="form-label">Tóm tắt quyết định (Decision)</label>
                <input
                  type="text"
                  className="form-control"
                  placeholder="Ví dụ: Chấp thuận hoàn tiền cho khách hàng / Cảnh cáo cơ sở..."
                  value={decision}
                  onChange={(e) => setDecision(e.target.value)}
                />
              </div>

              <div style={{ marginBottom: '20px' }}>
                <label className="form-label">Nội dung kết luận gửi cho người dùng *</label>
                <textarea
                  className="form-control"
                  rows={4}
                  placeholder="Nhập chi tiết hướng xử lý (hoàn tiền, cảnh cáo cơ sở, lý do bác bỏ...)..."
                  value={replyContent}
                  onChange={(e) => setReplyContent(e.target.value)}
                  required
                />
              </div>

              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '12px' }}>
                <button type="submit" className="btn btn-primary" disabled={submitting}>
                  {submitting ? 'Đang cập nhật...' : 'Cập nhật kết quả giải quyết'}
                </button>
              </div>
            </form>
          </div>
        </div>

        {/* Right Column: User & Related Entities */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
          <div className="card" style={{ padding: '20px' }}>
            <h2 style={{ fontSize: '16px', fontWeight: 600, margin: '0 0 16px 0', borderBottom: '1px solid var(--sb-border)', paddingBottom: '10px' }}>
              Người gửi khiếu nại
            </h2>
            <div style={{ display: 'flex', flexDirection: 'column', gap: '10px', fontSize: '14px' }}>
              <div><strong>Họ và tên:</strong> {complaint.user?.fullName || 'N/A'}</div>
              <div><strong>Số điện thoại:</strong> {complaint.user?.phone || 'N/A'}</div>
              <div><strong>Email:</strong> {complaint.user?.email || 'N/A'}</div>
              <div><strong>ID tài khoản:</strong> <code>{complaint.userId}</code></div>
            </div>
          </div>

          {(complaint.facility || complaint.booking) && (
            <div className="card" style={{ padding: '20px' }}>
              <h2 style={{ fontSize: '16px', fontWeight: 600, margin: '0 0 16px 0', borderBottom: '1px solid var(--sb-border)', paddingBottom: '10px' }}>
                Thông tin liên quan
              </h2>
              {complaint.facility && (
                <div style={{ marginBottom: '12px', fontSize: '14px' }}>
                  <div style={{ color: 'var(--sb-text-secondary)', fontSize: '12px' }}>Cơ sở liên quan</div>
                  <Link to="/admin/facilities" style={{ fontWeight: 600, color: 'var(--sb-primary-700)' }}>
                    {complaint.facility.name}
                  </Link>
                </div>
              )}
              {complaint.booking && (
                <div style={{ fontSize: '14px' }}>
                  <div style={{ color: 'var(--sb-text-secondary)', fontSize: '12px' }}>Đơn đặt sân liên quan</div>
                  <div style={{ fontWeight: 600, color: 'var(--sb-primary-700)' }}>
                    #{complaint.booking.bookingCode} {complaint.booking.bookingDate ? `(${complaint.booking.bookingDate})` : ''}
                  </div>
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

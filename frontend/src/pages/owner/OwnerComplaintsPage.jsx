import React, { useState, useEffect, useCallback } from 'react';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { ownerComplaintService } from '../../services/ownerComplaintService.js';
import { ownerFacilityService } from '../../services/ownerFacilityService.js';
import { formatDate } from '../../utils/formatters.js';
import { resolveAssetUrl } from '../../utils/fileUploadHelper.js';
import { StatusBadge } from '../../components/ui/StatusBadge.jsx';
import { Modal } from '../../components/ui/Modal.jsx';
import { EmptyState } from '../../components/ui/EmptyState.jsx';
import { useToast } from '../../contexts/ToastContext.jsx';
import { MessageSquareWarning, MessageSquare, Send, AlertCircle, RefreshCw } from 'lucide-react';

export function OwnerComplaintsPage() {
  const { user } = useAuth();
  const { showToast } = useToast();

  const [complaints, setComplaints] = useState([]);
  const [facilities, setFacilities] = useState([]);
  const [selectedFacility, setSelectedFacility] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [selectedComp, setSelectedComp] = useState(null);
  const [responseText, setResponseText] = useState('');
  const [loading, setLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState('');
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    if (!user) return;
    ownerFacilityService
      .getMyFacilities()
      .catch(() => [])
      .then((facList) => {
        setFacilities(facList);
      });
  }, [user]);

  const fetchComplaints = useCallback(async () => {
    if (!user) return;
    setLoading(true);
    setErrorMessage('');
    try {
      const list = await ownerComplaintService.getOwnerComplaints({
        facilityId: selectedFacility,
        status: statusFilter
      });
      setComplaints(list);
    } catch (err) {
      setErrorMessage(err?.message || 'Không thể tải danh sách khiếu nại từ máy chủ.');
    } finally {
      setLoading(false);
    }
  }, [user, selectedFacility, statusFilter]);

  useEffect(() => {
    fetchComplaints();
  }, [fetchComplaints]);

  const handleRespond = async (e) => {
    e.preventDefault();
    if (!selectedComp || !responseText.trim()) return;

    setSubmitting(true);
    try {
      const compId = selectedComp.id || selectedComp._id;
      const updated = await ownerComplaintService.respondComplaint(compId, responseText.trim());
      setComplaints((prev) =>
        prev.map((item) => ((item.id || item._id) === compId ? updated : item))
      );
      showToast('Đã gửi phản hồi giải trình khiếu nại thành công!', 'success');
      setSelectedComp(null);
      setResponseText('');
    } catch (err) {
      showToast(err?.message || 'Không thể gửi phản hồi giải trình.', 'error');
    } finally {
      setSubmitting(false);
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
          <h1 style={{ fontSize: '1.65rem', marginBottom: '6px' }}>Khiếu nại cơ sở</h1>
          <p style={{ color: 'var(--sb-text-secondary)' }}>
            Tiếp nhận và gửi giải trình đối với các phản ánh về chất lượng dịch vụ, cơ sở vật chất từ khách hàng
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
            style={{ minWidth: '185px' }}
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
          >
            <option value="ALL">Tất cả trạng thái</option>
            <option value="OPEN">Chờ xử lý</option>
            <option value="IN_PROGRESS">Đang xử lý</option>
            <option value="RESOLVED">Đã giải quyết</option>
            <option value="REJECTED">Đã từ chối</option>
          </select>
        </div>
      </div>

      {loading ? (
        <div style={{ textAlign: 'center', padding: '60px' }}>
          Đang tải danh sách khiếu nại từ máy chủ...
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
          <h3 style={{ fontSize: '1.1rem', marginBottom: '8px' }}>Không thể tải danh sách khiếu nại</h3>
          <p style={{ color: 'var(--sb-text-secondary)', marginBottom: '16px' }}>{errorMessage}</p>
          <button type="button" onClick={fetchComplaints} className="btn btn-primary btn-sm">
            <RefreshCw size={15} /> Thử lại
          </button>
        </div>
      ) : complaints.length === 0 ? (
        <EmptyState
          icon={MessageSquareWarning}
          title="Không có khiếu nại nào"
          description="Cơ sở của bạn hiện không có khiếu nại nào khớp với bộ lọc hiện tại."
        />
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          {complaints.map((c) => {
            const cId = c.id || c._id;
            const images = Array.isArray(c.images) ? c.images : [];
            const resp = c.response || c.ownerResponse;

            return (
              <div key={cId} className="card" style={{ padding: '24px' }}>
                <div
                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    marginBottom: '12px'
                  }}
                >
                  <StatusBadge status={c.status} />
                  <span style={{ fontSize: '0.8rem', color: 'var(--sb-text-muted)' }}>
                    {formatDate(c.createdAt)}
                  </span>
                </div>

                <h3 style={{ fontSize: '1.15rem', margin: '0 0 6px' }}>{c.subject}</h3>
                <div style={{ fontSize: '0.825rem', color: 'var(--sb-text-muted)', marginBottom: '12px' }}>
                  Người gửi: <strong>{c.user?.fullName || 'Khách hàng'}</strong> • Cơ sở:{' '}
                  <strong>{c.facility?.name || 'Cơ sở thể thao'}</strong>
                  {c.bookingCode && (
                    <>
                      {' '}
                      • Mã đơn: <strong style={{ fontFamily: 'monospace' }}>{c.bookingCode}</strong>
                    </>
                  )}
                </div>

                <p
                  style={{
                    fontSize: '0.9rem',
                    color: 'var(--sb-text-primary)',
                    lineHeight: 1.6,
                    marginBottom: '16px'
                  }}
                >
                  {c.content}
                </p>

                {images.length > 0 && (
                  <div style={{ display: 'flex', flexWrap: 'wrap', gap: '10px', marginBottom: '16px' }}>
                    {images.map((imgUrl, idx) => (
                      <img
                        key={idx}
                        src={resolveAssetUrl(imgUrl)}
                        alt={`Complaint ${idx}`}
                        style={{
                          width: '96px',
                          height: '72px',
                          objectFit: 'cover',
                          borderRadius: '8px',
                          border: '1px solid var(--sb-border)'
                        }}
                      />
                    ))}
                  </div>
                )}

                {resp ? (
                  <div
                    style={{
                      padding: '14px 18px',
                      backgroundColor: 'var(--sb-success-bg)',
                      borderRadius: 'var(--sb-radius-md)',
                      fontSize: '0.85rem'
                    }}
                  >
                    <div style={{ fontWeight: 700, color: 'var(--sb-success)', marginBottom: '4px' }}>
                      Phản hồi giải trình đã gửi ({formatDate(resp.respondedAt)}):
                    </div>
                    <div style={{ color: 'var(--sb-text-primary)' }}>{resp.content}</div>
                  </div>
                ) : (
                  <button
                    type="button"
                    onClick={() => {
                      setSelectedComp(c);
                      setResponseText('');
                    }}
                    className="btn btn-primary btn-sm"
                  >
                    <MessageSquare size={14} /> Gửi phản hồi giải trình
                  </button>
                )}
              </div>
            );
          })}
        </div>
      )}

      {/* Modal Phản hồi khiếu nại */}
      <Modal
        isOpen={Boolean(selectedComp)}
        onClose={() => setSelectedComp(null)}
        title="Phản hồi giải trình khiếu nại"
      >
        <form onSubmit={handleRespond}>
          <div style={{ fontSize: '0.9rem', marginBottom: '14px' }}>
            Khiếu nại: <strong>{selectedComp?.subject}</strong>
          </div>

          <div className="form-group">
            <label className="form-label">
              Nội dung giải trình & phương án khắc phục <span className="required">*</span>
            </label>
            <textarea
              className="form-control"
              rows={4}
              placeholder="Giải thích nguyên nhân và phương án khắc phục cho khách hàng & Ban quản trị..."
              value={responseText}
              onChange={(e) => setResponseText(e.target.value)}
              required
            />
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '20px' }}>
            <button
              type="button"
              onClick={() => setSelectedComp(null)}
              className="btn btn-secondary"
              disabled={submitting}
            >
              Hủy
            </button>
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              <Send size={15} /> {submitting ? 'Đang gửi...' : 'Gửi giải trình'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}

export default OwnerComplaintsPage;

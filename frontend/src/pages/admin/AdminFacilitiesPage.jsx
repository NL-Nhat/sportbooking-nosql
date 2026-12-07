import React, { useState, useEffect, useCallback, useRef } from 'react';
import { adminFacilityService } from '../../services/adminFacilityService.js';
import { useDebouncedValue } from '../../hooks/useDebouncedValue.js';
import { formatDate } from '../../utils/formatters.js';
import { resolveAssetUrl } from '../../utils/fileUploadHelper.js';
import { StatusBadge } from '../../components/ui/StatusBadge.jsx';
import { Modal } from '../../components/ui/Modal.jsx';
import { EmptyState } from '../../components/ui/EmptyState.jsx';
import TableSkeleton from '../../components/ui/TableSkeleton.jsx';
import { useToast } from '../../contexts/ToastContext.jsx';
import {
  Building2,
  MapPin,
  Search,
  CheckCircle2,
  XCircle,
  Eye,
  User,
  Clock
} from 'lucide-react';

export function AdminFacilitiesPage() {
  const { showToast } = useToast();
  const [facilities, setFacilities] = useState([]);
  const [statusFilter, setStatusFilter] = useState('');
  const [search, setSearch] = useState('');
  const debouncedSearch = useDebouncedValue(search, 250);
  const [initialLoading, setInitialLoading] = useState(true);
  const [isFetching, setIsFetching] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const reqSeqRef = useRef(0);

  const [selectedFacility, setSelectedFacility] = useState(null);
  const [rejectModalOpen, setRejectModalOpen] = useState(false);
  const [rejectReason, setRejectReason] = useState('');

  const loadFacilities = useCallback(async () => {
    const seq = ++reqSeqRef.current;
    setIsFetching(true);
    try {
      const result = await adminFacilityService.getFacilities({
        status: statusFilter,
        keyword: debouncedSearch
      });
      if (seq !== reqSeqRef.current) return;
      setFacilities(result.items);
    } catch (err) {
      if (seq === reqSeqRef.current) {
        showToast(err.message || 'Không thể tải danh sách cơ sở thể thao.', 'error');
      }
    } finally {
      if (seq === reqSeqRef.current) {
        setInitialLoading(false);
        setIsFetching(false);
      }
    }
  }, [statusFilter, debouncedSearch, showToast]);

  useEffect(() => {
    loadFacilities();
  }, [loadFacilities]);

  const pendingCount = facilities.filter((f) => f.status === 'PENDING').length;

  const handleApprove = async (facility) => {
    setSubmitting(true);
    try {
      await adminFacilityService.approveFacility(facility._id);
      showToast(
        `Đã phê duyệt cơ sở "${facility.name}" chuyển sang hoạt động (APPROVED).`,
        'success'
      );
      setSelectedFacility(null);
      loadFacilities();
    } catch (err) {
      showToast(err.message || 'Phê duyệt cơ sở thất bại.', 'error');
    } finally {
      setSubmitting(false);
    }
  };

  const handleOpenRejectModal = (facility) => {
    setSelectedFacility(facility);
    setRejectReason('');
    setRejectModalOpen(true);
  };

  const handleConfirmReject = async (e) => {
    e.preventDefault();
    if (!selectedFacility) return;
    if (!rejectReason.trim()) {
      showToast('Vui lòng nhập lý do từ chối cơ sở thể thao.', 'warning');
      return;
    }
    setSubmitting(true);
    try {
      await adminFacilityService.rejectFacility(selectedFacility._id, rejectReason);
      showToast(`Đã từ chối cơ sở "${selectedFacility.name}".`, 'info');
      setRejectModalOpen(false);
      setSelectedFacility(null);
      loadFacilities();
    } catch (err) {
      showToast(err.message || 'Từ chối cơ sở thất bại.', 'error');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div>
      <div className="sb-page-header">
        <div>
          <h1 className="sb-page-title">Xét duyệt cơ sở thể thao</h1>
          <p className="sb-page-subtitle">
            Kiểm tra thông tin địa điểm, hình ảnh và phê duyệt các cơ sở thể thao mới do Chủ sân tạo trước khi hiển thị công khai
          </p>
        </div>

        {pendingCount > 0 && (
          <div className="badge badge-warning sb-tabular" style={{ padding: '8px 14px', fontSize: '0.825rem' }}>
            <Clock size={15} aria-hidden="true" /> Có {pendingCount} cơ sở mới đang chờ duyệt
          </div>
        )}
      </div>

      {/* Bộ lọc & Tìm kiếm */}
      <div className="card" style={{ padding: '16px 20px', marginBottom: '20px' }}>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '12px', alignItems: 'center' }}>
          <div style={{ position: 'relative', flex: '1 1 280px', maxWidth: '420px' }}>
            <input
              type="search"
              name="facilitySearch"
              autoComplete="off"
              aria-label="Tìm cơ sở theo tên, chủ sân hoặc địa chỉ"
              className="form-control"
              placeholder="Tìm theo tên cơ sở, chủ sân hoặc địa chỉ…"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              style={{ width: '100%', paddingRight: '36px' }}
            />
            <Search size={16} aria-hidden="true" style={{ position: 'absolute', right: '12px', top: '50%', transform: 'translateY(-50%)', color: 'var(--sb-text-muted)', pointerEvents: 'none' }} />
          </div>

          <div style={{ flex: '0 0 240px' }}>
            <select
              aria-label="Lọc cơ sở theo trạng thái"
              className="form-control"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
              style={{ width: '100%' }}
            >
              <option value="">Tất cả trạng thái</option>
              <option value="PENDING">Chờ duyệt (PENDING)</option>
              <option value="APPROVED">Đã duyệt hoạt động (APPROVED)</option>
              <option value="REJECTED">Đã từ chối (REJECTED)</option>
              <option value="SUSPENDED">Tạm đình chỉ (SUSPENDED)</option>
              <option value="INACTIVE">Ngừng hoạt động (INACTIVE)</option>
            </select>
          </div>
        </div>
      </div>

      {/* Danh sách cơ sở */}
      <div className="card sb-data-region" style={{ padding: '20px' }}>
        {isFetching && !initialLoading && <div className="sb-fetch-bar" aria-hidden="true" />}

        <div className={`sb-data-region-body${isFetching && !initialLoading ? ' is-fetching' : ''}`}>
          {initialLoading ? (
            <TableSkeleton rows={5} columns={7} />
          ) : facilities.length === 0 ? (
            <EmptyState
              icon={Building2}
              title="Không có cơ sở thể thao nào khớp bộ lọc"
              description="Hiện chưa có cơ sở thể thao nào trong trạng thái này."
            />
          ) : (
            <div className="table-wrapper" tabIndex={0} role="region" aria-label="Bảng xét duyệt cơ sở thể thao">
              <table className="sb-table">
                <thead>
                  <tr>
                    <th>Hình ảnh</th>
                    <th>Tên cơ sở thể thao</th>
                    <th>Chủ sân sở hữu</th>
                    <th>Địa chỉ</th>
                    <th>Tiện ích</th>
                    <th>Ngày tạo</th>
                    <th>Trạng thái</th>
                    <th>Thao tác duyệt</th>
                  </tr>
                </thead>
                <tbody>
                  {facilities.map((fac) => (
                    <tr key={fac._id}>
                      <td style={{ width: '84px' }}>
                        <img
                          src={resolveAssetUrl(
                            fac.images?.[0],
                            'https://images.unsplash.com/photo-1534438327276-14e5300c3a48?auto=format&fit=crop&w=200&q=80'
                          )}
                          alt={fac.name}
                          width={68}
                          height={48}
                          loading="lazy"
                          style={{ width: '68px', height: '48px', borderRadius: '6px', objectFit: 'cover' }}
                        />
                      </td>
                      <td>
                        <div style={{ fontWeight: 700, color: 'var(--sb-text-primary)' }}>{fac.name}</div>
                        <div className="sb-tabular" style={{ fontSize: '0.75rem', color: 'var(--sb-text-muted)' }}>
                          Quy mô: {fac.courtCount ?? 0} sân
                        </div>
                      </td>
                      <td>
                        <div style={{ fontWeight: 600 }}>{fac.owner?.fullName || 'Chủ sân đối tác'}</div>
                        <div style={{ fontSize: '0.75rem', color: 'var(--sb-text-muted)' }}>
                          {fac.owner?.phone || fac.owner?.email || ''}
                        </div>
                      </td>
                      <td>
                        <div style={{ fontSize: '0.85rem' }}>{fac.address?.detail}</div>
                        <div style={{ fontSize: '0.75rem', color: 'var(--sb-text-muted)' }}>
                          {[fac.address?.ward, fac.address?.district, fac.address?.province].filter(Boolean).join(', ')}
                        </div>
                      </td>
                      <td>
                        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '4px', maxWidth: '200px' }}>
                          {(fac.amenities || []).slice(0, 3).map((am, idx) => (
                            <span key={idx} className="badge badge-default" style={{ fontSize: '0.7rem' }}>
                              {am}
                            </span>
                          ))}
                          {(fac.amenities || []).length > 3 && (
                            <span className="sb-tabular" style={{ fontSize: '0.72rem', color: 'var(--sb-text-muted)' }}>
                              +{fac.amenities.length - 3}
                            </span>
                          )}
                        </div>
                      </td>
                      <td className="sb-tabular">{formatDate(fac.createdAt)}</td>
                      <td>
                        <StatusBadge status={fac.status} />
                      </td>
                      <td>
                        <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
                          <button
                            type="button"
                            onClick={() => setSelectedFacility(fac)}
                            className="btn btn-secondary btn-sm"
                          >
                            <Eye size={14} aria-hidden="true" /> Xem
                          </button>
                          {fac.status === 'PENDING' && (
                            <>
                              <button
                                type="button"
                                onClick={() => handleApprove(fac)}
                                className="btn btn-primary btn-sm"
                                disabled={submitting}
                              >
                                <CheckCircle2 size={14} aria-hidden="true" /> Duyệt
                              </button>
                              <button
                                type="button"
                                onClick={() => handleOpenRejectModal(fac)}
                                className="btn btn-danger btn-sm"
                                disabled={submitting}
                              >
                                <XCircle size={14} aria-hidden="true" /> Từ chối
                              </button>
                            </>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </div>

      {/* Modal Chi tiết Cơ sở & Duyệt */}
      <Modal
        isOpen={Boolean(selectedFacility) && !rejectModalOpen}
        onClose={() => setSelectedFacility(null)}
        title="Chi tiết Cơ sở thể thao cần thẩm định"
      >
        {selectedFacility && (
          <div>
            <div style={{ height: '190px', borderRadius: '10px', overflow: 'hidden', marginBottom: '16px', position: 'relative' }}>
              <img
                src={resolveAssetUrl(
                  selectedFacility.images?.[0],
                  'https://images.unsplash.com/photo-1534438327276-14e5300c3a48?auto=format&fit=crop&w=800&q=80'
                )}
                alt={selectedFacility.name}
                width={512}
                height={190}
                style={{ width: '100%', height: '100%', objectFit: 'cover' }}
              />
              <div style={{ position: 'absolute', top: '12px', right: '12px' }}>
                <StatusBadge status={selectedFacility.status} />
              </div>
            </div>

            <h3 style={{ fontSize: '1.25rem', marginBottom: '8px' }}>{selectedFacility.name}</h3>
            <p style={{ color: 'var(--sb-text-secondary)', fontSize: '0.9rem', marginBottom: '16px' }}>
              {selectedFacility.description || 'Chưa có mô tả chi tiết.'}
            </p>

            <div style={{
              display: 'flex',
              flexDirection: 'column',
              gap: '10px',
              padding: '14px',
              backgroundColor: 'var(--sb-background)',
              borderRadius: '10px',
              fontSize: '0.875rem',
              marginBottom: '16px'
            }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                <User size={16} color="var(--sb-primary-600)" aria-hidden="true" />
                <span>
                  Chủ sân: <strong>{selectedFacility.owner?.fullName || 'Chủ sân đối tác'}</strong>
                </span>
              </div>
              <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                <MapPin size={16} color="var(--sb-primary-600)" aria-hidden="true" />
                <span>
                  Địa chỉ:{' '}
                  <strong>
                    {[
                      selectedFacility.address?.detail,
                      selectedFacility.address?.ward,
                      selectedFacility.address?.district,
                      selectedFacility.address?.province
                    ]
                      .filter(Boolean)
                      .join(', ')}
                  </strong>
                </span>
              </div>
              {selectedFacility.location?.coordinates && (
                <div className="sb-tabular" style={{ fontSize: '0.8rem', color: 'var(--sb-text-muted)' }}>
                  Tọa độ GPS (Lng, Lat): [{selectedFacility.location.coordinates[0]}, {selectedFacility.location.coordinates[1]}]
                </div>
              )}
            </div>

            {Array.isArray(selectedFacility.amenities) && selectedFacility.amenities.length > 0 && (
              <div style={{ marginBottom: '20px' }}>
                <div style={{ fontSize: '0.825rem', fontWeight: 600, marginBottom: '8px' }}>Tiện ích đăng ký:</div>
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: '6px' }}>
                  {selectedFacility.amenities.map((am, i) => (
                    <span key={i} className="badge badge-info">
                      {am}
                    </span>
                  ))}
                </div>
              </div>
            )}

            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', borderTop: '1px solid var(--sb-border)', paddingTop: '16px' }}>
              <button type="button" onClick={() => setSelectedFacility(null)} className="btn btn-secondary">
                Đóng
              </button>
              {selectedFacility.status === 'PENDING' && (
                <>
                  <button
                    type="button"
                    onClick={() => handleOpenRejectModal(selectedFacility)}
                    className="btn btn-danger"
                    disabled={submitting}
                  >
                    <XCircle size={16} aria-hidden="true" /> Từ chối
                  </button>
                  <button
                    type="button"
                    onClick={() => handleApprove(selectedFacility)}
                    className="btn btn-primary"
                    disabled={submitting}
                  >
                    <CheckCircle2 size={16} aria-hidden="true" /> Phê duyệt cho hoạt động
                  </button>
                </>
              )}
            </div>
          </div>
        )}
      </Modal>

      {/* Modal Từ chối Cơ sở */}
      <Modal
        isOpen={rejectModalOpen}
        onClose={() => setRejectModalOpen(false)}
        title={`Từ chối cơ sở: ${selectedFacility?.name || ''}`}
      >
        <form onSubmit={handleConfirmReject}>
          <div className="form-group">
            <label htmlFor="facility-reject-reason" className="form-label">
              Lý do từ chối cơ sở thể thao <span className="required">*</span>
            </label>
            <textarea
              id="facility-reject-reason"
              className="form-control"
              rows={4}
              placeholder="Ví dụ: Địa chỉ cơ sở chưa rõ ràng, hình ảnh sân chưa đúng thực tế…"
              value={rejectReason}
              onChange={(e) => setRejectReason(e.target.value)}
              required
            />
          </div>
          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '16px' }}>
            <button type="button" onClick={() => setRejectModalOpen(false)} className="btn btn-secondary">
              Hủy
            </button>
            <button type="submit" className="btn btn-danger" disabled={submitting}>
              {submitting ? 'Đang xử lý…' : 'Xác nhận từ chối'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}

export default AdminFacilitiesPage;

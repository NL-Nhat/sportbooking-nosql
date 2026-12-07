import React, { useState, useEffect, useCallback, useRef } from 'react';
import { adminUserService } from '../../services/adminUserService.js';
import { useDebouncedValue } from '../../hooks/useDebouncedValue.js';
import { formatDate } from '../../utils/formatters.js';
import { resolveAssetUrl } from '../../utils/fileUploadHelper.js';
import { StatusBadge } from '../../components/ui/StatusBadge.jsx';
import { Modal } from '../../components/ui/Modal.jsx';
import Pagination from '../../components/ui/Pagination.jsx';
import EmptyState from '../../components/ui/EmptyState.jsx';
import TableSkeleton from '../../components/ui/TableSkeleton.jsx';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { useToast } from '../../contexts/ToastContext.jsx';
import { Search, UserX, UserCheck, Eye, Users } from 'lucide-react';

export function AdminUsersPage() {
  const { user: currentAdmin } = useAuth();
  const { showToast } = useToast();
  const [users, setUsers] = useState([]);
  const [search, setSearch] = useState('');
  const debouncedSearch = useDebouncedValue(search, 250);
  const [roleFilter, setRoleFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const [selectedUser, setSelectedUser] = useState(null);
  const [detailUser, setDetailUser] = useState(null);
  const [banModal, setBanModal] = useState(false);
  const [banReason, setBanReason] = useState('');
  const [initialLoading, setInitialLoading] = useState(true);
  const [isFetching, setIsFetching] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const reqSeqRef = useRef(0);
  const pageSize = 10;

  const loadUsers = useCallback(async () => {
    const seq = ++reqSeqRef.current;
    setIsFetching(true);
    try {
      const result = await adminUserService.getUsers({
        keyword: debouncedSearch,
        role: roleFilter,
        status: statusFilter,
        page: page - 1,
        size: pageSize
      });
      if (seq !== reqSeqRef.current) return;
      setUsers(result.items);
      setTotalElements(result.meta?.totalElements ?? result.items.length);
    } catch (err) {
      if (seq === reqSeqRef.current) {
        showToast(err.message || 'Không thể tải danh sách người dùng.', 'error');
      }
    } finally {
      if (seq === reqSeqRef.current) {
        setInitialLoading(false);
        setIsFetching(false);
      }
    }
  }, [debouncedSearch, roleFilter, statusFilter, page, showToast]);

  useEffect(() => {
    loadUsers();
  }, [loadUsers]);

  const handleViewDetail = async (userId) => {
    try {
      const detail = await adminUserService.getUserById(userId);
      setDetailUser(detail);
    } catch (err) {
      showToast(err.message || 'Không thể tải chi tiết người dùng.', 'error');
    }
  };

  const handleToggleStatus = async (userObj) => {
    if (!userObj) return;
    const newStatus = userObj.status === 'BANNED' ? 'ACTIVE' : 'BANNED';
    setSubmitting(true);
    try {
      await adminUserService.updateUserStatus(userObj._id, {
        status: newStatus,
        reason: banReason
      });
      showToast(
        newStatus === 'BANNED'
          ? `Đã khóa tài khoản ${userObj.fullName} và thu hồi toàn bộ phiên đăng nhập!`
          : `Đã mở khóa tài khoản ${userObj.fullName}!`,
        'success'
      );
      setBanModal(false);
      setBanReason('');
      setSelectedUser(null);
      loadUsers();
    } catch (err) {
      showToast(err.message || 'Không thể thay đổi trạng thái tài khoản.', 'error');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div>
      <div className="sb-page-header">
        <div>
          <h1 className="sb-page-title">Quản lý người dùng</h1>
          <p className="sb-page-subtitle sb-tabular">
            Danh sách toàn bộ tài khoản khách hàng, đối tác chủ sân và quản trị viên ({totalElements} tài khoản)
          </p>
        </div>
      </div>

      {/* Filter bar */}
      <div className="card" style={{ padding: '16px 20px', marginBottom: '20px' }}>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '12px', alignItems: 'center' }}>
          <div style={{ flex: '1 1 240px', position: 'relative' }}>
            <input
              type="search"
              name="userSearch"
              autoComplete="off"
              aria-label="Tìm người dùng theo tên, email hoặc số điện thoại"
              className="form-control"
              placeholder="Tìm theo tên, email, SĐT…"
              value={search}
              onChange={(e) => { setSearch(e.target.value); setPage(1); }}
              style={{ width: '100%', paddingRight: '36px' }}
            />
            <Search size={16} aria-hidden="true" style={{ position: 'absolute', right: '12px', top: '50%', transform: 'translateY(-50%)', color: 'var(--sb-text-muted)', pointerEvents: 'none' }} />
          </div>

          <div style={{ flex: '0 0 190px' }}>
            <select
              aria-label="Lọc theo vai trò"
              className="form-control"
              value={roleFilter}
              onChange={(e) => { setRoleFilter(e.target.value); setPage(1); }}
              style={{ width: '100%' }}
            >
              <option value="">Tất cả vai trò</option>
              <option value="CUSTOMER">Khách hàng (CUSTOMER)</option>
              <option value="OWNER">Chủ sân (OWNER)</option>
              <option value="ADMIN">Quản trị viên (ADMIN)</option>
            </select>
          </div>

          <div style={{ flex: '0 0 190px' }}>
            <select
              aria-label="Lọc theo trạng thái tài khoản"
              className="form-control"
              value={statusFilter}
              onChange={(e) => { setStatusFilter(e.target.value); setPage(1); }}
              style={{ width: '100%' }}
            >
              <option value="">Tất cả trạng thái</option>
              <option value="ACTIVE">ACTIVE (Đang hoạt động)</option>
              <option value="INACTIVE">INACTIVE (Chưa kích hoạt)</option>
              <option value="BANNED">BANNED (Bị khóa)</option>
            </select>
          </div>
        </div>
      </div>

      {/* Users table — smooth update without unmounting */}
      <div className="card sb-data-region" style={{ padding: '20px' }}>
        {isFetching && !initialLoading && <div className="sb-fetch-bar" aria-hidden="true" />}

        <div className={`sb-data-region-body${isFetching && !initialLoading ? ' is-fetching' : ''}`}>
          {initialLoading ? (
            <TableSkeleton rows={5} columns={6} />
          ) : users.length === 0 ? (
            <EmptyState
              icon={Users}
              title="Không tìm thấy người dùng phù hợp"
              description="Thử thay đổi từ khóa hoặc bộ lọc vai trò/trạng thái."
            />
          ) : (
            <div className="table-wrapper" tabIndex={0} role="region" aria-label="Bảng danh sách người dùng">
              <table className="sb-table">
                <thead>
                  <tr>
                    <th>Người dùng</th>
                    <th>Email</th>
                    <th>Số điện thoại</th>
                    <th>Vai trò</th>
                    <th>Trạng thái Owner</th>
                    <th>Trạng thái TK</th>
                    <th>Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {users.map((u) => {
                    const isSelf = currentAdmin?.id === u._id;
                    return (
                      <tr key={u._id}>
                        <td>
                          <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                            <img
                              src={resolveAssetUrl(u.avatar, 'https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&w=80&q=80')}
                              alt={u.fullName}
                              width={36}
                              height={36}
                              loading="lazy"
                              style={{ width: '36px', height: '36px', borderRadius: '50%', objectFit: 'cover', flexShrink: 0 }}
                            />
                            <div>
                              <div style={{ fontWeight: 700 }}>{u.fullName}</div>
                              <div style={{ fontSize: '0.72rem', color: 'var(--sb-text-muted)' }}>
                                Tạo: {formatDate(u.createdAt)}
                              </div>
                            </div>
                          </div>
                        </td>
                        <td>{u.email}</td>
                        <td className="sb-tabular">{u.phone || 'Chưa cập nhật'}</td>
                        <td>
                          <div style={{ display: 'flex', gap: '4px', flexWrap: 'wrap' }}>
                            {u.roles?.map((r, i) => (
                              <span key={i} className="badge badge-default" style={{ fontSize: '0.7rem' }}>{r}</span>
                            ))}
                          </div>
                        </td>
                        <td><StatusBadge status={u.ownerStatus} /></td>
                        <td><StatusBadge status={u.status} /></td>
                        <td>
                          <div style={{ display: 'flex', gap: '6px' }}>
                            <button
                              type="button"
                              onClick={() => handleViewDetail(u._id)}
                              className="btn btn-sm btn-secondary"
                              style={{ fontSize: '0.75rem' }}
                            >
                              <Eye size={14} aria-hidden="true" /> Xem
                            </button>
                            <button
                              type="button"
                              disabled={isSelf}
                              title={isSelf ? 'Không thể tự khóa tài khoản của chính mình' : ''}
                              onClick={() => { setSelectedUser(u); setBanReason(''); setBanModal(true); }}
                              className={`btn btn-sm ${u.status === 'BANNED' ? 'btn-primary' : 'btn-danger'}`}
                              style={{ fontSize: '0.75rem' }}
                            >
                              {u.status === 'BANNED' ? <UserCheck size={14} aria-hidden="true" /> : <UserX size={14} aria-hidden="true" />}
                              {u.status === 'BANNED' ? 'Mở khóa' : 'Khóa TK'}
                            </button>
                          </div>
                        </td>
                      </tr>
                    );
                  })}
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

      {/* Modal chi tiết người dùng */}
      <Modal
        isOpen={Boolean(detailUser)}
        onClose={() => setDetailUser(null)}
        title="Chi tiết tài khoản người dùng"
      >
        {detailUser && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '12px', fontSize: '0.9rem' }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: '14px', paddingBottom: '12px', borderBottom: '1px solid var(--sb-border)' }}>
              <img
                src={resolveAssetUrl(detailUser.avatar, 'https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&w=100&q=80')}
                alt={detailUser.fullName}
                width={56}
                height={56}
                style={{ width: '56px', height: '56px', borderRadius: '50%', objectFit: 'cover', flexShrink: 0 }}
              />
              <div>
                <div style={{ fontWeight: 700, fontSize: '1.05rem' }}>{detailUser.fullName}</div>
                <div style={{ color: 'var(--sb-text-muted)', fontSize: '0.85rem' }}>{detailUser.email}</div>
              </div>
            </div>
            <div><strong>Số điện thoại:</strong> {detailUser.phone || 'Chưa cập nhật'}</div>
            <div><strong>Vai trò:</strong> {(detailUser.roles || []).join(', ')}</div>
            <div><strong>Trạng thái tài khoản:</strong> <StatusBadge status={detailUser.status} /></div>
            <div><strong>Trạng thái Chủ sân:</strong> <StatusBadge status={detailUser.ownerStatus} /></div>
            <div className="sb-tabular"><strong>Phiên đăng nhập đang hoạt động:</strong> {detailUser.activeSessionCount ?? 0}</div>
            <div>
              <strong>Địa chỉ:</strong>{' '}
              {[detailUser.address?.detail, detailUser.address?.ward, detailUser.address?.district, detailUser.address?.province]
                .filter(Boolean)
                .join(', ') || 'Chưa cập nhật'}
            </div>
            <div><strong>Ngày tạo:</strong> {formatDate(detailUser.createdAt)}</div>
          </div>
        )}
      </Modal>

      {/* Modal xác nhận khóa / mở khóa */}
      <Modal
        isOpen={banModal}
        onClose={() => setBanModal(false)}
        title="Xác nhận thay đổi trạng thái tài khoản"
      >
        <p style={{ lineHeight: 1.6, marginBottom: '16px' }}>
          Bạn có chắc chắn muốn {selectedUser?.status === 'BANNED' ? 'MỞ KHÓA' : 'KHÓA'} tài khoản của người dùng{' '}
          <strong>{selectedUser?.fullName}</strong> ({selectedUser?.email})?
          {selectedUser?.status !== 'BANNED' && ' Toàn bộ phiên đăng nhập của người dùng này sẽ bị thu hồi ngay lập tức.'}
        </p>

        {selectedUser?.status !== 'BANNED' && (
          <div className="form-group">
            <label htmlFor="ban-reason-input" className="form-label">Lý do khóa tài khoản (tuỳ chọn)</label>
            <input
              id="ban-reason-input"
              type="text"
              className="form-control"
              placeholder="Ví dụ: Vi phạm điều khoản sử dụng…"
              value={banReason}
              onChange={(e) => setBanReason(e.target.value)}
            />
          </div>
        )}

        <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '16px' }}>
          <button type="button" onClick={() => setBanModal(false)} className="btn btn-secondary">
            Hủy bỏ
          </button>
          <button
            type="button"
            onClick={() => handleToggleStatus(selectedUser)}
            className={`btn ${selectedUser?.status === 'BANNED' ? 'btn-primary' : 'btn-danger'}`}
            disabled={submitting}
          >
            {submitting ? 'Đang xử lý…' : 'Xác nhận thực hiện'}
          </button>
        </div>
      </Modal>
    </div>
  );
}

export default AdminUsersPage;

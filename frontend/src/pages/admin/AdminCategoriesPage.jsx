import React, { useState, useEffect, useCallback, useRef } from 'react';
import { adminCategoryService } from '../../services/adminCategoryService.js';
import { useDebouncedValue } from '../../hooks/useDebouncedValue.js';
import { useToast } from '../../contexts/ToastContext.jsx';
import Modal from '../../components/ui/Modal.jsx';
import EmptyState from '../../components/ui/EmptyState.jsx';
import { Layers, Plus, Edit2, Search } from 'lucide-react';

export default function AdminCategoriesPage() {
  const [categories, setCategories] = useState([]);
  const [initialLoading, setInitialLoading] = useState(true);
  const [isFetching, setIsFetching] = useState(false);
  const [keyword, setKeyword] = useState('');
  const debouncedKeyword = useDebouncedValue(keyword, 250);
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [editingCategory, setEditingCategory] = useState(null);
  const [submitting, setSubmitting] = useState(false);
  const reqSeqRef = useRef(0);
  const [formData, setFormData] = useState({
    code: '',
    name: '',
    description: '',
    icon: '',
    status: 'ACTIVE'
  });
  const { showToast } = useToast();

  const loadData = useCallback(async () => {
    const seq = ++reqSeqRef.current;
    setIsFetching(true);
    try {
      const data = await adminCategoryService.getCategories({
        keyword: debouncedKeyword,
        status: statusFilter === 'ALL' ? '' : statusFilter
      });
      if (seq !== reqSeqRef.current) return;
      setCategories(data);
    } catch (err) {
      if (seq === reqSeqRef.current) {
        showToast(err.message || 'Không thể tải danh mục môn thể thao.', 'error');
      }
    } finally {
      if (seq === reqSeqRef.current) {
        setInitialLoading(false);
        setIsFetching(false);
      }
    }
  }, [debouncedKeyword, statusFilter, showToast]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleOpenAdd = () => {
    setEditingCategory(null);
    setFormData({
      code: '',
      name: '',
      description: '',
      icon: '',
      status: 'ACTIVE'
    });
    setIsModalOpen(true);
  };

  const handleOpenEdit = (cat) => {
    setEditingCategory(cat);
    setFormData({
      code: cat.code || '',
      name: cat.name || '',
      description: cat.description || '',
      icon: cat.icon || '',
      status: cat.status || 'ACTIVE'
    });
    setIsModalOpen(true);
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!formData.name.trim() || !formData.code.trim()) {
      showToast('Vui lòng điền mã và tên môn thể thao', 'error');
      return;
    }

    setSubmitting(true);
    try {
      if (editingCategory) {
        await adminCategoryService.updateCategory(editingCategory.id, {
          name: formData.name,
          description: formData.description,
          icon: formData.icon,
          status: formData.status
        });
        showToast(`Đã cập nhật danh mục ${formData.name}`, 'success');
      } else {
        await adminCategoryService.createCategory({
          code: formData.code,
          name: formData.name,
          description: formData.description,
          icon: formData.icon,
          status: formData.status
        });
        showToast(`Đã thêm danh mục mới ${formData.name}`, 'success');
      }

      setIsModalOpen(false);
      loadData();
    } catch (err) {
      showToast(err.message || 'Thao tác lưu danh mục thất bại', 'error');
    } finally {
      setSubmitting(false);
    }
  };

  const handleToggleActive = async (cat) => {
    const nextStatus = cat.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE';
    try {
      await adminCategoryService.updateStatus(cat.id, nextStatus);
      showToast(`Đã ${nextStatus === 'ACTIVE' ? 'kích hoạt' : 'ẩn'} danh mục ${cat.name}`, 'success');
      loadData();
    } catch (err) {
      showToast(err.message || 'Cập nhật trạng thái thất bại', 'error');
    }
  };

  const renderIcon = (cat) => {
    const iconVal = cat.icon || '';
    if (iconVal.startsWith('http://') || iconVal.startsWith('https://') || iconVal.startsWith('/')) {
      return <img src={iconVal} alt={cat.name} width={32} height={32} style={{ width: '32px', height: '32px', objectFit: 'contain' }} />;
    }
    return <Layers size={22} color="var(--sb-primary-700)" aria-hidden="true" />;
  };

  return (
    <div>
      <div className="sb-page-header">
        <div>
          <h1 className="sb-page-title">Danh mục môn thể thao</h1>
          <p className="sb-page-subtitle sb-tabular">
            Quản lý các môn thể thao được hỗ trợ đặt sân trên nền tảng ({categories.length} môn)
          </p>
        </div>
        <button type="button" className="btn btn-primary" onClick={handleOpenAdd}>
          <Plus size={18} aria-hidden="true" />
          <span>Thêm danh mục mới</span>
        </button>
      </div>

      {/* Bộ lọc tìm kiếm & trạng thái */}
      <div className="card" style={{ padding: '16px 20px', marginBottom: '20px' }}>
        <div style={{ display: 'flex', gap: '12px', flexWrap: 'wrap', alignItems: 'center' }}>
          <div style={{ flex: '1 1 260px', position: 'relative' }}>
            <input
              type="search"
              name="categorySearch"
              autoComplete="off"
              aria-label="Tìm danh mục theo tên hoặc mã môn thể thao"
              className="form-control"
              placeholder="Tìm theo tên hoặc mã môn thể thao (VD: FOOTBALL)…"
              value={keyword}
              onChange={(e) => setKeyword(e.target.value)}
              style={{ width: '100%', paddingRight: '36px' }}
            />
            <Search size={16} aria-hidden="true" style={{ position: 'absolute', right: '12px', top: '50%', transform: 'translateY(-50%)', color: 'var(--sb-text-muted)', pointerEvents: 'none' }} />
          </div>

          <div style={{ width: '210px' }}>
            <select
              aria-label="Lọc danh mục theo trạng thái"
              className="form-control"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
              style={{ width: '100%' }}
            >
              <option value="ALL">Tất cả trạng thái</option>
              <option value="ACTIVE">Đang hoạt động (ACTIVE)</option>
              <option value="INACTIVE">Tạm ẩn (INACTIVE)</option>
            </select>
          </div>
        </div>
      </div>

      <div className="sb-data-region">
        {isFetching && !initialLoading && <div className="sb-fetch-bar" aria-hidden="true" style={{ borderRadius: '6px' }} />}

        <div className={`sb-data-region-body${isFetching && !initialLoading ? ' is-fetching' : ''}`}>
          {initialLoading ? (
            <div className="grid-2">
              {Array.from({ length: 4 }).map((_, idx) => (
                <div key={idx} className="card" style={{ padding: '20px', minHeight: '168px', display: 'flex', flexDirection: 'column', gap: '12px' }}>
                  <div className="sb-skeleton-line" style={{ width: '48%', height: '20px' }} />
                  <div className="sb-skeleton-line" style={{ width: '85%' }} />
                  <div className="sb-skeleton-line" style={{ width: '65%' }} />
                </div>
              ))}
            </div>
          ) : categories.length === 0 ? (
            <div className="card">
              <EmptyState
                icon={Layers}
                title="Chưa có môn thể thao nào phù hợp"
                description="Nhấn “Thêm danh mục mới” hoặc thay đổi điều kiện tìm kiếm."
              />
            </div>
          ) : (
            <div className="grid-2">
              {categories.map((cat) => {
                const isActive = cat.status === 'ACTIVE';
                return (
                  <div key={cat.id} className="card" style={{ display: 'flex', flexDirection: 'column', justifyContent: 'space-between', padding: '20px' }}>
                    <div>
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '12px', gap: '12px' }}>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '12px', minWidth: 0 }}>
                          <div style={{
                            width: '48px',
                            height: '48px',
                            borderRadius: '10px',
                            backgroundColor: 'var(--sb-primary-50)',
                            display: 'flex',
                            alignItems: 'center',
                            justifyContent: 'center',
                            flexShrink: 0
                          }}>
                            {renderIcon(cat)}
                          </div>
                          <div style={{ minWidth: 0 }}>
                            <h3 style={{ margin: '0 0 4px 0', fontSize: '1.05rem', fontWeight: 600 }}>{cat.name}</h3>
                            <span className="badge badge-info" translate="no">{cat.code}</span>
                          </div>
                        </div>

                        <span className={`badge ${isActive ? 'badge-success' : 'badge-danger'}`}>
                          {isActive ? 'Đang hoạt động' : 'Tạm ẩn'}
                        </span>
                      </div>

                      <p style={{ margin: 0, fontSize: '0.875rem', color: 'var(--sb-text-secondary)', lineHeight: 1.55 }}>
                        {cat.description || 'Chưa có mô tả cho môn thể thao này.'}
                      </p>
                    </div>

                    <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px', marginTop: '20px', paddingTop: '12px', borderTop: '1px solid var(--sb-border)' }}>
                      <button
                        type="button"
                        className={`btn btn-sm ${isActive ? 'btn-secondary' : 'btn-primary'}`}
                        onClick={() => handleToggleActive(cat)}
                      >
                        {isActive ? 'Tạm ẩn' : 'Kích hoạt'}
                      </button>
                      <button
                        type="button"
                        className="btn btn-sm btn-primary"
                        onClick={() => handleOpenEdit(cat)}
                      >
                        <Edit2 size={14} aria-hidden="true" />
                        <span>Chỉnh sửa</span>
                      </button>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </div>

      {/* Category Modal */}
      {isModalOpen && (
        <Modal
          isOpen={true}
          onClose={() => setIsModalOpen(false)}
          title={editingCategory ? 'Chỉnh sửa môn thể thao' : 'Thêm môn thể thao mới'}
        >
          <form onSubmit={handleSubmit}>
            <div style={{ display: 'grid', gridTemplateColumns: '1fr 2fr', gap: '16px', marginBottom: '16px' }}>
              <div className="form-group" style={{ marginBottom: 0 }}>
                <label htmlFor="cat-code" className="form-label">Mã code <span className="required">*</span></label>
                <input
                  id="cat-code"
                  type="text"
                  spellCheck={false}
                  autoComplete="off"
                  className="form-control"
                  placeholder="VD: BASKETBALL…"
                  value={formData.code}
                  onChange={(e) => setFormData({ ...formData, code: e.target.value.toUpperCase() })}
                  disabled={Boolean(editingCategory)}
                  required
                />
              </div>
              <div className="form-group" style={{ marginBottom: 0 }}>
                <label htmlFor="cat-name" className="form-label">Tên môn thể thao <span className="required">*</span></label>
                <input
                  id="cat-name"
                  type="text"
                  autoComplete="off"
                  className="form-control"
                  placeholder="VD: Bóng rổ…"
                  value={formData.name}
                  onChange={(e) => setFormData({ ...formData, name: e.target.value })}
                  required
                />
              </div>
            </div>

            <div className="form-group">
              <label htmlFor="cat-icon" className="form-label">Tên icon hoặc URL icon</label>
              <input
                id="cat-icon"
                type="text"
                autoComplete="off"
                className="form-control"
                placeholder="VD: football hoặc https://example.com/icon.svg…"
                value={formData.icon}
                onChange={(e) => setFormData({ ...formData, icon: e.target.value })}
              />
            </div>

            <div className="form-group">
              <label htmlFor="cat-desc" className="form-label">Mô tả tóm tắt</label>
              <textarea
                id="cat-desc"
                className="form-control"
                rows={3}
                placeholder="Mô tả về đặc thù môn thể thao, kích thước sân…"
                value={formData.description}
                onChange={(e) => setFormData({ ...formData, description: e.target.value })}
              />
            </div>

            <label htmlFor="isActiveCheck" style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '24px', fontSize: '0.875rem', cursor: 'pointer' }}>
              <input
                type="checkbox"
                id="isActiveCheck"
                checked={formData.status === 'ACTIVE'}
                onChange={(e) => setFormData({ ...formData, status: e.target.checked ? 'ACTIVE' : 'INACTIVE' })}
              />
              <span>Kích hoạt hiển thị cho người dùng đặt sân (ACTIVE)</span>
            </label>

            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '12px' }}>
              <button type="button" className="btn btn-secondary" onClick={() => setIsModalOpen(false)}>
                Hủy
              </button>
              <button type="submit" className="btn btn-primary" disabled={submitting}>
                {submitting ? 'Đang lưu…' : editingCategory ? 'Lưu thay đổi' : 'Tạo mới'}
              </button>
            </div>
          </form>
        </Modal>
      )}
    </div>
  );
}

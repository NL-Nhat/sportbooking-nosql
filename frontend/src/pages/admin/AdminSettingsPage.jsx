import React, { useState } from 'react';
import { useToast } from '../../contexts/ToastContext.jsx';
import { Save } from 'lucide-react';

export default function AdminSettingsPage() {
  const { showToast } = useToast();
  const [config, setConfig] = useState({
    platformFeeRate: 5,
    holdDurationMinutes: 60,
    supportEmail: 'support@sportbooking.vn',
    supportHotline: '1900 6868',
    maintenanceMode: false,
    autoApproveFacility: false,
    allowGuestBrowsing: true
  });

  const handleSubmit = (e) => {
    e.preventDefault();
    showToast('Đã lưu cấu hình hệ thống thành công!', 'success');
  };

  return (
    <div>
      <div className="sb-page-header">
        <div>
          <h1 className="sb-page-title">Cài đặt hệ thống</h1>
          <p className="sb-page-subtitle">
            Cấu hình tham số vận hành, phí sàn, thời gian giữ chỗ và thông tin hỗ trợ
          </p>
        </div>
      </div>

      <div style={{ maxWidth: '820px' }}>
        <form onSubmit={handleSubmit} className="card" style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
          <div>
            <h2 style={{ fontSize: '1.05rem', fontWeight: 600, margin: '0 0 16px 0', borderBottom: '1px solid var(--sb-border)', paddingBottom: '10px' }}>
              Quy tắc giao dịch & Giữ chỗ
            </h2>
            <div className="grid-2">
              <div className="form-group" style={{ marginBottom: 0 }}>
                <label htmlFor="fee-rate" className="form-label">Phí hoa hồng nền tảng (%)</label>
                <input
                  id="fee-rate"
                  type="number"
                  className="form-control"
                  value={config.platformFeeRate}
                  onChange={(e) => setConfig({ ...config, platformFeeRate: Number(e.target.value) })}
                  min="0"
                  max="100"
                />
                <span className="form-helper">Áp dụng khấu trừ trên doanh thu của chủ sân</span>
              </div>

              <div className="form-group" style={{ marginBottom: 0 }}>
                <label htmlFor="hold-duration" className="form-label">Thời gian giữ chỗ tạm thời (phút)</label>
                <input
                  id="hold-duration"
                  type="number"
                  className="form-control"
                  value={config.holdDurationMinutes}
                  onChange={(e) => setConfig({ ...config, holdDurationMinutes: Number(e.target.value) })}
                  min="5"
                  max="120"
                />
                <span className="form-helper">Thời gian slot HOLD trước khi tự động giải phóng</span>
              </div>
            </div>
          </div>

          <div>
            <h2 style={{ fontSize: '1.05rem', fontWeight: 600, margin: '0 0 16px 0', borderBottom: '1px solid var(--sb-border)', paddingBottom: '10px' }}>
              Thông tin liên hệ & Hỗ trợ
            </h2>
            <div className="grid-2">
              <div className="form-group" style={{ marginBottom: 0 }}>
                <label htmlFor="support-email" className="form-label">Email hỗ trợ khách hàng</label>
                <input
                  id="support-email"
                  type="email"
                  className="form-control"
                  value={config.supportEmail}
                  onChange={(e) => setConfig({ ...config, supportEmail: e.target.value })}
                />
              </div>

              <div className="form-group" style={{ marginBottom: 0 }}>
                <label htmlFor="support-hotline" className="form-label">Hotline chăm sóc khách hàng</label>
                <input
                  id="support-hotline"
                  type="tel"
                  className="form-control"
                  value={config.supportHotline}
                  onChange={(e) => setConfig({ ...config, supportHotline: e.target.value })}
                />
              </div>
            </div>
          </div>

          <div>
            <h2 style={{ fontSize: '1.05rem', fontWeight: 600, margin: '0 0 16px 0', borderBottom: '1px solid var(--sb-border)', paddingBottom: '10px' }}>
              Bật / Tắt tính năng
            </h2>
            <div style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
              <label style={{ display: 'flex', alignItems: 'center', gap: '10px', cursor: 'pointer', fontSize: '0.875rem' }}>
                <input
                  type="checkbox"
                  checked={config.autoApproveFacility}
                  onChange={(e) => setConfig({ ...config, autoApproveFacility: e.target.checked })}
                />
                <span>Tự động duyệt cơ sở mới đăng ký (không cần qua kiểm duyệt thủ công)</span>
              </label>

              <label style={{ display: 'flex', alignItems: 'center', gap: '10px', cursor: 'pointer', fontSize: '0.875rem' }}>
                <input
                  type="checkbox"
                  checked={config.allowGuestBrowsing}
                  onChange={(e) => setConfig({ ...config, allowGuestBrowsing: e.target.checked })}
                />
                <span>Cho phép khách chưa đăng nhập xem danh sách sân và bảng giá</span>
              </label>

              <label style={{ display: 'flex', alignItems: 'center', gap: '10px', cursor: 'pointer', fontSize: '0.875rem', color: config.maintenanceMode ? 'var(--sb-danger)' : 'inherit' }}>
                <input
                  type="checkbox"
                  checked={config.maintenanceMode}
                  onChange={(e) => setConfig({ ...config, maintenanceMode: e.target.checked })}
                />
                <span style={{ fontWeight: config.maintenanceMode ? 600 : 400 }}>Bật chế độ bảo trì hệ thống (chỉ admin có thể truy cập)</span>
              </label>
            </div>
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', paddingTop: '16px', borderTop: '1px solid var(--sb-border)' }}>
            <button type="submit" className="btn btn-primary" style={{ padding: '0 24px' }}>
              <Save size={16} aria-hidden="true" />
              <span>Lưu cài đặt</span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}

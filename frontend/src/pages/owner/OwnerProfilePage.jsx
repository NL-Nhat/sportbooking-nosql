import React, { useState, useEffect } from 'react';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { useToast } from '../../contexts/ToastContext.jsx';
import { userService } from '../../services/userService.js';
import { authService } from '../../services/authService.js';
import { resolveAssetUrl } from '../../utils/fileUploadHelper.js';
import { StatusBadge } from '../../components/ui/StatusBadge.jsx';
import { ShieldCheck, Save, Lock, Upload } from 'lucide-react';

export function OwnerProfilePage() {
  const { user, refreshUser } = useAuth();
  const { showToast } = useToast();

  const [profile, setProfile] = useState(user);
  const [fullName, setFullName] = useState(user?.fullName || '');
  const [phone, setPhone] = useState(user?.phone || '');
  const [province, setProvince] = useState(user?.address?.province || 'Đà Nẵng');
  const [district, setDistrict] = useState(user?.address?.district || 'Hải Châu');
  const [ward, setWard] = useState(user?.address?.ward || '');
  const [detail, setDetail] = useState(user?.address?.detail || '');
  const [avatar, setAvatar] = useState(user?.avatar || '');

  const [oldPass, setOldPass] = useState('');
  const [newPass, setNewPass] = useState('');
  const [confirmPass, setConfirmPass] = useState('');

  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [uploadingAvatar, setUploadingAvatar] = useState(false);
  const [changingPassword, setChangingPassword] = useState(false);

  useEffect(() => {
    let active = true;
    userService
      .getMe()
      .then((data) => {
        if (!active || !data) return;
        setProfile(data);
        setFullName(data.fullName || '');
        setPhone(data.phone || '');
        setProvince(data.address?.province || 'Đà Nẵng');
        setDistrict(data.address?.district || 'Hải Châu');
        setWard(data.address?.ward || '');
        setDetail(data.address?.detail || '');
        setAvatar(data.avatar || '');
      })
      .catch((err) => {
        if (active) showToast(err.message || 'Không thể tải thông tin hồ sơ Chủ sân.', 'error');
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [showToast]);

  const handleAvatarUpload = async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setUploadingAvatar(true);
    try {
      const updated = await userService.uploadAvatar(file);
      setProfile(updated);
      setAvatar(updated.avatar || '');
      await refreshUser();
      showToast('Đã cập nhật ảnh đại diện thành công!', 'success');
    } catch (err) {
      showToast(err.message || 'Tải ảnh đại diện thất bại.', 'error');
    } finally {
      setUploadingAvatar(false);
      e.target.value = '';
    }
  };

  const handleSaveProfile = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      const updated = await userService.updateMe({
        fullName,
        phone,
        avatar,
        address: { province: province || 'Đà Nẵng', district, ward, detail }
      });
      setProfile(updated);
      await refreshUser();
      showToast('Cập nhật hồ sơ Chủ sân thành công!', 'success');
    } catch (err) {
      showToast(err.message || 'Cập nhật hồ sơ thất bại.', 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleChangePassword = async (e) => {
    e.preventDefault();
    if (!oldPass || !newPass) {
      showToast('Vui lòng điền mật khẩu hiện tại và mật khẩu mới.', 'warning');
      return;
    }
    if (newPass.length < 6 || newPass.length > 72) {
      showToast('Mật khẩu mới phải có từ 6 đến 72 ký tự.', 'warning');
      return;
    }
    if (newPass !== confirmPass) {
      showToast('Mật khẩu xác nhận không khớp.', 'error');
      return;
    }
    setChangingPassword(true);
    try {
      await authService.changePassword({ currentPassword: oldPass, newPassword: newPass });
      showToast('Đổi mật khẩu thành công! Các phiên đăng nhập cũ đã được thu hồi.', 'success');
      setOldPass('');
      setNewPass('');
      setConfirmPass('');
    } catch (err) {
      showToast(err.message || 'Đổi mật khẩu thất bại.', 'error');
    } finally {
      setChangingPassword(false);
    }
  };

  if (loading) {
    return <div style={{ textAlign: 'center', padding: '60px' }}>Đang tải hồ sơ Chủ sân...</div>;
  }

  return (
    <div>
      <div style={{ marginBottom: '24px' }}>
        <h1 style={{ fontSize: '1.65rem', marginBottom: '6px' }}>Hồ sơ Chủ sân (Owner Profile)</h1>
        <p style={{ color: 'var(--sb-text-secondary)' }}>
          Quản lý thông tin tài khoản, ảnh đại diện, địa chỉ liên hệ và bảo mật đối tác Chủ sân
        </p>
      </div>

      {/* Header summary card */}
      <div className="card" style={{ padding: '24px', marginBottom: '24px' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: '20px', flexWrap: 'wrap' }}>
          <img
            src={resolveAssetUrl(avatar, 'https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?auto=format&fit=crop&w=200&q=80')}
            alt="Avatar"
            style={{ width: '80px', height: '80px', borderRadius: '50%', objectFit: 'cover', border: '2px solid var(--sb-primary-200)' }}
          />
          <div style={{ flex: 1 }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: '10px', marginBottom: '6px', flexWrap: 'wrap' }}>
              <h2 style={{ fontSize: '1.35rem', margin: 0 }}>{profile?.fullName}</h2>
              <StatusBadge status={profile?.ownerStatus} />
              <StatusBadge status={profile?.status} />
            </div>
            <div style={{ fontSize: '0.85rem', color: 'var(--sb-text-muted)', display: 'flex', alignItems: 'center', gap: '6px', marginBottom: '10px' }}>
              <ShieldCheck size={16} color="var(--sb-success)" /> Đối tác Chủ sân chính thức • {profile?.email}
            </div>
            <label className="btn btn-secondary btn-sm" style={{ cursor: uploadingAvatar ? 'not-allowed' : 'pointer', margin: 0 }}>
              <Upload size={14} /> {uploadingAvatar ? 'Đang tải lên...' : 'Đổi ảnh đại diện'}
              <input
                type="file"
                accept="image/jpeg,image/png,image/webp,image/gif"
                onChange={handleAvatarUpload}
                disabled={uploadingAvatar}
                style={{ display: 'none' }}
              />
            </label>
          </div>
        </div>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: '24px' }}>
        <div className="card" style={{ padding: '24px' }}>
          <h3 style={{ fontSize: '1.1rem', marginBottom: '18px' }}>Cập nhật thông tin liên hệ</h3>
          <form onSubmit={handleSaveProfile}>
            <div className="form-group">
              <label className="form-label">Họ và tên</label>
              <input
                type="text"
                className="form-control"
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                required
              />
            </div>

            <div className="form-group">
              <label className="form-label">Email đăng nhập</label>
              <input
                type="email"
                className="form-control"
                value={profile?.email || ''}
                disabled
                style={{ backgroundColor: 'var(--sb-background)' }}
              />
            </div>

            <div className="form-group">
              <label className="form-label">Số điện thoại hotline</label>
              <input
                type="tel"
                className="form-control"
                value={phone}
                onChange={(e) => setPhone(e.target.value)}
                placeholder="0901234567"
              />
            </div>

            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' }}>
              <div className="form-group">
                <label className="form-label">Tỉnh / Thành phố</label>
                <input
                  type="text"
                  className="form-control"
                  value={province}
                  onChange={(e) => setProvince(e.target.value)}
                />
              </div>
              <div className="form-group">
                <label className="form-label">Quận / Huyện</label>
                <select
                  className="form-control"
                  value={district}
                  onChange={(e) => setDistrict(e.target.value)}
                >
                  <option value="Hải Châu">Hải Châu</option>
                  <option value="Sơn Trà">Sơn Trà</option>
                  <option value="Ngũ Hành Sơn">Ngũ Hành Sơn</option>
                  <option value="Thanh Khê">Thanh Khê</option>
                  <option value="Cẩm Lệ">Cẩm Lệ</option>
                  <option value="Liên Chiểu">Liên Chiểu</option>
                  <option value="Hòa Vang">Hòa Vang</option>
                </select>
              </div>
            </div>

            <div className="form-group">
              <label className="form-label">Phường / Xã</label>
              <input
                type="text"
                className="form-control"
                value={ward}
                onChange={(e) => setWard(e.target.value)}
              />
            </div>

            <div className="form-group">
              <label className="form-label">Địa chỉ trụ sở</label>
              <input
                type="text"
                className="form-control"
                value={detail}
                onChange={(e) => setDetail(e.target.value)}
              />
            </div>

            <button type="submit" className="btn btn-primary" style={{ width: '100%' }} disabled={saving}>
              <Save size={16} /> {saving ? 'Đang lưu...' : 'Lưu thông tin hồ sơ'}
            </button>
          </form>
        </div>

        <div className="card" style={{ padding: '24px', height: 'fit-content' }}>
          <h3 style={{ fontSize: '1.1rem', marginBottom: '18px', display: 'flex', alignItems: 'center', gap: '8px' }}>
            <Lock size={18} color="var(--sb-primary-600)" /> Đổi mật khẩu
          </h3>
          <form onSubmit={handleChangePassword}>
            <div className="form-group">
              <label className="form-label">Mật khẩu hiện tại</label>
              <input
                type="password"
                className="form-control"
                value={oldPass}
                onChange={(e) => setOldPass(e.target.value)}
                placeholder="••••••••"
                required
              />
            </div>
            <div className="form-group">
              <label className="form-label">Mật khẩu mới (6–72 ký tự)</label>
              <input
                type="password"
                className="form-control"
                value={newPass}
                onChange={(e) => setNewPass(e.target.value)}
                placeholder="••••••••"
                minLength={6}
                maxLength={72}
                required
              />
            </div>
            <div className="form-group">
              <label className="form-label">Xác nhận mật khẩu mới</label>
              <input
                type="password"
                className="form-control"
                value={confirmPass}
                onChange={(e) => setConfirmPass(e.target.value)}
                placeholder="••••••••"
                required
              />
            </div>
            <button type="submit" className="btn btn-secondary" style={{ width: '100%' }} disabled={changingPassword}>
              {changingPassword ? 'Đang cập nhật...' : 'Cập nhật mật khẩu'}
            </button>
          </form>
        </div>
      </div>
    </div>
  );
}

export default OwnerProfilePage;

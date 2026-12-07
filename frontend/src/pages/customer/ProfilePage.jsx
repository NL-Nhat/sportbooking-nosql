import React, { useState, useEffect } from 'react';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { useToast } from '../../contexts/ToastContext.jsx';
import { userService } from '../../services/userService.js';
import { authService } from '../../services/authService.js';
import { resolveAssetUrl } from '../../utils/fileUploadHelper.js';
import { Save, User, Lock, Upload } from 'lucide-react';

export function ProfilePage() {
  const { user, refreshUser } = useAuth();
  const { showToast } = useToast();

  const [fullName, setFullName] = useState(user?.fullName || '');
  const [phone, setPhone] = useState(user?.phone || '');
  const [province, setProvince] = useState(user?.address?.province || 'Đà Nẵng');
  const [district, setDistrict] = useState(user?.address?.district || 'Hải Châu');
  const [ward, setWard] = useState(user?.address?.ward || '');
  const [detail, setDetail] = useState(user?.address?.detail || '');
  const [avatar, setAvatar] = useState(user?.avatar || '');

  // Password section
  const [oldPass, setOldPass] = useState('');
  const [newPass, setNewPass] = useState('');
  const [confirmPass, setConfirmPass] = useState('');

  const [loadingProfile, setLoadingProfile] = useState(true);
  const [saving, setSaving] = useState(false);
  const [uploadingAvatar, setUploadingAvatar] = useState(false);
  const [changingPassword, setChangingPassword] = useState(false);

  useEffect(() => {
    let active = true;
    userService
      .getMe()
      .then((profile) => {
        if (!active || !profile) return;
        setFullName(profile.fullName || '');
        setPhone(profile.phone || '');
        setProvince(profile.address?.province || 'Đà Nẵng');
        setDistrict(profile.address?.district || 'Hải Châu');
        setWard(profile.address?.ward || '');
        setDetail(profile.address?.detail || '');
        setAvatar(profile.avatar || '');
      })
      .catch((err) => {
        if (active) showToast(err.message || 'Không thể tải hồ sơ cá nhân.', 'error');
      })
      .finally(() => {
        if (active) setLoadingProfile(false);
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
      setAvatar(updated.avatar || '');
      await refreshUser();
      showToast('Đã tải lên và cập nhật ảnh đại diện thành công!', 'success');
    } catch (err) {
      showToast(err.message || 'Tải ảnh đại diện thất bại.', 'error');
    } finally {
      setUploadingAvatar(false);
      e.target.value = '';
    }
  };

  const handleUpdateProfile = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      await userService.updateMe({
        fullName,
        phone,
        avatar,
        address: {
          province: province || 'Đà Nẵng',
          district,
          ward,
          detail
        }
      });
      await refreshUser();
      showToast('Cập nhật hồ sơ cá nhân thành công!', 'success');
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
      await authService.changePassword({
        currentPassword: oldPass,
        newPassword: newPass
      });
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

  if (loadingProfile) {
    return <div style={{ textAlign: 'center', padding: '60px' }}>Đang tải hồ sơ cá nhân...</div>;
  }

  return (
    <div>
      <div style={{ marginBottom: '24px' }}>
        <h1 style={{ fontSize: '1.65rem', marginBottom: '6px' }}>Hồ sơ cá nhân</h1>
        <p>Quản lý thông tin tài khoản và thông tin liên hệ của bạn</p>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: '28px' }}>
        {/* Form thông tin cá nhân */}
        <div className="card" style={{ padding: '24px' }}>
          <h3 style={{ fontSize: '1.15rem', marginBottom: '20px', display: 'flex', alignItems: 'center', gap: '8px' }}>
            <User size={18} color="var(--sb-primary-600)" /> Thông tin liên hệ
          </h3>

          <form onSubmit={handleUpdateProfile}>
            <div style={{ display: 'flex', alignItems: 'center', gap: '16px', marginBottom: '20px' }}>
              <img
                src={resolveAssetUrl(avatar, 'https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&w=150&q=80')}
                alt="Avatar"
                style={{ width: '68px', height: '68px', borderRadius: '50%', objectFit: 'cover', border: '2px solid var(--sb-primary-200)' }}
              />
              <div style={{ flex: 1 }}>
                <label className="form-label" style={{ fontSize: '0.78rem', marginBottom: '6px' }}>Ảnh đại diện (JPG, PNG, WEBP ≤ 5MB)</label>
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                  <label className="btn btn-secondary btn-sm" style={{ cursor: uploadingAvatar ? 'not-allowed' : 'pointer', margin: 0 }}>
                    <Upload size={14} /> {uploadingAvatar ? 'Đang tải lên...' : 'Chọn ảnh đại diện'}
                    <input
                      type="file"
                      accept="image/jpeg,image/png,image/webp,image/gif"
                      onChange={handleAvatarUpload}
                      disabled={uploadingAvatar}
                      style={{ display: 'none' }}
                    />
                  </label>
                  {avatar && (
                    <span style={{ fontSize: '0.72rem', color: 'var(--sb-text-muted)', wordBreak: 'break-all' }}>
                      {avatar}
                    </span>
                  )}
                </div>
              </div>
            </div>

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
              <label className="form-label">Email (Không thể thay đổi)</label>
              <input
                type="email"
                className="form-control"
                value={user?.email || ''}
                disabled
                style={{ backgroundColor: 'var(--sb-background)' }}
              />
            </div>

            <div className="form-group">
              <label className="form-label">Số điện thoại</label>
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
                  placeholder="Đà Nẵng"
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
                placeholder="Ví dụ: Hòa Cường Bắc"
              />
            </div>

            <div className="form-group">
              <label className="form-label">Địa chỉ chi tiết</label>
              <input
                type="text"
                className="form-control"
                value={detail}
                onChange={(e) => setDetail(e.target.value)}
                placeholder="Số nhà, tên đường..."
              />
            </div>

            <button type="submit" className="btn btn-primary" style={{ width: '100%', marginTop: '8px' }} disabled={saving}>
              <Save size={16} /> {saving ? 'Đang lưu...' : 'Lưu thay đổi hồ sơ'}
            </button>
          </form>
        </div>

        {/* Đổi mật khẩu */}
        <div className="card" style={{ padding: '24px', height: 'fit-content' }}>
          <h3 style={{ fontSize: '1.15rem', marginBottom: '20px', display: 'flex', alignItems: 'center', gap: '8px' }}>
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

            <button type="submit" className="btn btn-secondary" style={{ width: '100%', marginTop: '8px' }} disabled={changingPassword}>
              {changingPassword ? 'Đang cập nhật...' : 'Cập nhật mật khẩu'}
            </button>
          </form>
        </div>
      </div>
    </div>
  );
}

export default ProfilePage;

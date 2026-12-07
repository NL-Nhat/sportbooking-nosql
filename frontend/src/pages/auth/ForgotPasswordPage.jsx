import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useToast } from '../../contexts/ToastContext.jsx';
import { authService } from '../../services/authService.js';
import { ROUTES } from '../../constants/routes.js';
import { KeyRound, ArrowLeft, CheckCircle2 } from 'lucide-react';

export function ForgotPasswordPage() {
  const { showToast } = useToast();
  const navigate = useNavigate();

  const [step, setStep] = useState('REQUEST'); // REQUEST | RESET | DONE
  const [email, setEmail] = useState('');
  const [resetToken, setResetToken] = useState('');
  const [issuedTokenHint, setIssuedTokenHint] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const handleRequestReset = async (e) => {
    e.preventDefault();
    if (!email.trim()) {
      showToast('Vui lòng nhập email đăng ký.', 'warning');
      return;
    }

    setSubmitting(true);
    try {
      const response = await authService.forgotPassword({ email });
      const returnedToken = response?.data?.resetToken || '';
      if (returnedToken) {
        setIssuedTokenHint(returnedToken);
        setResetToken(returnedToken);
      }
      setStep('RESET');
      showToast(response?.message || 'Đã gửi hướng dẫn đặt lại mật khẩu.', 'success');
    } catch (err) {
      showToast(err.message || 'Không thể gửi yêu cầu khôi phục mật khẩu.', 'error');
    } finally {
      setSubmitting(false);
    }
  };

  const handleResetPassword = async (e) => {
    e.preventDefault();
    if (!resetToken.trim()) {
      showToast('Vui lòng nhập mã khôi phục mật khẩu.', 'warning');
      return;
    }
    if (newPassword.length < 6 || newPassword.length > 72) {
      showToast('Mật khẩu mới phải có từ 6 đến 72 ký tự.', 'warning');
      return;
    }
    if (newPassword !== confirmPassword) {
      showToast('Mật khẩu xác nhận không khớp.', 'error');
      return;
    }

    setSubmitting(true);
    try {
      const response = await authService.resetPassword({
        token: resetToken,
        newPassword
      });
      setStep('DONE');
      showToast(response?.message || 'Đặt lại mật khẩu thành công!', 'success');
    } catch (err) {
      showToast(err.message || 'Đặt lại mật khẩu thất bại.', 'error');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div>
      <div style={{ textAlign: 'center', marginBottom: '24px' }}>
        <div style={{
          width: '56px',
          height: '56px',
          borderRadius: '50%',
          backgroundColor: step === 'DONE' ? 'var(--sb-success-bg)' : 'var(--sb-primary-50)',
          color: step === 'DONE' ? 'var(--sb-success)' : 'var(--sb-primary-700)',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
          margin: '0 auto 16px'
        }}>
          {step === 'DONE' ? <CheckCircle2 size={28} /> : <KeyRound size={28} />}
        </div>
        <h2 style={{ fontSize: '1.4rem', marginBottom: '6px' }}>
          {step === 'REQUEST' ? 'Quên mật khẩu?' : step === 'RESET' ? 'Đặt lại mật khẩu mới' : 'Đặt lại mật khẩu thành công'}
        </h2>
        <p style={{ fontSize: '0.85rem' }}>
          {step === 'REQUEST'
            ? 'Nhập địa chỉ email liên kết với tài khoản của bạn để nhận mã khôi phục.'
            : step === 'RESET'
              ? 'Nhập mã khôi phục một lần và mật khẩu mới để hoàn tất.'
              : 'Mật khẩu của bạn đã được cập nhật và toàn bộ phiên đăng nhập cũ đã được thu hồi.'}
        </p>
      </div>

      {step === 'REQUEST' && (
        <form onSubmit={handleRequestReset}>
          <div className="form-group">
            <label className="form-label">Email tài khoản</label>
            <input
              type="email"
              className="form-control"
              placeholder="customer@gmail.com"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              required
            />
          </div>

          <button type="submit" className="btn btn-primary" style={{ width: '100%', height: '44px', marginTop: '8px' }} disabled={submitting}>
            {submitting ? 'Đang gửi yêu cầu...' : 'Gửi mã khôi phục mật khẩu'}
          </button>
        </form>
      )}

      {step === 'RESET' && (
        <div>
          <div style={{
            padding: '12px 14px',
            backgroundColor: 'var(--sb-primary-50)',
            color: 'var(--sb-primary-900)',
            borderRadius: 'var(--sb-radius-md)',
            fontSize: '0.82rem',
            marginBottom: '16px',
            lineHeight: 1.5
          }}>
            Nếu địa chỉ <strong>{email}</strong> tồn tại trên hệ thống, mã khôi phục có hiệu lực 15 phút đã được cấp.
            {issuedTokenHint && (
              <div style={{ marginTop: '6px', wordBreak: 'break-all' }}>
                Mã khôi phục (môi trường local): <code>{issuedTokenHint}</code>
              </div>
            )}
          </div>

          <form onSubmit={handleResetPassword}>
            <div className="form-group">
              <label className="form-label">Mã khôi phục (Reset Token)</label>
              <input
                type="text"
                className="form-control"
                placeholder="Nhập mã khôi phục..."
                value={resetToken}
                onChange={(e) => setResetToken(e.target.value)}
                required
              />
            </div>

            <div className="form-group">
              <label className="form-label">Mật khẩu mới (6–72 ký tự)</label>
              <input
                type="password"
                className="form-control"
                placeholder="••••••••"
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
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
                placeholder="••••••••"
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                required
              />
            </div>

            <button type="submit" className="btn btn-primary" style={{ width: '100%', height: '44px', marginTop: '8px' }} disabled={submitting}>
              {submitting ? 'Đang đặt lại...' : 'Xác nhận đặt lại mật khẩu'}
            </button>
          </form>
        </div>
      )}

      {step === 'DONE' && (
        <div style={{ textAlign: 'center' }}>
          <button
            type="button"
            onClick={() => navigate(ROUTES.LOGIN)}
            className="btn btn-primary"
            style={{ width: '100%', height: '44px' }}
          >
            Đăng nhập bằng mật khẩu mới
          </button>
        </div>
      )}

      <div style={{ textAlign: 'center', marginTop: '24px' }}>
        <Link to={ROUTES.LOGIN} style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', fontSize: '0.85rem', color: 'var(--sb-text-secondary)', fontWeight: 600 }}>
          <ArrowLeft size={16} /> Quay lại trang đăng nhập
        </Link>
      </div>
    </div>
  );
}

export default ForgotPasswordPage;

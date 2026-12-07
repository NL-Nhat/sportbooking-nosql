import React, { useState, useEffect, useCallback } from 'react';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { useToast } from '../../contexts/ToastContext.jsx';
import { userService } from '../../services/userService.js';
import { authService } from '../../services/authService.js';
import { Laptop, Smartphone, LogOut, Trash2, Clock, Globe } from 'lucide-react';
import { formatDateTime } from '../../utils/formatters.js';

export function CustomerSessionsPage() {
  const { user } = useAuth();
  const { showToast } = useToast();
  const [sessions, setSessions] = useState([]);
  const [loading, setLoading] = useState(true);

  const loadSessions = useCallback(async () => {
    if (!user) return;
    setLoading(true);
    try {
      const data = await userService.getMySessions();
      setSessions(data);
    } catch (err) {
      showToast(err.message || 'Không thể tải danh sách phiên đăng nhập.', 'error');
    } finally {
      setLoading(false);
    }
  }, [user, showToast]);

  useEffect(() => {
    loadSessions();
  }, [loadSessions]);

  const handleRevokeSession = async (sessionId, deviceName) => {
    try {
      await userService.revokeSession(sessionId);
      showToast(`Đã thu hồi phiên đăng nhập trên thiết bị ${deviceName}`, 'success');
      loadSessions();
    } catch (err) {
      showToast(err.message || 'Lỗi khi thu hồi phiên', 'error');
    }
  };

  const handleRevokeAll = async () => {
    try {
      await authService.logoutAll({ keepCurrent: true });
      showToast('Đã đăng xuất khỏi tất cả các thiết bị khác', 'success');
      loadSessions();
    } catch (err) {
      showToast(err.message || 'Lỗi khi đăng xuất các thiết bị', 'error');
    }
  };

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '24px', flexWrap: 'wrap', gap: '12px' }}>
        <div>
          <h1 style={{ fontSize: '1.5rem', fontWeight: 700, margin: '0 0 6px 0', color: 'var(--sb-text-primary)' }}>
            Phiên đăng nhập & Bảo mật (Auth Sessions)
          </h1>
          <p style={{ margin: 0, color: 'var(--sb-text-secondary)', fontSize: '0.875rem' }}>
            Theo dõi danh sách các thiết bị đang đăng nhập tài khoản của bạn theo tiêu chuẩn Refresh Token Rotation.
          </p>
        </div>
        {sessions.length > 1 && (
          <button
            className="btn btn-outline"
            onClick={handleRevokeAll}
            style={{ color: 'var(--sb-danger)', borderColor: 'var(--sb-danger)' }}
          >
            <LogOut size={16} />
            <span>Đăng xuất tất cả thiết bị khác</span>
          </button>
        )}
      </div>

      {loading ? (
        <div style={{ textAlign: 'center', padding: '60px' }}>Đang tải danh sách phiên đăng nhập...</div>
      ) : sessions.length === 0 ? (
        <div className="card" style={{ padding: '40px', textAlign: 'center', color: 'var(--sb-text-muted)' }}>
          Không có phiên đăng nhập nào đang hoạt động.
        </div>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          {sessions.map((sess) => {
            const devName = sess.deviceName || 'Trình duyệt Web';
            const isMobile = devName.toLowerCase().includes('iphone') || devName.toLowerCase().includes('android');
            const isCurrent = Boolean(sess.isCurrent);

            return (
              <div
                key={sess._id || sess.sessionId}
                className="card"
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  padding: '20px',
                  gap: '16px',
                  flexWrap: 'wrap',
                  borderLeft: isCurrent ? '4px solid var(--sb-primary-600)' : '1px solid var(--sb-border)'
                }}
              >
                <div style={{ display: 'flex', alignItems: 'center', gap: '16px' }}>
                  <div style={{
                    width: '48px',
                    height: '48px',
                    borderRadius: '12px',
                    backgroundColor: isCurrent ? 'var(--sb-primary-50)' : 'var(--sb-background)',
                    color: isCurrent ? 'var(--sb-primary-700)' : 'var(--sb-text-secondary)',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center'
                  }}>
                    {isMobile ? <Smartphone size={24} /> : <Laptop size={24} />}
                  </div>

                  <div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                      <span style={{ fontWeight: 600, fontSize: '0.95rem', color: 'var(--sb-text-primary)' }}>
                        {devName}
                      </span>
                      {isCurrent && (
                        <span className="badge badge-success" style={{ fontSize: '0.75rem' }}>
                          Thiết bị này (Phiên hiện tại)
                        </span>
                      )}
                    </div>
                    <div style={{ display: 'flex', gap: '16px', fontSize: '0.8rem', color: 'var(--sb-text-muted)', marginTop: '4px', flexWrap: 'wrap' }}>
                      <span style={{ display: 'flex', alignItems: 'center', gap: '4px' }}>
                        <Globe size={13} /> IP: {sess.ipAddress || '127.0.0.1'}
                      </span>
                      <span style={{ display: 'flex', alignItems: 'center', gap: '4px' }}>
                        <Clock size={13} /> Hoạt động gần nhất: {formatDateTime(sess.lastUsedAt)}
                      </span>
                    </div>
                  </div>
                </div>

                {!isCurrent && (
                  <button
                    className="btn btn-sm btn-outline"
                    onClick={() => handleRevokeSession(sess.sessionId, devName)}
                    style={{ color: 'var(--sb-danger)', borderColor: 'rgba(239, 68, 68, 0.3)' }}
                  >
                    <Trash2 size={14} />
                    <span>Thu hồi phiên</span>
                  </button>
                )}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}

export default CustomerSessionsPage;

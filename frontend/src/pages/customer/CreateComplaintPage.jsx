import { useState, useEffect, useRef } from 'react';
import { useSearchParams, useNavigate, Link } from 'react-router-dom';
import { customerBookingService } from '../../services/customerBookingService.js';
import { customerComplaintService } from '../../services/customerComplaintService.js';
import { publicCourtService } from '../../services/publicCourtService.js';
import { publicFacilityService } from '../../services/publicFacilityService.js';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { useToast } from '../../contexts/ToastContext.jsx';
import { uploadFileToServer, resolveAssetUrl } from '../../utils/fileUploadHelper.js';
import { ROUTES } from '../../constants/routes.js';
import { ArrowLeft, Send, Upload } from 'lucide-react';

const MAX_IMAGES = 5;
const MAX_FILE_SIZE = 5 * 1024 * 1024;
const IMAGE_PATH = /^\/uploads\/[0-9]{13}_[a-f0-9]{6}_[a-z0-9._-]+\.(jpg|jpeg|png|webp|gif)$/;
const PAGE_SIZE = 10;
const STATUS_LABELS = {
  PENDING_PAYMENT: 'Chờ thanh toán', CONFIRMED: 'Đã xác nhận',
  COMPLETED: 'Đã hoàn thành', CANCELLED: 'Đã hủy', EXPIRED: 'Hết hạn'
};

export function CreateComplaintPage() {
  const [searchParams] = useSearchParams();
  const preBookingId = searchParams.get('bookingId') || '';
  const { user, loading, isCustomer } = useAuth();
  if (loading) return <p style={{ padding: '40px' }}>Đang tải tài khoản...</p>;
  if (!user?.id || !isCustomer) {
    return <div className="card" style={{ padding: '24px' }}>Vui lòng đăng nhập bằng tài khoản khách hàng. <Link to={ROUTES.LOGIN}>Đăng nhập</Link></div>;
  }
  return <ComplaintForm key={JSON.stringify([user.id, preBookingId])} userId={user.id} preBookingId={preBookingId} />;
}

function ComplaintForm({ userId, preBookingId }) {
  const navigate = useNavigate();
  const { showToast } = useToast();
  const [page, setPage] = useState(0);
  const [retry, setRetry] = useState(0);
  const [result, setResult] = useState(null);
  const [selected, setSelected] = useState(null);
  const [preResult, setPreResult] = useState(null);
  const [preRetry, setPreRetry] = useState(0);
  const [facilityResult, setFacilityResult] = useState(null);
  const [subject, setSubject] = useState('');
  const [content, setContent] = useState('');
  const [images, setImages] = useState([]);
  const [uploading, setUploading] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [unknownResult, setUnknownResult] = useState(false);
  const [error, setError] = useState('');
  const lock = useRef(false);
  const active = useRef(false);

  useEffect(() => {
    active.current = true;
    return () => { active.current = false; };
  }, []);

  // Lay danh sach booking cua tai khoan dang nhap, phan trang.
  useEffect(() => {
    let current = true;
    customerBookingService.getMyBookings({ page, size: PAGE_SIZE })
      .then(data => {
        if (current) setResult({ page, retry, data: data.data, meta: data.meta, error: '' });
      })
      .catch(err => {
        if (current) setResult({ page, retry, data: [], meta: null, error: err.message || 'Không thể tải đơn đặt sân.' });
      });
    return () => { current = false; };
  }, [page, retry]);

  // Kiem tra booking truyen tu URL, ke ca khi no khong nam o trang hien tai.
  useEffect(() => {
    if (!preBookingId) return;
    let current = true;
    customerBookingService.getById(preBookingId)
      .then(booking => {
        if (current) setPreResult({ retry: preRetry, booking, error: '' });
      })
      .catch(err => {
        if (current) setPreResult({ retry: preRetry, booking: null, error: err.message || 'Không thể tải đơn đặt sân đã chọn.' });
      });
    return () => { current = false; };
  }, [preBookingId, preRetry]);

  const preCurrent = preResult?.retry === preRetry ? preResult : null;
  const booking = selected ?? preCurrent?.booking ?? null;
  const bookingId = booking?.bookingId || '';
  const facilityId = booking?.facilityId;
  const courtId = booking?.courtId;
  const facilityKey = JSON.stringify([bookingId, facilityId, courtId]);

  // Ten co so chi de hien thi. Backend tu lay facilityId tu booking.
  useEffect(() => {
    if (!bookingId) return;
    let current = true;
    const load = async () => {
      let facility = null;
      if (facilityId) {
        facility = await publicFacilityService.getById(facilityId).catch(() => null);
      } else if (courtId) {
        const court = await publicCourtService.getById(courtId).catch(() => null);
        facility = court?.facility;
      }
      if (current) setFacilityResult({ key: facilityKey, name: facility?.name || '' });
    };
    load();
    return () => { current = false; };
  }, [bookingId, facilityId, courtId, facilityKey]);

  const currentResult = result?.page === page && result?.retry === retry ? result : null;
  const bookings = currentResult?.data ?? [];
  // Giu booking da chon khi chuyen trang danh sach.
  const options = booking && !bookings.some(item => item.bookingId === bookingId)
    ? [booking, ...bookings] : bookings;
  const currentFacility = facilityResult?.key === facilityKey ? facilityResult : null;
  const busy = uploading || submitting;
  const sessionIsCurrent = () => active.current && localStorage.getItem('sb_active_user_id') === userId;

  const handleFileUpload = async event => {
    const files = Array.from(event.target.files || []);
    event.target.value = '';
    if (!files.length || lock.current || !bookingId || unknownResult || !sessionIsCurrent()) return;
    if (images.length + files.length > MAX_IMAGES) {
      setError('Chỉ được đính kèm tối đa 5 ảnh.');
      return;
    }
    if (files.some(file => file.size === 0 || file.size > MAX_FILE_SIZE || !/\.(jpe?g|png|webp|gif)$/i.test(file.name))) {
      setError('Chỉ chọn ảnh JPG, JPEG, PNG, WEBP hoặc GIF, tối đa 5 MB mỗi ảnh.');
      return;
    }
    lock.current = true;
    setUploading(true);
    setError('');
    try {
      for (const file of files) {
        if (!sessionIsCurrent()) return;
        const uploaded = await uploadFileToServer(file);
        if (!sessionIsCurrent()) return;
        if (typeof uploaded.dbPath !== 'string' || uploaded.dbPath.length > 255 || !IMAGE_PATH.test(uploaded.dbPath)) {
          throw new Error('Đường dẫn ảnh tải lên không hợp lệ.');
        }
        setImages(previous => [...previous, uploaded.dbPath]);
      }
      if (sessionIsCurrent()) showToast('Đã tải ảnh minh chứng thành công.', 'success');
    } catch (err) {
      if (sessionIsCurrent()) setError(err.message || 'Không thể tải ảnh.');
    } finally {
      lock.current = false;
      if (active.current) setUploading(false);
    }
  };

  const handleSubmit = async event => {
    event.preventDefault();
    if (lock.current || unknownResult || !sessionIsCurrent()) return;
    if (!bookingId || !subject.trim() || subject.trim().length > 150 || !content.trim() || content.trim().length > 2000) {
      setError('Vui lòng chọn đơn đặt sân, nhập tiêu đề 1–150 ký tự và nội dung 1–2.000 ký tự.');
      return;
    }
    lock.current = true;
    setSubmitting(true);
    setError('');
    try {
      await customerComplaintService.createComplaint({ bookingId, subject, content, images });
      if (!sessionIsCurrent()) return;
      showToast('Gửi khiếu nại thành công!', 'success');
      navigate(ROUTES.COMPLAINTS, { replace: true });
    } catch (err) {
      if (!sessionIsCurrent()) return;
      // Neu mat ket noi, khong tu dong gui lai vi API chua co idempotency.
      if (err.errorCode === 'NETWORK_ERROR' || err.errorCode === 'COMPLAINT_RESULT_UNKNOWN' || err.status >= 500) {
        setUnknownResult(true);
        setError('Chưa xác định được kết quả gửi. Hãy kiểm tra khiếu nại đã được lưu hay chưa trước khi tạo yêu cầu khác.');
      } else {
        setError(err.message || 'Không thể gửi khiếu nại.');
      }
    } finally {
      lock.current = false;
      if (active.current) setSubmitting(false);
    }
  };

  return (
    <div style={{ maxWidth: '640px' }}>
      <div style={{ marginBottom: '20px' }}>
        <Link to={ROUTES.COMPLAINTS} style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', fontSize: '0.85rem', color: 'var(--sb-text-secondary)', fontWeight: 600 }}>
          <ArrowLeft size={16} /> Quay lại danh sách khiếu nại
        </Link>
      </div>
      <div className="card" style={{ padding: '32px' }}>
        <h1 style={{ fontSize: '1.5rem', marginBottom: '8px' }}>Tạo yêu cầu khiếu nại / phản ánh</h1>
        <p style={{ color: 'var(--sb-text-secondary)', fontSize: '0.9rem', marginBottom: '24px' }}>Chọn đơn đặt sân liên quan và mô tả vấn đề bạn gặp phải.</p>
        {error && <p role="alert" style={{ color: 'var(--sb-danger)', marginBottom: '16px' }}>{error}</p>}
        <form onSubmit={handleSubmit}>
          <div className="form-group">
            <label htmlFor="complaint-booking" className="form-label">Đơn đặt sân liên quan <span className="required">*</span></label>
            <select id="complaint-booking" className="form-control" value={bookingId} required disabled={busy || unknownResult || !options.length} onChange={event => {
              const next = options.find(item => item.bookingId === event.target.value);
              if (next) setSelected(next);
            }}>
              <option value="" disabled>-- Chọn đơn đặt sân --</option>
              {options.map(item => <option key={item.bookingId} value={item.bookingId}>{item.bookingCode} — {STATUS_LABELS[item.status] || item.status}</option>)}
            </select>
            {!currentResult && <p style={{ fontSize: '0.85rem' }}>Đang tải danh sách đơn đặt sân...</p>}
            {currentResult?.error && <div role="alert" style={{ marginTop: '8px' }}>{currentResult.error} <button type="button" className="btn btn-secondary btn-sm" disabled={busy || unknownResult} onClick={() => setRetry(v => v + 1)}>Thử lại</button></div>}
            {preBookingId && !selected && !preCurrent && <p>Đang kiểm tra đơn đặt sân từ đường dẫn...</p>}
            {!selected && preCurrent?.error && <div role="alert" style={{ marginTop: '8px' }}>{preCurrent.error} <button type="button" className="btn btn-secondary btn-sm" disabled={busy || unknownResult} onClick={() => setPreRetry(v => v + 1)}>Thử lại</button></div>}
            {currentResult && !currentResult.error && !options.length && <p>Bạn chưa có đơn đặt sân để khiếu nại. <Link to={ROUTES.BOOKINGS}>Xem lịch sử đặt sân</Link></p>}
            {currentResult?.meta && (currentResult.meta.totalPages > 1 || page > 0) && (
              <div style={{ display: 'flex', alignItems: 'center', gap: '12px', marginTop: '10px', flexWrap: 'wrap' }}>
                <button type="button" className="btn btn-secondary btn-sm" disabled={busy || unknownResult || page === 0} onClick={() => setPage(v => Math.max(0, v - 1))}>Trước</button>
                <span>Trang {page + 1}/{Math.max(1, currentResult.meta.totalPages)}</span>
                <button type="button" className="btn btn-secondary btn-sm" disabled={busy || unknownResult || !currentResult.meta.hasNext} onClick={() => setPage(v => v + 1)}>Sau</button>
              </div>
            )}
          </div>
          {bookingId && <div className="form-group">
            <label className="form-label" htmlFor="complaint-facility">Cơ sở thể thao liên quan</label>
            <input id="complaint-facility" className="form-control" readOnly value={!currentFacility ? 'Đang tải tên cơ sở...' : currentFacility.name || 'Không tải được tên cơ sở; hệ thống sẽ lấy từ đơn đặt sân.'} />
          </div>}
          <div className="form-group">
            <label htmlFor="complaint-subject" className="form-label">Tiêu đề khiếu nại <span className="required">*</span></label>
            <input id="complaint-subject" type="text" className="form-control" placeholder="Ví dụ: Vấn đề hoàn tiền, cơ sở vật chất bị hỏng..." value={subject} maxLength={150} disabled={busy || unknownResult} onChange={event => setSubject(event.target.value)} required />
            <div style={{ textAlign: 'right', fontSize: '0.8rem' }}>{subject.length}/150</div>
          </div>
          <div className="form-group">
            <label htmlFor="complaint-content" className="form-label">Nội dung chi tiết <span className="required">*</span></label>
            <textarea id="complaint-content" className="form-control" rows={5} placeholder="Trình bày thời gian, diễn biến và đề xuất của bạn..." value={content} maxLength={2000} disabled={busy || unknownResult} onChange={event => setContent(event.target.value)} required />
            <div style={{ textAlign: 'right', fontSize: '0.8rem' }}>{content.length}/2000</div>
          </div>
          <div className="form-group">
            <label className="form-label" htmlFor="complaint-images">Ảnh minh chứng đính kèm</label>
            <div style={{ border: '2px dashed var(--sb-border)', borderRadius: '10px', padding: '14px', backgroundColor: 'var(--sb-background)' }}>
              <p style={{ fontSize: '0.8rem', color: 'var(--sb-text-secondary)' }}>Tối đa 5 ảnh, mỗi ảnh tối đa 5 MB ({images.length}/5). Không tải ảnh chứa thông tin cá nhân nhạy cảm.</p>
              <label className="btn btn-secondary btn-sm" style={{ margin: '8px 0' }}>
                <Upload size={14} /> {uploading ? 'Đang tải ảnh...' : 'Chọn file ảnh'}
                <input id="complaint-images" type="file" accept=".jpg,.jpeg,.png,.webp,.gif" multiple disabled={busy || unknownResult || !bookingId || images.length >= MAX_IMAGES} onChange={handleFileUpload} style={{ display: 'none' }} />
              </label>
              {images.length > 0 && <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap', marginTop: '12px' }}>
                {images.map((image, index) => <div key={image} style={{ position: 'relative', width: '110px', borderRadius: '6px', overflow: 'hidden', border: '1px solid var(--sb-border)' }}>
                  <img src={resolveAssetUrl(image)} alt={`Ảnh minh chứng ${index + 1}`} style={{ width: '100%', height: '75px', objectFit: 'cover' }} />
                  <button type="button" aria-label={`Bỏ ảnh ${index + 1}`} disabled={busy || unknownResult} onClick={() => setImages(previous => previous.filter(path => path !== image))} style={{ position: 'absolute', top: '2px', right: '2px', background: '#dc2626', color: '#fff', border: 'none', borderRadius: '4px', padding: '2px 6px' }}>X</button>
                </div>)}
              </div>}
            </div>
          </div>
          <button type="submit" className="btn btn-primary" style={{ width: '100%', height: '44px', marginTop: '12px' }} disabled={busy || unknownResult || !bookingId || !subject.trim() || !content.trim()}>
            <Send size={16} /> {submitting ? 'Đang gửi phản ánh...' : uploading ? 'Đang tải ảnh...' : 'Gửi yêu cầu khiếu nại'}
          </button>
        </form>
      </div>
    </div>
  );
}

export default CreateComplaintPage;

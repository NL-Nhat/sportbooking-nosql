import { useState, useEffect, useRef } from 'react';
import { useParams, useNavigate, Link } from 'react-router-dom';
import { customerBookingService } from '../../services/customerBookingService.js';
import { customerReviewService } from '../../services/customerReviewService.js';
import { publicCourtService } from '../../services/publicCourtService.js';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { useToast } from '../../contexts/ToastContext.jsx';
import { uploadFileToServer, resolveAssetUrl } from '../../utils/fileUploadHelper.js';
import { ROUTES } from '../../constants/routes.js';
import { Star, Send, ArrowLeft, Upload } from 'lucide-react';

const MAX_IMAGES = 5;
const MAX_FILE_SIZE = 5 * 1024 * 1024;
const IMAGE_PATH = /^\/uploads\/[0-9]{13}_[a-f0-9]{6}_[a-z0-9._-]+\.(jpg|jpeg|png|webp|gif)$/;
const RATINGS = ['Rất tệ, dịch vụ kém', 'Chưa hài lòng, cần cải thiện', 'Bình thường, tạm ổn', 'Hài lòng, dịch vụ tốt', 'Tuyệt vời, rất hài lòng!'];

export function CreateReviewPage() {
  const { bookingId } = useParams();
  const { user, loading, isCustomer } = useAuth();

  if (loading) return <div style={{ textAlign: 'center', padding: '80px' }}>Đang tải tài khoản...</div>;
  if (!user?.id || !isCustomer) {
    return <div className="card" style={{ padding: '24px' }}>Vui lòng đăng nhập bằng tài khoản khách hàng. <Link to={ROUTES.LOGIN}>Đăng nhập</Link></div>;
  }

  return <ReviewForm key={JSON.stringify([user.id, bookingId])} bookingId={bookingId} userId={user.id} />;
}

function ReviewForm({ bookingId, userId }) {
  const navigate = useNavigate();
  const { showToast } = useToast();
  const [result, setResult] = useState(null);
  const [retry, setRetry] = useState(0);
  const [rating, setRating] = useState(5);
  const [hoverRating, setHoverRating] = useState(0);
  const [content, setContent] = useState('');
  const [images, setImages] = useState([]);
  const [uploading, setUploading] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [alreadyReviewed, setAlreadyReviewed] = useState(false);
  const [error, setError] = useState('');
  const lock = useRef(false);
  const active = useRef(false);

  useEffect(() => {
    active.current = true;
    return () => { active.current = false; };
  }, []);

  // Chi tai booking cua tai khoan dang nhap qua API that.
  useEffect(() => {
    let current = true;
    const load = async () => {
      try {
        const booking = await customerBookingService.getById(bookingId);
        const court = booking.status === 'COMPLETED'
          ? await publicCourtService.getById(booking.courtId).catch(() => null)
          : null;
        if (current) setResult({ retry, booking, court, error: '' });
      } catch (err) {
        if (current) setResult({ retry, error: err.message || 'Không thể tải đơn đặt sân.' });
      }
    };
    load();
    return () => { current = false; };
  }, [bookingId, retry]);

  const sessionIsCurrent = () => active.current && localStorage.getItem('sb_active_user_id') === userId;
  const busy = uploading || submitting;
  const booking = result?.booking;
  const eligible = booking?.status === 'COMPLETED' && !alreadyReviewed;

  const handleFileUpload = async (event) => {
    const files = Array.from(event.target.files || []);
    event.target.value = '';
    if (!files.length || lock.current || !eligible || !sessionIsCurrent()) return;
    if (images.length + files.length > MAX_IMAGES) {
      setError('Chỉ được đính kèm tối đa 5 ảnh.');
      return;
    }
    if (files.some(file => file.size === 0 || file.size > MAX_FILE_SIZE || !/\.(jpe?g|png|webp|gif)$/i.test(file.name))) {
      setError('Chỉ chọn ảnh JPG, JPEG, PNG, WEBP hoặc GIF, dung lượng tối đa 5 MB mỗi ảnh.');
      return;
    }
    lock.current = true;
    setUploading(true);
    setError('');
    try {
      // Tai lan luot, giu lai nhung anh da tai thanh cong neu anh sau bi loi.
      for (const file of files) {
        if (!sessionIsCurrent()) return;
        const uploaded = await uploadFileToServer(file);
        if (!sessionIsCurrent()) return;
        if (typeof uploaded.dbPath !== 'string' || !IMAGE_PATH.test(uploaded.dbPath) || uploaded.dbPath.length > 255) {
          throw new Error('Đường dẫn ảnh tải lên không hợp lệ.');
        }
        setImages(previous => [...previous, uploaded.dbPath]);
      }
      if (sessionIsCurrent()) showToast('Đã tải ảnh đánh giá thành công.', 'success');
    } catch (err) {
      if (sessionIsCurrent()) setError(err.message || 'Không thể tải ảnh.');
    } finally {
      lock.current = false;
      if (active.current) setUploading(false);
    }
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (lock.current || !eligible || !sessionIsCurrent()) return;
    if (!content.trim() || content.trim().length > 1000 || !Number.isInteger(rating) || rating < 1 || rating > 5) {
      setError('Vui lòng chọn 1–5 sao và nhập nhận xét từ 1 đến 1.000 ký tự.');
      return;
    }
    lock.current = true;
    setSubmitting(true);
    setError('');
    try {
      await customerReviewService.createReview({ bookingId, rating, content, images });
      if (!sessionIsCurrent()) return;
      showToast('Đánh giá của bạn đã được đăng thành công!', 'success');
      navigate(ROUTES.REVIEWS, { replace: true });
    } catch (err) {
      if (!sessionIsCurrent()) return;
      if (err.errorCode === 'REVIEW_ALREADY_EXISTS') setAlreadyReviewed(true);
      setError(err.message || 'Không thể gửi đánh giá.');
    } finally {
      lock.current = false;
      if (active.current) setSubmitting(false);
    }
  };

  return (
    <div style={{ maxWidth: '640px' }}>
      <div style={{ marginBottom: '20px' }}>
        <Link to={ROUTES.BOOKINGS} style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', fontSize: '0.85rem', color: 'var(--sb-text-secondary)', fontWeight: 600 }}>
          <ArrowLeft size={16} /> Quay lại
        </Link>
      </div>
      {!result || result.retry !== retry ? (
        <div style={{ textAlign: 'center', padding: '80px' }}>Đang nạp đơn đặt sân...</div>
      ) : result.error ? (
        <div className="card" style={{ padding: '24px' }}>
          <p role="alert" style={{ color: 'var(--sb-danger)' }}>{result.error}</p>
          <button type="button" className="btn btn-secondary" onClick={() => setRetry(value => value + 1)}>Thử lại</button>
        </div>
      ) : (
        <div className="card" style={{ padding: '32px' }}>
          <h1 style={{ fontSize: '1.5rem', marginBottom: '8px' }}>Đánh giá chất lượng sân</h1>
          <p style={{ color: 'var(--sb-text-secondary)', fontSize: '0.9rem', marginBottom: '24px' }}>
            Đơn đặt: <strong>{booking.bookingCode}</strong> • Sân: <strong>{result.court?.name || 'Sân thể thao'}</strong>{result.court?.facility?.name ? ` (${result.court.facility.name})` : ''}
          </p>
          {error && <p role="alert" style={{ color: 'var(--sb-danger)', marginBottom: '16px' }}>{error}</p>}
          {!eligible ? (
            <div>
              {!alreadyReviewed && <p>Chỉ được đánh giá sau khi hoàn thành buổi chơi.</p>}
              {alreadyReviewed && <Link className="btn btn-secondary" to={ROUTES.REVIEWS}>Xem đánh giá của tôi</Link>}
            </div>
          ) : (
            <form onSubmit={handleSubmit}>
              <div style={{ marginBottom: '24px', textAlign: 'center' }}>
                <label className="form-label" style={{ marginBottom: '10px' }}>Mức độ hài lòng của bạn</label>
                <div style={{ display: 'flex', justifyContent: 'center', gap: '8px', flexWrap: 'wrap' }}>
                  {[1, 2, 3, 4, 5].map(star => {
                    const filled = (hoverRating || rating) >= star;
                    return <button key={star} type="button" disabled={busy} onClick={() => setRating(star)} onMouseEnter={() => setHoverRating(star)} onMouseLeave={() => setHoverRating(0)} aria-label={`${star} sao`} aria-pressed={rating === star} style={{ padding: '6px', cursor: 'pointer', color: filled ? 'var(--sb-warning)' : 'var(--sb-border)' }}><Star size={36} fill={filled ? 'currentColor' : 'none'} strokeWidth={1.5} /></button>;
                  })}
                </div>
                <div style={{ fontSize: '0.85rem', fontWeight: 600, color: 'var(--sb-warning)', marginTop: '8px' }}>{RATINGS[rating - 1]}</div>
              </div>
              <div className="form-group">
                <label className="form-label" htmlFor="review-content">Nội dung nhận xét <span className="required">*</span></label>
                <textarea id="review-content" className="form-control" rows={4} placeholder="Chia sẻ về chất lượng mặt sân, hệ thống chiếu sáng, thái độ phục vụ..." value={content} maxLength={1000} disabled={busy} onChange={event => setContent(event.target.value)} required />
                <div style={{ textAlign: 'right', fontSize: '0.8rem', color: 'var(--sb-text-secondary)' }}>{content.length}/1000</div>
              </div>
              <div className="form-group">
                <label className="form-label">Ảnh chụp thực tế tại sân</label>
                <div style={{ border: '2px dashed var(--sb-border)', borderRadius: '10px', padding: '14px', backgroundColor: 'var(--sb-background)' }}>
                  <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: '10px' }}>
                    <span style={{ fontSize: '0.8rem', color: 'var(--sb-text-secondary)' }}>Tối đa 5 ảnh, mỗi ảnh tối đa 5 MB ({images.length}/5).</span>
                    <label className="btn btn-secondary btn-sm" style={{ cursor: busy ? 'default' : 'pointer', margin: 0 }}>
                      <Upload size={14} /> {uploading ? 'Đang tải ảnh...' : 'Tải ảnh lên'}
                      <input type="file" aria-label="Tải ảnh đánh giá" accept=".jpg,.jpeg,.png,.webp,.gif" multiple disabled={busy || images.length >= MAX_IMAGES} onChange={handleFileUpload} style={{ display: 'none' }} />
                    </label>
                  </div>
                  {images.length > 0 && <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap', marginTop: '12px' }}>
                    {images.map((image, index) => <div key={image} style={{ position: 'relative', width: '110px', borderRadius: '6px', overflow: 'hidden', border: '1px solid var(--sb-border)' }}>
                      <img src={resolveAssetUrl(image)} alt={`Ảnh đánh giá ${index + 1}`} style={{ width: '100%', height: '75px', objectFit: 'cover' }} />
                      <button type="button" aria-label={`Bỏ ảnh ${index + 1}`} disabled={busy} onClick={() => setImages(previous => previous.filter(path => path !== image))} style={{ position: 'absolute', top: '2px', right: '2px', background: 'rgba(220,38,38,0.85)', color: '#fff', border: 'none', borderRadius: '4px', padding: '2px 6px', cursor: 'pointer' }}>X</button>
                    </div>)}
                  </div>}
                </div>
              </div>
              <button type="submit" className="btn btn-primary" style={{ width: '100%', height: '44px', marginTop: '12px' }} disabled={busy || !content.trim()}><Send size={16} /> {submitting ? 'Đang gửi...' : uploading ? 'Đang tải ảnh...' : 'Gửi đánh giá'}</button>
            </form>
          )}
        </div>
      )}
    </div>
  );
}

export default CreateReviewPage;

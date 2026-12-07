import { useState, useEffect, useCallback, useRef } from 'react';
import { Link } from 'react-router-dom';
import { adminDashboardService } from '../../services/adminDashboardService.js';
import { useToast } from '../../contexts/ToastContext.jsx';
import { StatusBadge } from '../../components/ui/StatusBadge.jsx';
import { ROUTES } from '../../constants/routes.js';
import {
  Users,
  ShieldCheck,
  Building2,
  MessageSquareWarning,
  Star,
  Layers,
  RefreshCw,
  ArrowUpRight,
  CheckCircle2,
  MapPin,
  Phone,
  FileText,
  Clock
} from 'lucide-react';

const timeFormatter = new Intl.DateTimeFormat('vi-VN', {
  hour: '2-digit',
  minute: '2-digit'
});

const shortDateFormatter = new Intl.DateTimeFormat('vi-VN', {
  day: '2-digit',
  month: '2-digit',
  year: 'numeric'
});

function formatShortDate(iso) {
  if (!iso) return 'Mới gửi';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return 'Mới gửi';
  return shortDateFormatter.format(date);
}

function formatPct(value, total) {
  if (!total) return '0%';
  return `${Math.round((value / total) * 100)}%`;
}

function getInitials(text) {
  if (!text) return 'SB';
  const parts = text.trim().split(/\s+/);
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}

function StackedBar({ segments, total, ariaLabel }) {
  const safeTotal = total > 0 ? total : 0;
  const visibleSegments = safeTotal
    ? segments.filter((seg) => seg.value > 0)
    : [];

  return (
    <div className="sb-stacked-bar" role="img" aria-label={ariaLabel}>
      {visibleSegments.map((seg) => (
        <div
          key={seg.key}
          className={`sb-stacked-seg ${seg.tone}`}
          style={{ width: `${(seg.value / safeTotal) * 100}%` }}
          title={`${seg.label}: ${seg.value}`}
        />
      ))}
    </div>
  );
}

function RoleDonutChart({ customerCount, ownerCount, adminCount, total }) {
  const size = 112;
  const strokeWidth = 13;
  const radius = (size - strokeWidth) / 2;
  const circumference = 2 * Math.PI * radius;

  const rawSegments = [
    { key: 'customer', value: customerCount, color: '#2D8A70' },
    { key: 'owner', value: ownerCount, color: '#F2A93B' },
    { key: 'admin', value: adminCount, color: '#123B32' }
  ];

  const activeSegments = total > 0 ? rawSegments.filter((s) => s.value > 0) : [];
  const gapLength = activeSegments.length > 1 ? 2.5 : 0;

  let cumulativeOffset = 0;
  const renderedSegments = activeSegments.map((seg) => {
    const rawLen = (seg.value / total) * circumference;
    const dashLen = Math.max(0, rawLen - gapLength);
    const offset = cumulativeOffset;
    cumulativeOffset += rawLen;
    return { ...seg, dashLen, offset };
  });

  return (
    <div className="sb-donut-wrap">
      <svg
        width={size}
        height={size}
        viewBox={`0 0 ${size} ${size}`}
        role="img"
        aria-label={`Phân bổ ${total} tài khoản: ${customerCount} khách hàng, ${ownerCount} chủ sân, ${adminCount} quản trị viên`}
      >
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          stroke="#EDF1EE"
          strokeWidth={strokeWidth}
        />
        {renderedSegments.map((seg) => (
          <circle
            key={seg.key}
            cx={size / 2}
            cy={size / 2}
            r={radius}
            fill="none"
            stroke={seg.color}
            strokeWidth={strokeWidth}
            strokeDasharray={`${seg.dashLen} ${circumference}`}
            strokeDashoffset={-seg.offset}
            transform={`rotate(-90 ${size / 2} ${size / 2})`}
          />
        ))}
      </svg>
      <div className="sb-donut-center">
        <span className="sb-donut-total">{total}</span>
        <span className="sb-donut-caption">Tài khoản</span>
      </div>
    </div>
  );
}

export function AdminDashboardPage() {
  const { showToast } = useToast();
  const [summary, setSummary] = useState(null);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [lastUpdated, setLastUpdated] = useState(null);
  const [activeTab, setActiveTab] = useState('applications');
  const userSelectedTabRef = useRef(false);

  const applySummaryData = useCallback((data) => {
    setSummary(data);
    setLastUpdated(new Date());

    if (!userSelectedTabRef.current && data) {
      const pendingApps = data.ownerApplications?.pending || 0;
      const pendingFacs = data.facilities?.pending || 0;
      const pendingComps = data.complaints?.pendingAction || 0;
      if (pendingApps > 0) {
        setActiveTab('applications');
      } else if (pendingFacs > 0) {
        setActiveTab('facilities');
      } else if (pendingComps > 0) {
        setActiveTab('complaints');
      }
    }
  }, []);

  useEffect(() => {
    let active = true;
    adminDashboardService
      .getSummary()
      .then((data) => {
        if (active) applySummaryData(data);
      })
      .catch((err) => {
        if (active) showToast(err.message || 'Không thể tải thống kê tổng quan Admin.', 'error');
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [applySummaryData, showToast]);

  const handleRefresh = useCallback(async () => {
    setRefreshing(true);
    try {
      const data = await adminDashboardService.getSummary();
      applySummaryData(data);
    } catch (err) {
      showToast(err.message || 'Không thể làm mới thống kê tổng quan Admin.', 'error');
    } finally {
      setRefreshing(false);
    }
  }, [applySummaryData, showToast]);

  const handleSelectTab = (tabKey) => {
    userSelectedTabRef.current = true;
    setActiveTab(tabKey);
  };

  const users = summary?.users || {
    total: 0,
    customerCount: 0,
    ownerCount: 0,
    adminCount: 0,
    activeCount: 0,
    inactiveCount: 0,
    bannedCount: 0
  };
  const ownerApps = summary?.ownerApplications || {
    total: 0,
    pending: 0,
    approved: 0,
    rejected: 0
  };
  const facilities = summary?.facilities || {
    total: 0,
    pending: 0,
    approved: 0,
    rejected: 0,
    suspended: 0,
    inactive: 0
  };
  const complaints = summary?.complaints || {
    total: 0,
    open: 0,
    inProgress: 0,
    resolved: 0,
    rejected: 0,
    closed: 0,
    pendingAction: 0
  };
  const reviews = summary?.reviews || { total: 0, visible: 0, hidden: 0 };
  const categories = summary?.categories || { total: 0, active: 0, inactive: 0 };

  const recentPendingApps = summary?.recentPendingApplications || [];
  const recentPendingFacilities = summary?.recentPendingFacilities || [];
  const recentOpenComplaints = summary?.recentOpenComplaints || [];

  const totalPendingWork = ownerApps.pending + facilities.pending + complaints.pendingAction;
  const facilityOtherCount = facilities.rejected + facilities.suspended + facilities.inactive;
  const complaintClosedCount = complaints.rejected + complaints.closed;
  const complaintResolvedTotal = complaints.resolved + complaintClosedCount;

  const activeQueueMeta = {
    applications: {
      route: ROUTES.ADMIN_OWNER_APPLICATIONS,
      linkLabel: 'Quản lý hồ sơ Chủ sân'
    },
    facilities: {
      route: ROUTES.ADMIN_FACILITIES,
      linkLabel: 'Quản lý cơ sở thể thao'
    },
    complaints: {
      route: ROUTES.ADMIN_COMPLAINTS,
      linkLabel: 'Quản lý khiếu nại'
    }
  }[activeTab];

  return (
    <div>
      {/* Header */}
      <header className="sb-page-header">
        <div>
          <h1 className="sb-page-title">Tổng quan vận hành</h1>
          <p className="sb-page-subtitle">
            Theo dõi hàng đợi thẩm định đối tác, duyệt cơ sở thể thao và kiểm duyệt toàn hệ thống.
          </p>
        </div>

        <div className="sb-admin-header-actions">
          {lastUpdated && (
            <span className="sb-admin-updated">
              Cập nhật lúc {timeFormatter.format(lastUpdated)}
            </span>
          )}
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={handleRefresh}
            disabled={loading || refreshing}
          >
            <RefreshCw size={15} className={refreshing ? 'sb-spin' : ''} aria-hidden="true" />
            <span>{refreshing ? 'Đang làm mới' : 'Làm mới'}</span>
          </button>
        </div>
      </header>

      <div className={`sb-data-region-body ${refreshing ? 'is-fetching' : ''}`}>
        {/* 1. Focal Operations Command Strip */}
        <section className="sb-admin-command-wrap" aria-label="Tóm tắt đầu việc cần xử lý">
          {loading ? (
            <div className="sb-skeleton-block sb-admin-skeleton-command" />
          ) : (
            <div className="sb-admin-command">
              {/* Subtle court-line geometric backdrop */}
              <svg
                className="sb-admin-command-geo"
                viewBox="0 0 960 220"
                preserveAspectRatio="xMidYMid slice"
                aria-hidden="true"
              >
                <g fill="none" stroke="#FFFFFF" strokeWidth="1.2">
                  <rect x="24" y="20" width="912" height="180" rx="8" />
                  <line x1="480" y1="20" x2="480" y2="200" />
                  <circle cx="480" cy="110" r="52" />
                  <path d="M 24 62 H 124 V 158 H 24" />
                  <path d="M 936 62 H 836 V 158 H 936" />
                </g>
              </svg>

              <div className="sb-admin-command-lead">
                <div className="sb-admin-command-status">
                  <span
                    className={`sb-status-dot ${totalPendingWork > 0 ? 'is-attention' : 'is-calm'}`}
                    aria-hidden="true"
                  />
                  <span>
                    {totalPendingWork > 0 ? 'Cần quản trị viên phê duyệt' : 'Không có đầu việc tồn đọng'}
                  </span>
                </div>
                <h2 className="sb-admin-command-headline sb-tabular">
                  {totalPendingWork > 0
                    ? `${totalPendingWork} đầu việc đang chờ xử lý`
                    : 'Hệ thống đang vận hành ổn định'}
                </h2>
                <p className="sb-admin-command-desc">
                  {totalPendingWork > 0
                    ? 'Ưu tiên thẩm định hồ sơ pháp lý Chủ sân, duyệt cơ sở mới mở và phản hồi các khiếu nại đang mở.'
                    : 'Tất cả hồ sơ đối tác, cơ sở đăng ký mới và khiếu nại đã được xử lý xong.'}
                </p>
              </div>

              <div className="sb-admin-command-queues">
                <Link to={ROUTES.ADMIN_OWNER_APPLICATIONS} className="sb-admin-queue-tile">
                  <span className="sb-admin-queue-tile-top">
                    <span>Hồ sơ Chủ sân</span>
                    <span
                      className={`sb-queue-indicator ${ownerApps.pending > 0 ? 'warn' : 'ok'}`}
                      aria-hidden="true"
                    />
                  </span>
                  <span className="sb-admin-queue-tile-val">
                    {ownerApps.pending}
                    <span className="sb-admin-queue-tile-unit">chờ duyệt</span>
                  </span>
                </Link>

                <Link to={ROUTES.ADMIN_FACILITIES} className="sb-admin-queue-tile">
                  <span className="sb-admin-queue-tile-top">
                    <span>Cơ sở mới</span>
                    <span
                      className={`sb-queue-indicator ${facilities.pending > 0 ? 'warn' : 'ok'}`}
                      aria-hidden="true"
                    />
                  </span>
                  <span className="sb-admin-queue-tile-val">
                    {facilities.pending}
                    <span className="sb-admin-queue-tile-unit">chờ duyệt</span>
                  </span>
                </Link>

                <Link to={ROUTES.ADMIN_COMPLAINTS} className="sb-admin-queue-tile">
                  <span className="sb-admin-queue-tile-top">
                    <span>Khiếu nại</span>
                    <span
                      className={`sb-queue-indicator ${complaints.pendingAction > 0 ? 'danger' : 'ok'}`}
                      aria-hidden="true"
                    />
                  </span>
                  <span className="sb-admin-queue-tile-val">
                    {complaints.pendingAction}
                    <span className="sb-admin-queue-tile-unit">cần xử lý</span>
                  </span>
                </Link>
              </div>
            </div>
          )}
        </section>

        {/* 2. Unified 4-Column Platform Ledger Strip */}
        <section className="sb-admin-ledger-wrap" aria-label="Chỉ số nền tảng">
          {loading ? (
            <div className="sb-skeleton-block sb-admin-skeleton-ledger" />
          ) : (
            <div className="sb-admin-ledger">
              <Link to={ROUTES.ADMIN_USERS} className="sb-admin-ledger-item">
                <div className="sb-admin-ledger-head">
                  <span className="sb-admin-ledger-label">
                    <Users size={15} color="var(--sb-primary-700)" aria-hidden="true" />
                    <span>Tổng tài khoản</span>
                  </span>
                  <ArrowUpRight size={15} className="sb-admin-ledger-arrow" aria-hidden="true" />
                </div>
                <div className="sb-admin-ledger-value">{users.total}</div>
                <div className="sb-admin-ledger-meta">
                  {users.activeCount} hoạt động, {users.bannedCount} bị khóa
                </div>
              </Link>

              <Link to={ROUTES.ADMIN_FACILITIES} className="sb-admin-ledger-item">
                <div className="sb-admin-ledger-head">
                  <span className="sb-admin-ledger-label">
                    <Building2 size={15} color="var(--sb-primary-700)" aria-hidden="true" />
                    <span>Cơ sở trên sàn</span>
                  </span>
                  <ArrowUpRight size={15} className="sb-admin-ledger-arrow" aria-hidden="true" />
                </div>
                <div className="sb-admin-ledger-value">{facilities.total}</div>
                <div className="sb-admin-ledger-meta">
                  {facilities.approved} đã duyệt, {facilities.pending} chờ duyệt
                </div>
              </Link>

              <Link to={ROUTES.ADMIN_REVIEWS} className="sb-admin-ledger-item">
                <div className="sb-admin-ledger-head">
                  <span className="sb-admin-ledger-label">
                    <Star size={15} color="var(--sb-info)" aria-hidden="true" />
                    <span>Kiểm duyệt đánh giá</span>
                  </span>
                  <ArrowUpRight size={15} className="sb-admin-ledger-arrow" aria-hidden="true" />
                </div>
                <div className="sb-admin-ledger-value">{reviews.total}</div>
                <div className="sb-admin-ledger-meta">
                  {reviews.visible} hiển thị, {reviews.hidden} đã ẩn
                </div>
              </Link>

              <Link to={ROUTES.ADMIN_CATEGORIES} className="sb-admin-ledger-item">
                <div className="sb-admin-ledger-head">
                  <span className="sb-admin-ledger-label">
                    <Layers size={15} color="var(--sb-primary-700)" aria-hidden="true" />
                    <span>Danh mục bộ môn</span>
                  </span>
                  <ArrowUpRight size={15} className="sb-admin-ledger-arrow" aria-hidden="true" />
                </div>
                <div className="sb-admin-ledger-value">{categories.total}</div>
                <div className="sb-admin-ledger-meta">
                  {categories.active} đang mở, {categories.inactive} tạm ẩn
                </div>
              </Link>
            </div>
          )}
        </section>

        {/* 3. Asymmetric Operational Workspace */}
        <div className="sb-admin-workspace">
          {/* Left: Unified Moderation Queue Workbench */}
          <article className="sb-admin-panel">
            <header className="sb-admin-panel-header">
              <h2 className="sb-admin-panel-title">Hàng đợi thẩm định</h2>
              <Link to={activeQueueMeta.route} className="sb-admin-panel-link">
                <span>{activeQueueMeta.linkLabel}</span>
                <ArrowUpRight size={14} aria-hidden="true" />
              </Link>
            </header>

            <div className="sb-admin-tabs" role="tablist" aria-label="Phân loại hàng đợi thẩm định">
              <button
                type="button"
                role="tab"
                id="tab-applications"
                aria-selected={activeTab === 'applications'}
                aria-controls="panel-queue"
                className="sb-admin-tab"
                onClick={() => handleSelectTab('applications')}
              >
                <ShieldCheck size={15} aria-hidden="true" />
                <span>Hồ sơ Chủ sân</span>
                <span className={`sb-admin-tab-count ${ownerApps.pending > 0 ? 'has-pending' : ''}`}>
                  {ownerApps.pending}
                </span>
              </button>

              <button
                type="button"
                role="tab"
                id="tab-facilities"
                aria-selected={activeTab === 'facilities'}
                aria-controls="panel-queue"
                className="sb-admin-tab"
                onClick={() => handleSelectTab('facilities')}
              >
                <Building2 size={15} aria-hidden="true" />
                <span>Cơ sở chờ duyệt</span>
                <span className={`sb-admin-tab-count ${facilities.pending > 0 ? 'has-pending' : ''}`}>
                  {facilities.pending}
                </span>
              </button>

              <button
                type="button"
                role="tab"
                id="tab-complaints"
                aria-selected={activeTab === 'complaints'}
                aria-controls="panel-queue"
                className="sb-admin-tab"
                onClick={() => handleSelectTab('complaints')}
              >
                <MessageSquareWarning size={15} aria-hidden="true" />
                <span>Khiếu nại</span>
                <span className={`sb-admin-tab-count ${complaints.pendingAction > 0 ? 'has-danger' : ''}`}>
                  {complaints.pendingAction}
                </span>
              </button>
            </div>

            <div
              id="panel-queue"
              role="tabpanel"
              aria-labelledby={`tab-${activeTab}`}
            >
              {loading ? (
                <div style={{ padding: '18px 22px', display: 'flex', flexDirection: 'column', gap: '14px' }}>
                  <div className="sb-skeleton-block" style={{ height: '58px' }} />
                  <div className="sb-skeleton-block" style={{ height: '58px' }} />
                  <div className="sb-skeleton-block" style={{ height: '58px' }} />
                </div>
              ) : activeTab === 'applications' ? (
                recentPendingApps.length === 0 ? (
                  <div className="sb-queue-empty">
                    <div className="sb-queue-empty-icon">
                      <CheckCircle2 size={22} aria-hidden="true" />
                    </div>
                    <p className="sb-queue-empty-title">Không còn hồ sơ Chủ sân chờ duyệt</p>
                    <p className="sb-queue-empty-text">
                      Tất cả đơn đăng ký đối tác đã được thẩm định. Bạn có thể xem lại lịch sử phê duyệt trong mục quản lý hồ sơ.
                    </p>
                    <Link to={ROUTES.ADMIN_OWNER_APPLICATIONS} className="btn btn-secondary btn-sm">
                      Xem lịch sử hồ sơ
                    </Link>
                  </div>
                ) : (
                  <div className="sb-queue-list">
                    {recentPendingApps.map((app) => {
                      const appId = app._id || app.id;
                      const docCount = app.documents?.length || 0;
                      const district = app.businessAddress?.district || app.businessAddress?.city || 'Đà Nẵng';
                      return (
                        <div key={appId} className="sb-queue-row">
                          <div className="sb-queue-row-main">
                            <div className="sb-queue-avatar" aria-hidden="true">
                              {getInitials(app.businessName)}
                            </div>
                            <div className="sb-queue-info">
                              <div className="sb-queue-title">{app.businessName}</div>
                              <div className="sb-queue-meta">
                                <span className="sb-queue-meta-item">
                                  <Phone size={12} aria-hidden="true" />
                                  <span>{app.contactPhone || 'Chưa có SĐT'}</span>
                                </span>
                                <span className="sb-queue-meta-item">
                                  <MapPin size={12} aria-hidden="true" />
                                  <span>{district}</span>
                                </span>
                                <span className="sb-queue-meta-item sb-tabular">
                                  <FileText size={12} aria-hidden="true" />
                                  <span>{docCount} tài liệu</span>
                                </span>
                                <span className="sb-queue-meta-item sb-tabular">
                                  <Clock size={12} aria-hidden="true" />
                                  <span>{formatShortDate(app.createdAt)}</span>
                                </span>
                              </div>
                            </div>
                          </div>
                          <Link
                            to={`/admin/owner-applications/${appId}`}
                            className="btn btn-primary btn-sm"
                          >
                            Thẩm định
                          </Link>
                        </div>
                      );
                    })}
                  </div>
                )
              ) : activeTab === 'facilities' ? (
                recentPendingFacilities.length === 0 ? (
                  <div className="sb-queue-empty">
                    <div className="sb-queue-empty-icon">
                      <CheckCircle2 size={22} aria-hidden="true" />
                    </div>
                    <p className="sb-queue-empty-title">Không có cơ sở mới chờ phê duyệt</p>
                    <p className="sb-queue-empty-text">
                      Mọi cơ sở thể thao đăng ký mới đã được kiểm tra. Mở danh sách cơ sở để theo dõi trạng thái hoạt động.
                    </p>
                    <Link to={ROUTES.ADMIN_FACILITIES} className="btn btn-secondary btn-sm">
                      Xem tất cả cơ sở
                    </Link>
                  </div>
                ) : (
                  <div className="sb-queue-list">
                    {recentPendingFacilities.map((fac) => {
                      const facId = fac._id || fac.id;
                      const thumbUrl = fac.images?.[0]?.url;
                      const area = [fac.address?.district, fac.address?.city].filter(Boolean).join(', ') || 'Chưa cập nhật địa chỉ';
                      return (
                        <div key={facId} className="sb-queue-row">
                          <div className="sb-queue-row-main">
                            {thumbUrl ? (
                              <img
                                src={thumbUrl}
                                alt={fac.name}
                                width={44}
                                height={44}
                                className="sb-queue-thumb"
                              />
                            ) : (
                              <div className="sb-queue-avatar" aria-hidden="true">
                                <Building2 size={18} />
                              </div>
                            )}
                            <div className="sb-queue-info">
                              <div className="sb-queue-title">{fac.name}</div>
                              <div className="sb-queue-meta">
                                <span className="sb-queue-meta-item">
                                  <MapPin size={12} aria-hidden="true" />
                                  <span>{area}</span>
                                </span>
                                {fac.owner?.fullName && (
                                  <span className="sb-queue-meta-item">
                                    Chủ sân: {fac.owner.fullName}
                                  </span>
                                )}
                                <span className="sb-queue-meta-item sb-tabular">
                                  {fac.courtCount || 0} sân con
                                </span>
                                <span className="sb-queue-meta-item sb-tabular">
                                  <Clock size={12} aria-hidden="true" />
                                  <span>{formatShortDate(fac.createdAt)}</span>
                                </span>
                              </div>
                            </div>
                          </div>
                          <Link to={ROUTES.ADMIN_FACILITIES} className="btn btn-primary btn-sm">
                            Xem &amp; duyệt
                          </Link>
                        </div>
                      );
                    })}
                  </div>
                )
              ) : recentOpenComplaints.length === 0 ? (
                <div className="sb-queue-empty">
                  <div className="sb-queue-empty-icon">
                    <CheckCircle2 size={22} aria-hidden="true" />
                  </div>
                  <p className="sb-queue-empty-title">Tất cả khiếu nại đã được giải quyết</p>
                  <p className="sb-queue-empty-text">
                    Hiện không có phản ánh nào đang mở hoặc đang chờ phân xử từ quản trị viên.
                  </p>
                  <Link to={ROUTES.ADMIN_COMPLAINTS} className="btn btn-secondary btn-sm">
                    Xem lịch sử khiếu nại
                  </Link>
                </div>
              ) : (
                <div className="sb-queue-list">
                  {recentOpenComplaints.map((comp) => {
                    const compId = comp._id || comp.id;
                    return (
                      <div key={compId} className="sb-queue-row">
                        <div className="sb-queue-row-main">
                          <div className="sb-queue-avatar is-complaint" aria-hidden="true">
                            <MessageSquareWarning size={18} />
                          </div>
                          <div className="sb-queue-info">
                            <div className="sb-queue-title">{comp.subject}</div>
                            <div className="sb-queue-meta">
                              <StatusBadge status={comp.status} />
                              {comp.user?.fullName && (
                                <span className="sb-queue-meta-item">
                                  Người gửi: {comp.user.fullName}
                                </span>
                              )}
                              {comp.facility?.name && (
                                <span className="sb-queue-meta-item">
                                  Cơ sở: {comp.facility.name}
                                </span>
                              )}
                              <span className="sb-queue-meta-item sb-tabular">
                                <Clock size={12} aria-hidden="true" />
                                <span>{formatShortDate(comp.createdAt)}</span>
                              </span>
                            </div>
                          </div>
                        </div>
                        <Link
                          to={`/admin/complaints/${compId}`}
                          className="btn btn-secondary btn-sm"
                        >
                          Xử lý
                        </Link>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          </article>

          {/* Right: Operational Health & Distribution Analytics */}
          <div className="sb-admin-stack">
            {/* Panel 1: Facility, Application & Complaint Pipeline */}
            <article className="sb-admin-panel">
              <header className="sb-admin-panel-header">
                <h2 className="sb-admin-panel-title">Phân bổ vận hành</h2>
                <Link to={ROUTES.ADMIN_FACILITIES} className="sb-admin-panel-link">
                  <span>Chi tiết</span>
                  <ArrowUpRight size={14} aria-hidden="true" />
                </Link>
              </header>

              <div className="sb-admin-panel-body">
                {loading ? (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: '16px', paddingTop: '6px' }}>
                    <div className="sb-skeleton-block" style={{ height: '64px' }} />
                    <div className="sb-skeleton-block" style={{ height: '64px' }} />
                    <div className="sb-skeleton-block" style={{ height: '48px' }} />
                  </div>
                ) : (
                  <>
                    {/* Facilities distribution */}
                    <div className="sb-metric-block">
                      <div className="sb-metric-block-head">
                        <span className="sb-metric-block-label">Trạng thái cơ sở</span>
                        <span className="sb-metric-block-total">
                          {facilities.approved}/{facilities.total} đang hoạt động
                        </span>
                      </div>
                      <StackedBar
                        total={facilities.total}
                        ariaLabel={`Cơ sở: ${facilities.approved} đã duyệt, ${facilities.pending} chờ duyệt, ${facilityOtherCount} trạng thái khác`}
                        segments={[
                          { key: 'approved', label: 'Đã duyệt', value: facilities.approved, tone: 'emerald' },
                          { key: 'pending', label: 'Chờ duyệt', value: facilities.pending, tone: 'amber' },
                          { key: 'other', label: 'Khóa / Từ chối / Ẩn', value: facilityOtherCount, tone: 'muted' }
                        ]}
                      />
                      <div className="sb-legend-grid">
                        <span className="sb-legend-item">
                          <span className="sb-legend-swatch" style={{ backgroundColor: 'var(--sb-primary-600)' }} />
                          Đã duyệt <strong>{facilities.approved}</strong>
                        </span>
                        <span className="sb-legend-item">
                          <span className="sb-legend-swatch" style={{ backgroundColor: 'var(--sb-accent-500)' }} />
                          Chờ duyệt <strong>{facilities.pending}</strong>
                        </span>
                        <span className="sb-legend-item">
                          <span className="sb-legend-swatch" style={{ backgroundColor: '#b7c3bd' }} />
                          Khác <strong>{facilityOtherCount}</strong>
                        </span>
                      </div>
                    </div>

                    {/* Complaints resolution pipeline */}
                    <div className="sb-metric-block">
                      <div className="sb-metric-block-head">
                        <span className="sb-metric-block-label">Tiến độ giải quyết khiếu nại</span>
                        <span className="sb-metric-block-total">
                          Hoàn tất {formatPct(complaintResolvedTotal, complaints.total)}
                        </span>
                      </div>
                      <StackedBar
                        total={complaints.total}
                        ariaLabel={`Khiếu nại: ${complaints.pendingAction} chờ xử lý, ${complaints.resolved} đã giải quyết, ${complaintClosedCount} từ chối hoặc đóng`}
                        segments={[
                          { key: 'resolved', label: 'Đã giải quyết', value: complaints.resolved, tone: 'emerald' },
                          { key: 'pending', label: 'Chờ xử lý', value: complaints.pendingAction, tone: 'danger' },
                          { key: 'closed', label: 'Từ chối / Đã đóng', value: complaintClosedCount, tone: 'muted' }
                        ]}
                      />
                      <div className="sb-legend-grid">
                        <span className="sb-legend-item">
                          <span className="sb-legend-swatch" style={{ backgroundColor: 'var(--sb-primary-600)' }} />
                          Đã giải quyết <strong>{complaints.resolved}</strong>
                        </span>
                        <span className="sb-legend-item">
                          <span className="sb-legend-swatch" style={{ backgroundColor: 'var(--sb-danger)' }} />
                          Chờ xử lý <strong>{complaints.pendingAction}</strong>
                        </span>
                        <span className="sb-legend-item">
                          <span className="sb-legend-swatch" style={{ backgroundColor: '#b7c3bd' }} />
                          Từ chối / Đóng <strong>{complaintClosedCount}</strong>
                        </span>
                      </div>
                    </div>

                    {/* Owner applications breakdown */}
                    <div className="sb-metric-block">
                      <div className="sb-metric-block-head">
                        <span className="sb-metric-block-label">Hồ sơ đối tác Chủ sân</span>
                        <span className="sb-metric-block-total">Tổng {ownerApps.total} hồ sơ</span>
                      </div>
                      <StackedBar
                        total={ownerApps.total}
                        ariaLabel={`Hồ sơ Chủ sân: ${ownerApps.approved} đã duyệt, ${ownerApps.pending} chờ duyệt, ${ownerApps.rejected} từ chối`}
                        segments={[
                          { key: 'app-approved', label: 'Đã duyệt', value: ownerApps.approved, tone: 'emerald' },
                          { key: 'app-pending', label: 'Chờ duyệt', value: ownerApps.pending, tone: 'amber' },
                          { key: 'app-rejected', label: 'Từ chối', value: ownerApps.rejected, tone: 'danger' }
                        ]}
                      />
                      <div className="sb-legend-grid">
                        <span className="sb-legend-item">
                          <span className="sb-legend-swatch" style={{ backgroundColor: 'var(--sb-primary-600)' }} />
                          Đã duyệt <strong>{ownerApps.approved}</strong>
                        </span>
                        <span className="sb-legend-item">
                          <span className="sb-legend-swatch" style={{ backgroundColor: 'var(--sb-accent-500)' }} />
                          Chờ duyệt <strong>{ownerApps.pending}</strong>
                        </span>
                        <span className="sb-legend-item">
                          <span className="sb-legend-swatch" style={{ backgroundColor: 'var(--sb-danger)' }} />
                          Từ chối <strong>{ownerApps.rejected}</strong>
                        </span>
                      </div>
                    </div>
                  </>
                )}
              </div>
            </article>

            {/* Panel 2: User Composition & Account Health */}
            <article className="sb-admin-panel">
              <header className="sb-admin-panel-header">
                <h2 className="sb-admin-panel-title">Cơ cấu tài khoản</h2>
                <Link to={ROUTES.ADMIN_USERS} className="sb-admin-panel-link">
                  <span>Danh sách</span>
                  <ArrowUpRight size={14} aria-hidden="true" />
                </Link>
              </header>

              <div className="sb-admin-panel-body">
                {loading ? (
                  <div className="sb-skeleton-block" style={{ height: '164px' }} />
                ) : (
                  <>
                    <div className="sb-donut-layout">
                      <RoleDonutChart
                        customerCount={users.customerCount}
                        ownerCount={users.ownerCount}
                        adminCount={users.adminCount}
                        total={users.total}
                      />

                      <div className="sb-role-list">
                        <div className="sb-role-row">
                          <span className="sb-role-name">
                            <span className="sb-legend-swatch" style={{ backgroundColor: '#2D8A70' }} />
                            Khách hàng
                          </span>
                          <span className="sb-role-val">
                            {users.customerCount}
                            <span className="sb-role-pct">{formatPct(users.customerCount, users.total)}</span>
                          </span>
                        </div>
                        <div className="sb-role-row">
                          <span className="sb-role-name">
                            <span className="sb-legend-swatch" style={{ backgroundColor: '#F2A93B' }} />
                            Đối tác Chủ sân
                          </span>
                          <span className="sb-role-val">
                            {users.ownerCount}
                            <span className="sb-role-pct">{formatPct(users.ownerCount, users.total)}</span>
                          </span>
                        </div>
                        <div className="sb-role-row">
                          <span className="sb-role-name">
                            <span className="sb-legend-swatch" style={{ backgroundColor: '#123B32' }} />
                            Quản trị viên
                          </span>
                          <span className="sb-role-val">
                            {users.adminCount}
                            <span className="sb-role-pct">{formatPct(users.adminCount, users.total)}</span>
                          </span>
                        </div>
                      </div>
                    </div>

                    <div className="sb-account-health-grid">
                      <div className="sb-account-health-cell">
                        <span className="sb-account-health-label">Hoạt động</span>
                        <span className="sb-account-health-val is-success">{users.activeCount}</span>
                      </div>
                      <div className="sb-account-health-cell">
                        <span className="sb-account-health-label">Chưa kích hoạt</span>
                        <span className="sb-account-health-val">{users.inactiveCount}</span>
                      </div>
                      <div className="sb-account-health-cell">
                        <span className="sb-account-health-label">Đang bị khóa</span>
                        <span className={`sb-account-health-val ${users.bannedCount > 0 ? 'is-danger' : ''}`}>
                          {users.bannedCount}
                        </span>
                      </div>
                    </div>
                  </>
                )}
              </div>
            </article>
          </div>
        </div>
      </div>
    </div>
  );
}

export default AdminDashboardPage;

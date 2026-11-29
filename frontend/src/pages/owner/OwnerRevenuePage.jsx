import React, { useState, useEffect, useCallback } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../contexts/AuthContext.jsx';
import { ownerDashboardService } from '../../services/ownerDashboardService.js';
import { ownerFacilityService } from '../../services/ownerFacilityService.js';
import { formatCurrency, formatDate } from '../../utils/formatters.js';
import { StatusBadge } from '../../components/ui/StatusBadge.jsx';
import { EmptyState } from '../../components/ui/EmptyState.jsx';
import { DollarSign, AlertCircle, RefreshCw, Eye } from 'lucide-react';

export function OwnerRevenuePage() {
  const { user } = useAuth();
  const [facilities, setFacilities] = useState([]);
  const [selectedFac, setSelectedFac] = useState('');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [revenueData, setRevenueData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState('');

  useEffect(() => {
    if (!user) return;
    ownerFacilityService
      .getMyFacilities()
      .catch(() => [])
      .then((fList) => {
        setFacilities(fList);
      });
  }, [user]);

  const fetchRevenueReport = useCallback(async () => {
    if (!user) return;
    setLoading(true);
    setErrorMessage('');
    try {
      const data = await ownerDashboardService.getOwnerRevenue({
        from: fromDate,
        to: toDate,
        facilityId: selectedFac
      });
      setRevenueData(data);
    } catch (err) {
      setErrorMessage(err?.message || 'Không thể tải báo cáo doanh thu từ máy chủ.');
    } finally {
      setLoading(false);
    }
  }, [user, fromDate, toDate, selectedFac]);

  useEffect(() => {
    fetchRevenueReport();
  }, [fetchRevenueReport]);

  const totalPaid = revenueData?.totalPaidAmount || 0;
  const totalDeposit = revenueData?.totalDepositCollected || 0;
  const totalRemaining = revenueData?.totalRemainingAmount || 0;
  const totalRefunded = revenueData?.totalRefundAmount || 0;
  const paidCount = revenueData?.paidBookingCount || 0;
  const refundedCount = revenueData?.refundedBookingCount || 0;
  const transactions = revenueData?.transactions || [];
  const courtBreakdown = revenueData?.courtBreakdown || [];

  return (
    <div>
      <div
        style={{
          display: 'flex',
          flexWrap: 'wrap',
          alignItems: 'center',
          justifyContent: 'space-between',
          marginBottom: '24px',
          gap: '16px'
        }}
      >
        <div>
          <h1 style={{ fontSize: '1.65rem', marginBottom: '6px' }}>Báo cáo doanh thu & Dòng tiền</h1>
          <p style={{ color: 'var(--sb-text-secondary)' }}>
            Thống kê tài chính từ các đơn đặt sân trực tuyến và thanh toán phần còn lại tại sân
          </p>
        </div>

        {/* Bộ lọc cơ sở & khoảng ngày */}
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '12px', alignItems: 'center' }}>
          <input
            type="date"
            className="form-control"
            style={{ width: '160px' }}
            value={fromDate}
            onChange={(e) => setFromDate(e.target.value)}
            title="Từ ngày"
          />
          <span>→</span>
          <input
            type="date"
            className="form-control"
            style={{ width: '160px' }}
            value={toDate}
            onChange={(e) => setToDate(e.target.value)}
            title="Đến ngày"
          />
          <select
            className="form-control"
            style={{ minWidth: '220px' }}
            value={selectedFac}
            onChange={(e) => setSelectedFac(e.target.value)}
          >
            <option value="">Tất cả các cơ sở</option>
            {facilities.map((f) => {
              const fId = f.id || f._id;
              return (
                <option key={fId} value={fId}>
                  {f.name}
                </option>
              );
            })}
          </select>
        </div>
      </div>

      {loading ? (
        <div style={{ textAlign: 'center', padding: '60px' }}>
          Đang tải báo cáo doanh thu từ máy chủ...
        </div>
      ) : errorMessage ? (
        <div className="card" style={{ padding: '32px', textAlign: 'center' }}>
          <div
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              justifyContent: 'center',
              width: '48px',
              height: '48px',
              borderRadius: '50%',
              backgroundColor: 'var(--sb-danger-bg)',
              color: 'var(--sb-danger)',
              marginBottom: '12px'
            }}
          >
            <AlertCircle size={24} />
          </div>
          <h3 style={{ fontSize: '1.1rem', marginBottom: '8px' }}>Không thể tải báo cáo doanh thu</h3>
          <p style={{ color: 'var(--sb-text-secondary)', marginBottom: '16px' }}>{errorMessage}</p>
          <button type="button" onClick={fetchRevenueReport} className="btn btn-primary btn-sm">
            <RefreshCw size={15} /> Thử lại
          </button>
        </div>
      ) : (
        <>
          {/* 4 Financial KPI cards */}
          <div
            style={{
              display: 'grid',
              gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
              gap: '20px',
              marginBottom: '28px'
            }}
          >
            <div className="card" style={{ padding: '20px' }}>
              <div style={{ color: 'var(--sb-text-muted)', fontSize: '0.8rem', marginBottom: '8px' }}>
                Tổng doanh thu thực nhận
              </div>
              <div style={{ fontSize: '1.6rem', fontWeight: 800, color: 'var(--sb-primary-900)' }}>
                {formatCurrency(totalPaid)}
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--sb-success)', marginTop: '4px', fontWeight: 600 }}>
                {paidCount} đơn đã thu tiền
              </div>
            </div>

            <div className="card" style={{ padding: '20px' }}>
              <div style={{ color: 'var(--sb-text-muted)', fontSize: '0.8rem', marginBottom: '8px' }}>
                Tổng tiền cọc 20% đã thu
              </div>
              <div style={{ fontSize: '1.6rem', fontWeight: 800, color: 'var(--sb-primary-700)' }}>
                {formatCurrency(totalDeposit)}
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--sb-text-muted)', marginTop: '4px' }}>
                Từ các đơn đặt cọc giữ sân
              </div>
            </div>

            <div className="card" style={{ padding: '20px' }}>
              <div style={{ color: 'var(--sb-text-muted)', fontSize: '0.8rem', marginBottom: '8px' }}>
                Tổng tiền còn phải thu tại sân (80%)
              </div>
              <div style={{ fontSize: '1.6rem', fontWeight: 800, color: 'var(--sb-warning)' }}>
                {formatCurrency(totalRemaining)}
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--sb-text-muted)', marginTop: '4px' }}>
                Thu trực tiếp khi khách đến sân
              </div>
            </div>

            <div className="card" style={{ padding: '20px' }}>
              <div style={{ color: 'var(--sb-text-muted)', fontSize: '0.8rem', marginBottom: '8px' }}>
                Tổng tiền đã hoàn trả (Hủy sân)
              </div>
              <div style={{ fontSize: '1.6rem', fontWeight: 800, color: 'var(--sb-danger)' }}>
                {formatCurrency(totalRefunded)}
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--sb-text-muted)', marginTop: '4px' }}>
                {refundedCount} đơn hủy hoàn tiền
              </div>
            </div>
          </div>

          {/* Thống kê doanh thu theo từng sân */}
          {courtBreakdown.length > 0 && (
            <div className="card" style={{ padding: '24px', marginBottom: '24px' }}>
              <h3 style={{ fontSize: '1.15rem', marginBottom: '16px' }}>
                Thống kê doanh thu theo từng sân thể thao
              </h3>
              <div className="table-wrapper">
                <table className="sb-table">
                  <thead>
                    <tr>
                      <th>Tên sân</th>
                      <th>Cơ sở</th>
                      <th>Số đơn đặt</th>
                      <th>Doanh thu thực nhận</th>
                      <th>Còn phải thu (80%)</th>
                    </tr>
                  </thead>
                  <tbody>
                    {courtBreakdown.map((item) => (
                      <tr key={item.courtId}>
                        <td style={{ fontWeight: 700 }}>{item.courtName}</td>
                        <td>{item.facilityName || '—'}</td>
                        <td>{item.bookingCount} đơn</td>
                        <td style={{ fontWeight: 700, color: 'var(--sb-primary-700)' }}>
                          {formatCurrency(item.paidAmount)}
                        </td>
                        <td style={{ fontWeight: 600, color: 'var(--sb-warning)' }}>
                          {formatCurrency(item.remainingAmount)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}

          {/* Transaction Breakdown Table */}
          <div className="card" style={{ padding: '24px' }}>
            <h3 style={{ fontSize: '1.15rem', marginBottom: '16px' }}>
              Bảng kê giao dịch đặt sân chi tiết ({transactions.length} đơn)
            </h3>

            {transactions.length === 0 ? (
              <EmptyState
                icon={DollarSign}
                title="Chưa có giao dịch nào"
                description="Chưa có đơn đặt sân nào phát sinh trong khoảng thời gian đã chọn."
              />
            ) : (
              <div className="table-wrapper">
                <table className="sb-table">
                  <thead>
                    <tr>
                      <th>Mã đơn</th>
                      <th>Khách hàng</th>
                      <th>Sân & Cơ sở</th>
                      <th>Ngày thi đấu</th>
                      <th>Doanh thu</th>
                      <th>Trạng thái tiền</th>
                      <th>Thao tác</th>
                    </tr>
                  </thead>
                  <tbody>
                    {transactions.map((b) => {
                      const bId = b.id || b._id;
                      return (
                        <tr key={bId}>
                          <td style={{ fontWeight: 800, fontFamily: 'monospace' }}>{b.bookingCode}</td>
                          <td>
                            <div style={{ fontWeight: 600 }}>{b.customer?.fullName || 'Khách hàng'}</div>
                            <div style={{ fontSize: '0.75rem', color: 'var(--sb-text-muted)' }}>
                              {b.customer?.phone || ''}
                            </div>
                          </td>
                          <td>
                            <div style={{ fontWeight: 600 }}>{b.court?.name || 'Sân thể thao'}</div>
                            <div style={{ fontSize: '0.75rem', color: 'var(--sb-text-muted)' }}>
                              {b.facility?.name || ''}
                            </div>
                          </td>
                          <td>{formatDate(b.bookingDate || b.items?.[0]?.bookingDate)}</td>
                          <td>
                            <div style={{ fontWeight: 700, color: 'var(--sb-primary-700)' }}>
                              Đã thu: {formatCurrency(b.priceDetails?.paidAmount ?? 0)}
                            </div>
                            <div style={{ fontSize: '0.75rem', color: 'var(--sb-text-muted)' }}>
                              Tổng đơn: {formatCurrency(b.priceDetails?.originalAmount ?? 0)}
                            </div>
                          </td>
                          <td>
                            <StatusBadge status={b.paymentStatus} />
                          </td>
                          <td>
                            <Link to={`/owner/bookings/${bId}`} className="btn btn-secondary btn-sm">
                              <Eye size={14} /> Chi tiết
                            </Link>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </>
      )}
    </div>
  );
}

export default OwnerRevenuePage;

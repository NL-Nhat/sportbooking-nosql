package com.example.backend.dtos.dashboard;

import com.example.backend.dtos.booking.OwnerBookingDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OwnerDashboardSummaryDto {

    private BigDecimal totalPaidRevenue;

    private BigDecimal currentMonthRevenue;

    private BigDecimal totalRemainingRevenue;

    private Integer totalBookings;

    private Integer pendingPaymentBookings;

    private Integer confirmedBookings;

    private Integer completedBookings;

    private Integer todayBookingsCount;

    private Integer totalFacilities;

    private Integer approvedFacilities;

    private Integer totalCourts;

    private Integer availableCourts;

    private List<MonthlyRevenueItemDto> monthlyRevenue;

    private List<OwnerBookingDto> recentBookings;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MonthlyRevenueItemDto {
        private String month;
        private String yearMonth;
        private BigDecimal amount;
    }
}

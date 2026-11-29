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
public class OwnerRevenueResponseDto {

    private String from;

    private String to;

    private String facilityId;

    private BigDecimal totalPaidAmount;

    private BigDecimal totalDepositCollected;

    private BigDecimal totalRemainingAmount;

    private BigDecimal totalRefundAmount;

    private BigDecimal averageOrderAmount;

    private Integer paidBookingCount;

    private Integer refundedBookingCount;

    private Integer totalBookingCount;

    private List<FacilityRevenueItemDto> facilityBreakdown;

    private List<CourtRevenueItemDto> courtBreakdown;

    private List<OwnerBookingDto> transactions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FacilityRevenueItemDto {
        private String facilityId;
        private String facilityName;
        private Integer bookingCount;
        private BigDecimal paidAmount;
        private BigDecimal remainingAmount;
        private BigDecimal refundAmount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CourtRevenueItemDto {
        private String courtId;
        private String courtName;
        private String facilityId;
        private String facilityName;
        private Integer bookingCount;
        private BigDecimal paidAmount;
        private BigDecimal remainingAmount;
    }
}

package com.example.backend.dtos.payment;

import com.example.backend.models.Booking;
import com.example.backend.models.Payment;
import com.example.backend.models.embedded.PriceDetails;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * DTO phản hồi thông tin giao dịch thanh toán cho khách hàng.
 * Không trả về các field nhạy cảm hoặc thông tin giao dịch giả lập.
 */
public record CustomerPaymentResponse(
        String paymentId,
        String bookingId,
        String paymentType,
        String paymentOption,
        BigDecimal amount,
        String currency,
        String method,
        String status,
        BigDecimal projectedRemainingAmount,
        Instant holdExpiresAt,
        String provider,
        String transactionCode,
        Instant paidAt,
        Instant refundedAt,
        String failureReason,
        Instant createdAt,
        Instant updatedAt
) {

    public static CustomerPaymentResponse from(Payment payment, Booking booking) {
        String paymentOption = resolvePaymentOption(payment, booking);
        BigDecimal projectedRemainingAmount = resolveProjectedRemainingAmount(payment, booking);
        Instant holdExpiresAt = booking != null ? booking.getHoldExpiresAt() : null;

        return new CustomerPaymentResponse(
                payment.getId(),
                payment.getBookingId(),
                payment.getPaymentType(),
                paymentOption,
                payment.getAmount(),
                payment.getCurrency(),
                payment.getMethod(),
                payment.getStatus(),
                projectedRemainingAmount,
                holdExpiresAt,
                payment.getProvider(),
                payment.getTransactionCode(),
                payment.getPaidAt(),
                payment.getRefundedAt(),
                payment.getFailureReason(),
                payment.getCreatedAt(),
                payment.getUpdatedAt()
        );
    }

    private static String resolvePaymentOption(Payment payment, Booking booking) {
        if ("DEPOSIT".equals(payment.getPaymentType())) {
            return "DEPOSIT_20_PERCENT";
        }
        if ("FULL".equals(payment.getPaymentType())) {
            return "FULL_PAYMENT";
        }
        return booking != null ? booking.getPaymentOption() : null;
    }

    private static BigDecimal resolveProjectedRemainingAmount(Payment payment, Booking booking) {
        if (booking == null || booking.getPriceDetails() == null) {
            return null;
        }
        PriceDetails priceDetails = booking.getPriceDetails();
        if ("PAID".equals(payment.getStatus())) {
            return priceDetails.getRemainingAmount();
        }
        if ("PENDING".equals(payment.getStatus())) {
            if ("DEPOSIT".equals(payment.getPaymentType())
                    && priceDetails.getOriginalAmount() != null
                    && payment.getAmount() != null) {
                return priceDetails.getOriginalAmount().subtract(payment.getAmount());
            }
            if ("FULL".equals(payment.getPaymentType())) {
                return BigDecimal.ZERO;
            }
        }
        return priceDetails.getRemainingAmount();
    }
}

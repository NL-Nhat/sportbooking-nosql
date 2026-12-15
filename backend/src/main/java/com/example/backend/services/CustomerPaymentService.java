package com.example.backend.services;

import com.example.backend.dtos.payment.CreateCustomerPaymentRequest;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Booking;
import com.example.backend.models.BookingSlot;
import com.example.backend.models.Payment;
import com.example.backend.models.User;
import com.example.backend.models.embedded.BookingItem;
import com.example.backend.models.embedded.PriceDetails;
import com.example.backend.repositories.BookingRepository;
import com.example.backend.repositories.BookingSlotRepository;
import com.example.backend.repositories.PaymentRepository;
import com.example.backend.security.AuthHelper;
import com.example.backend.services.CustomerBookingReservationService.PaymentEligibility;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Service kiểm tra nghiệp vụ và chuẩn bị giao dịch thanh toán lần đầu cho CUSTOMER.
 * Không thực hiện ghi dữ liệu MongoDB hoặc xác nhận thanh toán trong lớp chuẩn bị này.
 */
@Service
@RequiredArgsConstructor
public class CustomerPaymentService {

    private static final String OPTION_DEPOSIT = "DEPOSIT_20_PERCENT";
    private static final String OPTION_FULL = "FULL_PAYMENT";
    private static final Set<String> VALID_PAYMENT_OPTIONS = Set.of(OPTION_DEPOSIT, OPTION_FULL);

    private final AuthHelper authHelper;
    private final BookingRepository bookingRepository;
    private final BookingSlotRepository bookingSlotRepository;
    private final PaymentRepository paymentRepository;
    private final CustomerBookingReservationService customerBookingReservationService;

    /**
     * Kết quả chuẩn bị giao dịch thanh toán trong bộ nhớ (chưa ghi Database).
     */
    public record PreparedPayment(
            Booking booking,
            Payment payment,
            String paymentOption,
            BigDecimal projectedRemainingAmount
    ) {}

    public PreparedPayment preparePayment(
            String authorizationHeader,
            String bookingId,
            CreateCustomerPaymentRequest request
    ) {
        return preparePayment(authorizationHeader, bookingId, request, Instant.now());
    }

    PreparedPayment preparePayment(
            String authorizationHeader,
            String bookingId,
            CreateCustomerPaymentRequest request,
            Instant now
    ) {
        User customer = authHelper.authenticateCustomer(authorizationHeader);
        if (customer.getRoles() == null || !customer.getRoles().contains("CUSTOMER")) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN_CUSTOMER_ONLY",
                    "Tài khoản không có quyền thực hiện thanh toán đặt sân"
            );
        }

        if (bookingId == null || !ObjectId.isValid(bookingId)) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "ID đơn đặt sân không hợp lệ"
            );
        }

        String paymentOption = validateAndNormalizeOption(request);

        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !Objects.equals(booking.getCustomerId(), customer.getId())) {
            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "BOOKING_NOT_FOUND",
                    "Không tìm thấy đơn đặt sân"
            );
        }

        Instant effectiveNow = now != null ? now : Instant.now();

        PaymentEligibility eligibility =
                customerBookingReservationService.evaluatePaymentEligibility(booking, effectiveNow);
        if (!eligibility.eligible()) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    eligibility.ineligibleCode(),
                    eligibility.ineligibleReason()
            );
        }

        validateHoldingSlots(booking, effectiveNow);
        validateExistingPayments(booking.getId());

        PriceDetails priceDetails = booking.getPriceDetails();
        BigDecimal originalAmount = priceDetails.getOriginalAmount();

        String paymentType;
        BigDecimal amount;
        BigDecimal projectedRemainingAmount;

        if (OPTION_DEPOSIT.equals(paymentOption)) {
            paymentType = "DEPOSIT";
            amount = priceDetails.getDepositRequired();
            projectedRemainingAmount = originalAmount.subtract(amount);
        } else {
            paymentType = "FULL";
            amount = originalAmount;
            projectedRemainingAmount = BigDecimal.ZERO;
        }

        Payment payment = Payment.builder()
                .id(new ObjectId().toHexString())
                .bookingId(booking.getId())
                .customerId(customer.getId())
                .paymentType(paymentType)
                .amount(amount)
                .currency("VND")
                .method("ONLINE")
                .status("PENDING")
                .createdAt(effectiveNow)
                .updatedAt(effectiveNow)
                .build();

        return new PreparedPayment(
                booking,
                payment,
                paymentOption,
                projectedRemainingAmount
        );
    }

    private String validateAndNormalizeOption(CreateCustomerPaymentRequest request) {
        if (request == null || request.paymentOption() == null || request.paymentOption().isBlank()) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Vui lòng chọn hình thức thanh toán"
            );
        }

        String normalized = request.paymentOption().trim();
        if (!VALID_PAYMENT_OPTIONS.contains(normalized)) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Hình thức thanh toán không hợp lệ"
            );
        }
        return normalized;
    }

    private void validateHoldingSlots(Booking booking, Instant now) {
        List<BookingSlot> slots = bookingSlotRepository.findByBookingId(booking.getId());
        List<BookingItem> items = booking.getItems();

        if (slots == null || slots.isEmpty() || slots.size() != items.size()) {
            throw slotsNotAvailable();
        }

        Map<String, BookingSlot> slotsByKey = new HashMap<>(slots.size());
        for (BookingSlot slot : slots) {
            if (slot == null
                    || !Objects.equals(booking.getId(), slot.getBookingId())
                    || !Objects.equals(booking.getCourtId(), slot.getCourtId())
                    || slot.getSlotDate() == null
                    || slot.getSlotDate().isBlank()
                    || slot.getStartAt() == null
                    || slot.getEndAt() == null
                    || !slot.getStartAt().isBefore(slot.getEndAt())
                    || !"HOLD".equals(slot.getStatus())
                    || slot.getExpiresAt() == null
                    || !slot.getExpiresAt().isAfter(now)
                    || !slot.getExpiresAt().equals(booking.getHoldExpiresAt())) {
                throw slotsNotAvailable();
            }

            String key = slotKey(slot.getSlotDate(), slot.getStartAt(), slot.getEndAt());
            if (slotsByKey.putIfAbsent(key, slot) != null) {
                throw slotsNotAvailable();
            }
        }

        for (BookingItem item : items) {
            String key = slotKey(item.getBookingDate(), item.getStartAt(), item.getEndAt());
            if (slotsByKey.remove(key) == null) {
                throw slotsNotAvailable();
            }
        }

        if (!slotsByKey.isEmpty()) {
            throw slotsNotAvailable();
        }
    }

    private void validateExistingPayments(String bookingId) {
        List<Payment> payments = paymentRepository.findByBookingIdOrderByCreatedAtDesc(bookingId);
        if (payments == null || payments.isEmpty()) {
            return;
        }

        for (Payment payment : payments) {
            if (payment == null) {
                continue;
            }
            String type = payment.getPaymentType();
            String status = payment.getStatus();

            if (("DEPOSIT".equals(type) || "FULL".equals(type)) && "PAID".equals(status)) {
                throw new AppException(
                        HttpStatus.CONFLICT,
                        "INITIAL_PAYMENT_ALREADY_PAID",
                        "Đơn đặt sân đã có giao dịch thanh toán ban đầu thành công"
                );
            }

            if ("PENDING".equals(status)) {
                throw new AppException(
                        HttpStatus.CONFLICT,
                        "PAYMENT_ALREADY_PENDING",
                        "Đơn đặt sân đang có giao dịch thanh toán chờ xử lý"
                );
            }
        }
    }

    private String slotKey(String date, Instant startAt, Instant endAt) {
        return date + "|" + startAt + "|" + endAt;
    }

    private AppException slotsNotAvailable() {
        return new AppException(
                HttpStatus.CONFLICT,
                "BOOKING_SLOTS_NOT_AVAILABLE",
                "Các khung giờ giữ chỗ của đơn đặt sân không còn hợp lệ để thanh toán"
        );
    }
}

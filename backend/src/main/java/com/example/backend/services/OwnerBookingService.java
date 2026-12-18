package com.example.backend.services;

import com.example.backend.dtos.booking.OwnerBookingDto;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Booking;
import com.example.backend.models.BookingSlot;
import com.example.backend.models.Court;
import com.example.backend.models.Facility;
import com.example.backend.models.Payment;
import com.example.backend.models.User;
import com.example.backend.models.embedded.BookingItem;
import com.example.backend.models.embedded.PriceDetails;
import com.example.backend.repositories.BookingRepository;
import com.example.backend.repositories.BookingSlotRepository;
import com.example.backend.repositories.CourtRepository;
import com.example.backend.repositories.FacilityRepository;
import com.example.backend.repositories.PaymentRepository;
import com.example.backend.repositories.UserRepository;
import com.example.backend.security.JwtUtil;
import com.mongodb.MongoException;
import org.springframework.dao.DuplicateKeyException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.function.Supplier;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OwnerBookingService {

    private static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter HH_MM_FORMATTER = DateTimeFormatter.ofPattern("HH:mm").withZone(DEFAULT_ZONE);

    private final BookingRepository bookingRepository;
    private final BookingSlotRepository bookingSlotRepository;
    private final PaymentRepository paymentRepository;
    private final CourtRepository courtRepository;
    private final FacilityRepository facilityRepository;
    private final UserRepository userRepository;
    private final JwtUtil jwtUtil;
    private final MongoDatabaseFactory mongoDatabaseFactory;

    public List<OwnerBookingDto> getOwnerBookings(
            String authorizationHeader,
            String facilityId,
            String courtId,
            String bookingDate,
            String status,
            String paymentStatus,
            String keyword
    ) {
        User owner = authenticateOwner(authorizationHeader);

        List<Facility> ownedFacilities = facilityRepository.findByOwnerIdOrderByCreatedAtDesc(owner.getId());
        if (ownedFacilities.isEmpty()) {
            return Collections.emptyList();
        }

        Map<String, Facility> facilitiesById = new HashMap<>();
        for (Facility facility : ownedFacilities) {
            if (facility.getId() != null) {
                facilitiesById.put(facility.getId(), facility);
            }
        }

        String normalizedFacilityId = facilityId != null ? facilityId.trim() : "";
        Set<String> targetFacilityIds;
        if (!normalizedFacilityId.isEmpty()) {
            if (!facilitiesById.containsKey(normalizedFacilityId)) {
                throw new AppException(
                        HttpStatus.NOT_FOUND,
                        "FACILITY_NOT_FOUND",
                        "Không tìm thấy cơ sở thể thao thuộc quyền sở hữu của bạn"
                );
            }
            targetFacilityIds = Collections.singleton(normalizedFacilityId);
        } else {
            targetFacilityIds = facilitiesById.keySet();
        }

        List<Booking> bookings = bookingRepository.findByFacilityIdInOrderByCreatedAtDesc(targetFacilityIds);
        if (bookings.isEmpty()) {
            return Collections.emptyList();
        }

        String normalizedCourtId = courtId != null ? courtId.trim() : "";
        if (!normalizedCourtId.isEmpty()) {
            bookings = bookings.stream()
                    .filter(b -> normalizedCourtId.equals(b.getCourtId()))
                    .collect(Collectors.toList());
        }

        String normalizedDate = bookingDate != null ? bookingDate.trim() : "";
        if (!normalizedDate.isEmpty()) {
            bookings = bookings.stream()
                    .filter(b -> matchesBookingDate(b, normalizedDate))
                    .collect(Collectors.toList());
        }

        String normalizedStatus = status != null ? status.trim().toUpperCase(Locale.ROOT) : "";
        if (!normalizedStatus.isEmpty() && !"ALL".equals(normalizedStatus)) {
            bookings = bookings.stream()
                    .filter(b -> b.getStatus() != null && normalizedStatus.equalsIgnoreCase(b.getStatus()))
                    .collect(Collectors.toList());
        }

        String normalizedPaymentStatus = paymentStatus != null ? paymentStatus.trim().toUpperCase(Locale.ROOT) : "";
        if (!normalizedPaymentStatus.isEmpty() && !"ALL".equals(normalizedPaymentStatus)) {
            bookings = bookings.stream()
                    .filter(b -> b.getPaymentStatus() != null && normalizedPaymentStatus.equalsIgnoreCase(b.getPaymentStatus()))
                    .collect(Collectors.toList());
        }

        if (bookings.isEmpty()) {
            return Collections.emptyList();
        }

        Set<String> customerIds = new LinkedHashSet<>();
        Set<String> courtIds = new LinkedHashSet<>();
        List<String> bookingIds = new ArrayList<>(bookings.size());

        for (Booking booking : bookings) {
            if (booking.getId() != null) {
                bookingIds.add(booking.getId());
            }
            if (booking.getCustomerId() != null) {
                customerIds.add(booking.getCustomerId());
            }
            if (booking.getCourtId() != null) {
                courtIds.add(booking.getCourtId());
            }
        }

        Map<String, User> customersById = new HashMap<>();
        if (!customerIds.isEmpty()) {
            for (User customer : userRepository.findAllById(customerIds)) {
                if (customer.getId() != null) {
                    customersById.put(customer.getId(), customer);
                }
            }
        }

        Map<String, Court> courtsById = new HashMap<>();
        if (!courtIds.isEmpty()) {
            for (Court court : courtRepository.findAllById(courtIds)) {
                if (court.getId() != null) {
                    courtsById.put(court.getId(), court);
                }
            }
        }

        Map<String, List<Payment>> paymentsByBookingId = new HashMap<>();
        if (!bookingIds.isEmpty()) {
            List<Payment> allPayments = paymentRepository.findByBookingIdInOrderByCreatedAtDesc(bookingIds);
            for (Payment payment : allPayments) {
                if (payment.getBookingId() != null) {
                    paymentsByBookingId
                            .computeIfAbsent(payment.getBookingId(), k -> new ArrayList<>())
                            .add(payment);
                }
            }
        }

        String normalizedKeyword = keyword != null ? keyword.trim().toLowerCase(Locale.ROOT) : "";
        List<OwnerBookingDto> result = new ArrayList<>();

        for (Booking booking : bookings) {
            User customer = customersById.get(booking.getCustomerId());
            Court court = courtsById.get(booking.getCourtId());
            Facility facility = facilitiesById.get(booking.getFacilityId());

            if (!normalizedKeyword.isEmpty() && !matchesKeyword(booking, customer, court, normalizedKeyword)) {
                continue;
            }

            List<Payment> payments = paymentsByBookingId.getOrDefault(booking.getId(), Collections.emptyList());
            result.add(toDto(booking, customer, facility, court, payments));
        }

        return result;
    }

    public OwnerBookingDto getOwnerBookingDetail(
            String authorizationHeader,
            String bookingId
    ) {
        User owner = authenticateOwner(authorizationHeader);
        Booking booking = findOwnedBookingOrThrow(owner.getId(), bookingId);

        User customer = booking.getCustomerId() != null
                ? userRepository.findById(booking.getCustomerId()).orElse(null)
                : null;
        Facility facility = booking.getFacilityId() != null
                ? facilityRepository.findById(booking.getFacilityId()).orElse(null)
                : null;
        Court court = booking.getCourtId() != null
                ? courtRepository.findById(booking.getCourtId()).orElse(null)
                : null;
        List<Payment> payments = paymentRepository.findByBookingIdOrderByCreatedAtDesc(booking.getId());

        return toDto(booking, customer, facility, court, payments);
    }
    // Xu ly cac thao tac thay doi booking trong transaction
    
private OwnerBookingDto runBookingTransaction(
        Supplier<OwnerBookingDto> action
) {
    org.bson.Document hello = mongoDatabaseFactory.getMongoDatabase() != null
            ? mongoDatabaseFactory.getMongoDatabase().runCommand(new org.bson.Document("hello", 1))
            : null;
    boolean supportsTransactions = hello != null
            && (hello.getString("setName") != null || "isdbgrid".equals(hello.getString("msg")));

    try {
        if (!supportsTransactions) {
            return action.get();
        }

        TransactionTemplate transactionTemplate =
                new TransactionTemplate(
                        new MongoTransactionManager(
                                mongoDatabaseFactory
                        )
                );

        return transactionTemplate.execute(
                status -> action.get()
        );

    } catch (DuplicateKeyException ex) {
        throw new AppException(
                HttpStatus.CONFLICT,
                "DUPLICATE_TRANSACTION_CODE",
                "Giao dịch đã được ghi nhận"
        );

    } catch (RuntimeException ex) {
        Throwable cause = ex;

        while (cause != null) {
            if (cause instanceof MongoException mongoError) {

                if (mongoError.hasErrorLabel(
                        "UnknownTransactionCommitResult"
                )) {
                    throw new AppException(
                            HttpStatus.SERVICE_UNAVAILABLE,
                            "TRANSACTION_RESULT_UNKNOWN",
                            "Chưa xác định kết quả. Vui lòng tải lại đơn"
                    );
                }

                if (mongoError.hasErrorLabel(
                        "TransientTransactionError"
                )) {
                    throw new AppException(
                            HttpStatus.CONFLICT,
                            "BOOKING_STATE_CHANGED",
                            "Đơn đang được xử lý. Vui lòng tải lại"
                    );
                }
            }

            cause = cause.getCause();
        }

        throw ex;
    }
}

    
public OwnerBookingDto collectRemainingPayment(
        String authorizationHeader,
        String bookingId,
        String paymentMethod
) {
    return runBookingTransaction(() -> {

        User owner = authenticateOwner(
                authorizationHeader
        );

        Booking booking = findOwnedBookingOrThrow(
                owner.getId(),
                bookingId
        );

        // Chi thu tien don da xac nhan va dat coc
        if (!"CONFIRMED".equals(booking.getStatus())
                || !"DEPOSIT_PAID".equals(
                        booking.getPaymentStatus()
                )) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "PAYMENT_STATUS_NOT_ELIGIBLE",
                    "Đơn không đủ điều kiện thu tiền còn lại"
            );
        }

        PriceDetails price = booking.getPriceDetails();

        if (price == null
                || price.getOriginalAmount() == null
                || price.getDepositRequired() == null
                || price.getPaidAmount() == null
                || price.getRemainingAmount() == null
                || !"VND".equals(price.getCurrency())) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "INVALID_PRICE_DETAILS",
                    "Thông tin chi phí không hợp lệ"
            );
        }

        BigDecimal total = price.getOriginalAmount();
        BigDecimal paid = price.getPaidAmount();
        BigDecimal remaining = price.getRemainingAmount();

        if (total.signum() <= 0
                || paid.signum() <= 0
                || remaining.signum() <= 0
                || paid.compareTo(
                        price.getDepositRequired()
                ) != 0
                || remaining.compareTo(
                        total.subtract(paid)
                ) != 0) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "INVALID_REMAINING_AMOUNT",
                    "Số tiền còn lại không hợp lệ"
            );
        }

        // Kiem tra giao dich da ton tai
        List<Payment> payments = paymentRepository
                .findByBookingIdOrderByCreatedAtDesc(
                        booking.getId()
                );

        boolean hasBlockingPayment = payments.stream()
                .anyMatch(payment ->
                        "PENDING".equals(payment.getStatus())
                        || "REFUND_PENDING".equals(payment.getStatus())
                        || ("REMAINING".equals(payment.getPaymentType())
                            && "PAID".equals(payment.getStatus()))
                );

        if (hasBlockingPayment) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "PAYMENT_ALREADY_EXISTS",
                    "Đơn đã có giao dịch hoặc đang chờ xử lý"
            );
        }

        String normalizedMethod =
                paymentMethod == null
                        ? "CASH"
                        : paymentMethod.trim()
                                .toUpperCase(Locale.ROOT);

        if (!Set.of(
                "CASH",
                "BANK_TRANSFER",
                "ONLINE"
        ).contains(normalizedMethod)) {
            normalizedMethod = "CASH";
        }

        Instant now = Instant.now();

        // Tao giao dich thu tien tai san
        Payment payment = Payment.builder()
                .bookingId(booking.getId())
                .customerId(booking.getCustomerId())
                .paymentType("REMAINING")
                .amount(remaining)
                .currency(price.getCurrency())
                .method(normalizedMethod)
                .provider("AT_VENUE")
                .transactionCode(
                        "REMAINING-" + booking.getId()
                )
                .providerEventId(
                        "remaining:" + booking.getId()
                )
                .status("PAID")
                .paidAt(now)
                .createdAt(now)
                .updatedAt(now)
                .build();

        // Cap nhat booking trong cung transaction
        price.setPaidAmount(total);
        price.setRemainingAmount(BigDecimal.ZERO);

        booking.setPriceDetails(price);
        booking.setPaymentStatus("PAID");
        booking.setUpdatedAt(now);

        bookingRepository.save(booking);
        paymentRepository.insert(payment);

        return getOwnerBookingDetail(
                authorizationHeader,
                booking.getId()
        );
    });
}

    public OwnerBookingDto completeBooking(
            String authorizationHeader,
            String bookingId
    ) {
        return runBookingTransaction(() ->
                completeBookingInternal(
                        authorizationHeader,
                        bookingId
                )
        );
    }
    private OwnerBookingDto completeBookingInternal(
            String authorizationHeader,
            String bookingId
    ) {
        User owner = authenticateOwner(authorizationHeader);
        Booking booking = findOwnedBookingOrThrow(owner.getId(), bookingId);

        if ("COMPLETED".equalsIgnoreCase(booking.getStatus())) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "BOOKING_ALREADY_COMPLETED",
                    "Đơn đặt sân này đã được đánh dấu hoàn thành trước đó"
            );
        }

        if ("CANCELLED".equalsIgnoreCase(booking.getStatus()) || "EXPIRED".equalsIgnoreCase(booking.getStatus())) {
            throw new AppException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "BOOKING_NOT_ACTIVE",
                    "Không thể đánh dấu hoàn thành cho đơn đặt sân đã hủy hoặc đã hết hạn"
            );
        }

        Instant now = Instant.now();
        booking.setStatus("COMPLETED");
        booking.setCompletedAt(now);
        booking.setUpdatedAt(now);

        Booking saved = bookingRepository.save(booking);
        return getOwnerBookingDetail(authorizationHeader, saved.getId());
    }

    public OwnerBookingDto cancelBookingByOwner(
            String authorizationHeader,
            String bookingId,
            String reason
    ) {
        return runBookingTransaction(() ->
                cancelBookingByOwnerInternal(
                        authorizationHeader,
                        bookingId,
                        reason
                )
        );
    }

    private OwnerBookingDto cancelBookingByOwnerInternal(
            String authorizationHeader,
            String bookingId,
            String reason
    ) {
        User owner = authenticateOwner(authorizationHeader);
        Booking booking = findOwnedBookingOrThrow(owner.getId(), bookingId);

        if ("CANCELLED".equalsIgnoreCase(booking.getStatus())) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "BOOKING_ALREADY_CANCELLED",
                    "Đơn đặt sân này đã bị hủy trước đó"
            );
        }

        if ("COMPLETED".equalsIgnoreCase(booking.getStatus()) || "EXPIRED".equalsIgnoreCase(booking.getStatus())) {
            throw new AppException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "BOOKING_CANNOT_BE_CANCELLED",
                    "Không thể hủy đơn đặt sân đã hoàn thành hoặc đã hết hạn"
            );
        }

        String cancelReason = reason != null && !reason.trim().isEmpty()
                ? reason.trim().replaceAll("\\s+", " ")
                : "Chủ sân hủy đơn đặt sân";

        Instant now = Instant.now();
        booking.setStatus("CANCELLED");
        booking.setCancelledBy("OWNER");
        booking.setCancelledAt(now);
        booking.setCancelReason(cancelReason);
        booking.setHoldExpiresAt(null);

        PriceDetails priceDetails = booking.getPriceDetails();
        BigDecimal paidAmount = priceDetails != null && priceDetails.getPaidAmount() != null
                ? priceDetails.getPaidAmount()
                : BigDecimal.ZERO;

        if (paidAmount.compareTo(BigDecimal.ZERO) > 0) {
            booking.setPaymentStatus("REFUNDED");
        }
        booking.setUpdatedAt(now);
        Booking savedBooking = bookingRepository.save(booking);

        // Giải phóng toàn bộ booking_slots của đơn sang RELEASED
        List<BookingSlot> slots = bookingSlotRepository.findByBookingId(savedBooking.getId());
        if (!slots.isEmpty()) {
            for (BookingSlot slot : slots) {
                slot.setStatus("RELEASED");
                slot.setExpiresAt(null);
                slot.setUpdatedAt(now);
            }
            bookingSlotRepository.saveAll(slots);
        }

        return getOwnerBookingDetail(authorizationHeader, savedBooking.getId());
    }

    private Booking findOwnedBookingOrThrow(String ownerId, String bookingId) {
        if (bookingId == null || bookingId.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_BOOKING_ID", "Mã đơn đặt sân không hợp lệ");
        }

        Booking booking = bookingRepository.findById(bookingId.trim())
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "BOOKING_NOT_FOUND",
                        "Không tìm thấy đơn đặt sân"
                ));

        Facility facility = booking.getFacilityId() != null
                ? facilityRepository.findById(booking.getFacilityId()).orElse(null)
                : null;

        if (facility == null || !ownerId.equals(facility.getOwnerId())) {
            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "BOOKING_NOT_FOUND",
                    "Không tìm thấy đơn đặt sân thuộc cơ sở của bạn"
            );
        }

        return booking;
    }

    private boolean matchesBookingDate(Booking booking, String targetDate) {
        if (booking.getItems() == null || booking.getItems().isEmpty()) {
            return false;
        }
        for (BookingItem item : booking.getItems()) {
            if (item != null && targetDate.equals(item.getBookingDate())) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesKeyword(Booking booking, User customer, Court court, String keyword) {
        if (booking.getBookingCode() != null
                && booking.getBookingCode().toLowerCase(Locale.ROOT).contains(keyword)) {
            return true;
        }
        if (customer != null) {
            if (customer.getFullName() != null
                    && customer.getFullName().toLowerCase(Locale.ROOT).contains(keyword)) {
                return true;
            }
            if (customer.getPhone() != null
                    && customer.getPhone().toLowerCase(Locale.ROOT).contains(keyword)) {
                return true;
            }
            if (customer.getEmail() != null
                    && customer.getEmail().toLowerCase(Locale.ROOT).contains(keyword)) {
                return true;
            }
        }
        if (court != null && court.getName() != null
                && court.getName().toLowerCase(Locale.ROOT).contains(keyword)) {
            return true;
        }
        return false;
    }

    private OwnerBookingDto toDto(
            Booking booking,
            User customer,
            Facility facility,
            Court court,
            List<Payment> payments
    ) {
        List<BookingItem> items = booking.getItems() != null ? booking.getItems() : Collections.emptyList();
        String primaryBookingDate = !items.isEmpty() && items.get(0).getBookingDate() != null
                ? items.get(0).getBookingDate()
                : null;

        List<String> timeSlotRanges = new ArrayList<>(items.size());
        for (BookingItem item : items) {
            if (item != null && item.getStartAt() != null && item.getEndAt() != null) {
                timeSlotRanges.add(
                        HH_MM_FORMATTER.format(item.getStartAt()) + " - " + HH_MM_FORMATTER.format(item.getEndAt())
                );
            }
        }

        OwnerBookingDto.CustomerSummary customerSummary = customer != null
                ? OwnerBookingDto.CustomerSummary.builder()
                        .id(customer.getId())
                        .mongoId(customer.getId())
                        .fullName(customer.getFullName())
                        .email(customer.getEmail())
                        .phone(customer.getPhone())
                        .avatar(customer.getAvatar())
                        .build()
                : null;

        OwnerBookingDto.FacilitySummary facilitySummary = facility != null
                ? OwnerBookingDto.FacilitySummary.builder()
                        .id(facility.getId())
                        .mongoId(facility.getId())
                        .name(facility.getName())
                        .build()
                : null;

        OwnerBookingDto.CourtSummary courtSummary = court != null
                ? OwnerBookingDto.CourtSummary.builder()
                        .id(court.getId())
                        .mongoId(court.getId())
                        .name(court.getName())
                        .build()
                : null;

        return OwnerBookingDto.builder()
                .id(booking.getId())
                .mongoId(booking.getId())
                .bookingCode(booking.getBookingCode())
                .customerId(booking.getCustomerId())
                .customer(customerSummary)
                .facilityId(booking.getFacilityId())
                .facility(facilitySummary)
                .courtId(booking.getCourtId())
                .court(courtSummary)
                .bookingDate(primaryBookingDate)
                .items(items)
                .timeSlotRanges(timeSlotRanges)
                .totalDurationMinutes(booking.getTotalDurationMinutes())
                .priceDetails(booking.getPriceDetails())
                .paymentOption(booking.getPaymentOption())
                .status(booking.getStatus())
                .paymentStatus(booking.getPaymentStatus())
                .holdExpiresAt(booking.getHoldExpiresAt())
                .cancellationDeadline(booking.getCancellationDeadline())
                .cancelledAt(booking.getCancelledAt())
                .cancelReason(booking.getCancelReason())
                .cancelledBy(booking.getCancelledBy())
                .completedAt(booking.getCompletedAt())
                .note(booking.getNote())
                .payments(payments != null ? payments : Collections.emptyList())
                .createdAt(booking.getCreatedAt())
                .updatedAt(booking.getUpdatedAt())
                .build();
    }

    private User authenticateOwner(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "UNAUTHORIZED",
                    "Vui lòng đăng nhập để tiếp tục"
            );
        }

        String accessToken = authorizationHeader.substring(7).trim();
        String userId = jwtUtil.extractUserId(accessToken);
        if (userId == null || userId.isBlank()) {
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_ACCESS_TOKEN",
                    "Access token không hợp lệ hoặc đã hết hạn"
            );
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AppException(
                        HttpStatus.UNAUTHORIZED,
                        "USER_NOT_FOUND",
                        "Không tìm thấy thông tin tài khoản"
                ));

        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_NOT_ACTIVE",
                    "Tài khoản của bạn đã bị khóa hoặc ngừng hoạt động"
            );
        }

        List<String> roles = user.getRoles() != null ? user.getRoles() : Collections.emptyList();
        if (!roles.contains("OWNER")) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN_OWNER_ONLY",
                    "Bạn không có quyền Chủ sân (OWNER) để truy cập tài nguyên này"
            );
        }

        return user;
    }
}

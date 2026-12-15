
package com.example.backend.services;

import com.example.backend.dtos.booking.CreateCustomerBookingRequest;
import com.example.backend.dtos.booking.CreateCustomerBookingRequest.BookingItemRequest;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Booking;
import com.example.backend.models.BookingSlot;
import com.example.backend.models.Court;
import com.example.backend.models.User;
import com.example.backend.models.embedded.BookingItem;
import com.example.backend.models.embedded.PriceDetails;
import com.example.backend.repositories.CourtRepository;
import com.example.backend.security.AuthHelper;
import com.example.backend.services.PublicCourtAvailabilityService.AvailabilitySlotView;

import lombok.RequiredArgsConstructor;

import org.bson.types.ObjectId;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CustomerBookingService {

    private final AuthHelper authHelper;
    private final CourtRepository courtRepository;
    private final PublicCourtAvailabilityService availabilityService;

    // Mui gio Viet Nam
    private static final ZoneId ZONE =
            ZoneId.of("Asia/Ho_Chi_Minh");

    // Thoi gian giu cho: 1 gio
    private static final long HOLD_SECONDS = 3600;

    // Han huy don: 24 gio
    private static final long CANCEL_SECONDS = 86400;

    // Ty le dat coc: 20%
    private static final BigDecimal DEPOSIT_RATE =
            new BigDecimal("0.20");

    // Gioi han so khung gio trong mot booking
    private static final int MAX_ITEMS = 20;

    // Du lieu booking da duoc chuan bi
    // Chua luu vao Database
    public record PreparedBooking(
            Booking booking,
            List<BookingSlot> slots
    ) {}

    // Kiem tra va chuan bi booking
    public PreparedBooking prepareBooking(
            String authorizationHeader,
            CreateCustomerBookingRequest request
    ) {

        // 1. Kiem tra nguoi dung
        User customer =
                authHelper.authenticateCustomer(
                        authorizationHeader
                );

        if (customer.getRoles() == null
                || !customer.getRoles().contains("CUSTOMER")) {

            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN_CUSTOMER_ONLY",
                    "Tài khoản không có quyền đặt sân"
            );
        }

        // 2. Kiem tra request
        validateRequest(request);

        // 3. Kiem tra thong tin san
        Court court = courtRepository
                .findById(request.courtId())
                .filter(c ->
                        "AVAILABLE".equals(c.getStatus())
                )
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "COURT_NOT_FOUND",
                        "Không tìm thấy sân thể thao"
                ));

        // 4. Lay ngay dat san
        LocalDate bookingDate = parseDate(
                request.items().get(0).bookingDate()
        );

        // Moi booking chi dat cac slot trong cung mot ngay
        for (BookingItemRequest item : request.items()) {

            LocalDate itemDate =
                    parseDate(item.bookingDate());

            if (!bookingDate.equals(itemDate)) {
                throw invalidRequest(
                        "Các khung giờ phải thuộc cùng một ngày"
                );
            }
        }

        // 5. Kiem tra lich san va gia moi nhat
        var availability =
                availabilityService.getAvailability(
                        request.courtId(),
                        bookingDate.toString()
                );

        List<AvailabilitySlotView> availableSlots =
                availability.slots();

        // Danh sach cac khung gio duoc chon
        List<AvailabilitySlotView> selectedSlots =
                new ArrayList<>();

        Set<Instant> selectedStarts =
                new HashSet<>();

        // 6. Doi chieu tung slot voi Backend
        for (BookingItemRequest item : request.items()) {

            Instant startAt = parseDateTime(
                    item.startAt()
            );

            Instant endAt = parseDateTime(
                    item.endAt()
            );

            if (!startAt.isBefore(endAt)) {

                throw invalidRequest(
                        "Giờ bắt đầu phải nhỏ hơn giờ kết thúc"
                );
            }

            // Khong chap nhan slot trung lap
            if (!selectedStarts.add(startAt)) {

                throw invalidRequest(
                        "Danh sách khung giờ bị trùng lặp"
                );
            }

            // Phai khop chinh xac voi khung gio he thong
            AvailabilitySlotView matchedSlot =
                    availableSlots.stream()
                            .filter(slot ->
                                    parseDateTime(slot.startAt())
                                            .equals(startAt)
                                    &&
                                    parseDateTime(slot.endAt())
                                            .equals(endAt)
                            )
                            .findFirst()
                            .orElseThrow(() ->
                                    invalidRequest(
                                            "Khung giờ không đúng với lịch hoạt động của sân"
                                    )
                            );

            // Chi cho phep dat slot AVAILABLE
            if (!"AVAILABLE".equals(
                    matchedSlot.availabilityStatus()
            )) {

                throw new AppException(
                        HttpStatus.CONFLICT,
                        "SLOT_UNAVAILABLE",
                        "Khung giờ "
                                + matchedSlot.slotLabel()
                                + " không còn khả dụng"
                );
            }

            // Gia phai hop le
            if (matchedSlot.price() == null
                    || matchedSlot.price().signum() <= 0) {

                throw new AppException(
                        HttpStatus.CONFLICT,
                        "PRICE_NOT_AVAILABLE",
                        "Khung giờ chưa có giá thuê hợp lệ"
                );
            }

            selectedSlots.add(matchedSlot);
        }

        // 7. Sap xep cac khung gio theo gio bat dau
        selectedSlots.sort(
                Comparator.comparing(
                        slot -> parseDateTime(slot.startAt())
                )
        );

        // Kiem tra khung gio da bat dau
        Instant now = Instant.now();

        for (AvailabilitySlotView slot : selectedSlots) {

            if (!parseDateTime(slot.startAt()).isAfter(now)) {

                throw new AppException(
                        HttpStatus.CONFLICT,
                        "SLOT_UNAVAILABLE",
                        "Khung giờ đã bắt đầu hoặc đã qua"
                );
            }
        }

        // 8. Tao ID va ma booking
        String bookingId =
                new ObjectId().toHexString();

        String bookingCode =
                generateBookingCode(bookingId, now);

        Instant holdExpiresAt =
                now.plusSeconds(HOLD_SECONDS);

        Instant cancellationDeadline =
                now.plusSeconds(CANCEL_SECONDS);

        List<BookingItem> bookingItems =
                new ArrayList<>();

        List<BookingSlot> bookingSlots =
                new ArrayList<>();

        BigDecimal totalAmount = BigDecimal.ZERO;

        int totalDurationMinutes = 0;

        // 9. Tao du lieu tung khung gio
        for (AvailabilitySlotView slot : selectedSlots) {

            Instant startAt =
                    parseDateTime(slot.startAt());

            Instant endAt =
                    parseDateTime(slot.endAt());

            int durationMinutes = Math.toIntExact(
                    Duration.between(startAt, endAt)
                            .toMinutes()
            );

            // Su dung gia that tu Backend
            BigDecimal price = slot.price();

            BookingItem bookingItem =
                    BookingItem.builder()
                            .bookingDate(
                                    bookingDate.toString()
                            )
                            .startAt(startAt)
                            .endAt(endAt)
                            .durationMinutes(durationMinutes)
                            .unitPrice(price)
                            .amount(price)
                            .build();

            bookingItems.add(bookingItem);

            // Tao booking slot o trang thai HOLD
            BookingSlot bookingSlot =
                    BookingSlot.builder()
                            .id(new ObjectId().toHexString())
                            .courtId(court.getId())
                            .bookingId(bookingId)
                            .slotDate(bookingDate.toString())
                            .startAt(startAt)
                            .endAt(endAt)
                            .status("HOLD")
                            .expiresAt(holdExpiresAt)
                            .createdAt(now)
                            .updatedAt(now)
                            .build();

            bookingSlots.add(bookingSlot);

            totalAmount = totalAmount.add(price);

            totalDurationMinutes += durationMinutes;
        }

        // 10. Tinh tien coc 20%
        BigDecimal depositRequired =
                totalAmount.multiply(DEPOSIT_RATE)
                        .setScale(0, RoundingMode.HALF_UP);

        // 11. Tao thong tin gia
        PriceDetails priceDetails =
                PriceDetails.builder()
                        .originalAmount(totalAmount)
                        .depositRequired(depositRequired)
                        .paidAmount(BigDecimal.ZERO)
                        .remainingAmount(totalAmount)
                        .currency("VND")
                        .build();

        // 12. Tao booking cha
        String initialPaymentOption =
        normalizePaymentOption(request.paymentOption());
        Booking booking =
                Booking.builder()
                        .id(bookingId)
                        .bookingCode(bookingCode)
                        .customerId(customer.getId())
                        .facilityId(court.getFacilityId())
                        .courtId(court.getId())
                        .items(bookingItems)
                        .totalDurationMinutes(
                                totalDurationMinutes
                        )
                        .priceDetails(priceDetails)
                        .paymentOption(initialPaymentOption)
                        .initialPaymentOption(initialPaymentOption)
                        
                        .status("PENDING_PAYMENT")
                        .paymentStatus("UNPAID")
                        .holdExpiresAt(holdExpiresAt)
                        .cancellationDeadline(
                                cancellationDeadline
                        )
                        .note(
                                request.note() == null
                                        ? ""
                                        : request.note().trim()
                        )
                        .createdAt(now)
                        .updatedAt(now)
                        .build();

        // Chi tra ve du lieu chuan bi
        // Chua ghi vao MongoDB
        return new PreparedBooking(
                booking,
                bookingSlots
        );
    }

    // Kiem tra du lieu request
    private void validateRequest(
            CreateCustomerBookingRequest request
    ) {

        if (request == null) {
            throw invalidRequest(
                    "Dữ liệu đặt sân không được để trống"
            );
        }

        if (request.courtId() == null
                || !ObjectId.isValid(request.courtId())) {

            throw invalidRequest(
                    "ID sân thể thao không hợp lệ"
            );
        }

        if (request.items() == null
                || request.items().isEmpty()) {

            throw invalidRequest(
                    "Vui lòng chọn ít nhất một khung giờ"
            );
        }

        if (request.items().size() > MAX_ITEMS) {

            throw invalidRequest(
                    "Mỗi đơn chỉ được đặt tối đa 20 khung giờ"
            );
        }

        for (BookingItemRequest item : request.items()) {

            if (item == null
                    || item.bookingDate() == null
                    || item.startAt() == null
                    || item.endAt() == null) {

                throw invalidRequest(
                        "Thông tin khung giờ không đầy đủ"
                );
            }
        }

        if (request.note() != null
                && request.note().trim().length() > 500) {

            throw invalidRequest(
                    "Ghi chú không được vượt quá 500 ký tự"
            );
        }

        normalizePaymentOption(request.paymentOption());
    }

    // Kiem tra ngay
    private LocalDate parseDate(String value) {

        if (value == null
                || !value.matches("\\d{4}-\\d{2}-\\d{2}")) {

            throw invalidRequest(
                    "Ngày phải có định dạng yyyy-MM-dd"
            );
        }

        try {

            return LocalDate.parse(value);

        } catch (DateTimeParseException ex) {

            throw invalidRequest(
                    "Ngày đặt sân không hợp lệ"
            );
        }
    }

    // Chuyen thoi gian ISO sang Instant UTC
    private Instant parseDateTime(String value) {

        if (value == null || value.isBlank()) {

            throw invalidRequest(
                    "Thời gian đặt sân không hợp lệ"
            );
        }

        try {

            return OffsetDateTime.parse(value)
                    .toInstant();

        } catch (DateTimeParseException ex) {

            throw invalidRequest(
                    "Thời gian phải đúng định dạng ISO 8601 và có múi giờ"
            );
        }
    }

    // Chuan hoa lua chon thanh toan
    private String normalizePaymentOption(String value) {

        // Mac dinh tam thoi theo Model hien tai
        if (value == null || value.isBlank()) {
            return "DEPOSIT_20_PERCENT";
        }

        if (!"DEPOSIT_20_PERCENT".equals(value)
                && !"FULL_PAYMENT".equals(value)) {

            throw invalidRequest(
                    "Phương thức thanh toán không hợp lệ"
            );
        }

        return value;
    }

    // Sinh ma booking
    private String generateBookingCode(
            String bookingId,
            Instant now
    ) {

        String date = now.atZone(ZONE)
                .format(
                        DateTimeFormatter.BASIC_ISO_DATE
                );

        // Bo offset mui gio neu co
        date = date.substring(0, 8);

        return "SB-"
                + date
                + "-"
                + bookingId.toUpperCase(Locale.ROOT);
    }

    // Loi du lieu dau vao
    private AppException invalidRequest(String message) {

        return new AppException(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR",
                message
        );
    }
}

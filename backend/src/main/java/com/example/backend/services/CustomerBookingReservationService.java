package com.example.backend.services;

import org.springframework.data.domain.Sort;
import java.util.Map;
import java.util.regex.Pattern;
import com.example.backend.dtos.booking.CreateCustomerBookingRequest;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Booking;
import com.example.backend.models.BookingSlot;
import com.example.backend.models.User;
import com.example.backend.models.embedded.BookingItem;
import com.example.backend.models.embedded.PriceDetails;
import com.example.backend.security.AuthHelper;
import org.bson.types.ObjectId;
import com.mongodb.MongoException;
import lombok.RequiredArgsConstructor;

import org.bson.Document;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CustomerBookingReservationService {

    private final AuthHelper authHelper;
    private final CustomerBookingService customerBookingService;
    private final MongoDatabaseFactory mongoDatabaseFactory;
    private final MongoTemplate mongoTemplate;

    private static final ZoneId ZONE =
            ZoneId.of("Asia/Ho_Chi_Minh");

    private static final BigDecimal DEPOSIT_RATE =
            new BigDecimal("0.20");

    // DTO thong tin gia tra ve Frontend
    public record BookingPriceView(
            BigDecimal originalAmount,
            BigDecimal totalAmount,
            BigDecimal depositRequired,
            BigDecimal paidAmount,
            BigDecimal remainingAmount,
            String currency
    ) {}

    // DTO ket qua kiem tra dieu kien thanh toan lan dau
    public record PaymentEligibility(
            boolean eligible,
            String ineligibleCode,
            String ineligibleReason
    ) {}

    // DTO ket qua tao booking
    public record BookingView(
            String bookingId,
            String bookingCode,
            String courtId,
            List<BookingItem> items,
            Integer totalDurationMinutes,
            BookingPriceView priceDetails,
            String paymentOption,
            String status,
            String paymentStatus,
            Instant holdExpiresAt,
            Instant cancellationDeadline,
            boolean paymentEligible,
            String paymentIneligibleReason,
            String paymentIneligibleCode,
            Instant serverTime
    ) {}

    public record CreationResult(
            BookingView booking,
            boolean replayed
    ) {}


// Du lieu hien thi trong lich su dat san
public record BookingHistoryItem(
        String bookingId,
        String bookingCode,
        String courtId,
        String facilityId,
        List<BookingItem> items,
        Integer totalDurationMinutes,
        BookingPriceView priceDetails,
        String paymentOption,
        String status,
        String paymentStatus,
        Instant holdExpiresAt,
        Instant cancellationDeadline,
        Instant createdAt
) {}

public record BookingHistoryPage(
        List<BookingHistoryItem> data,
        Map<String, Object> meta
) {}

// Lay danh sach don dat san cua khach hang
public BookingHistoryPage getMyBookings(
        String authorizationHeader,
        String status,
        String keyword,
        int page,
        int size,
        String sort
) {
    User customer =
            authHelper.authenticateCustomer(authorizationHeader);

    if (customer.getRoles() == null
            || !customer.getRoles().contains("CUSTOMER")) {
        throw new AppException(
                HttpStatus.FORBIDDEN,
                "FORBIDDEN_CUSTOMER_ONLY",
                "Tài khoản không có quyền xem lịch sử đặt sân"
        );
    }

    // Kiem tra phan trang
    if (page < 0 || size < 1 || size > 100) {
        throw new AppException(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR",
                "Thông tin phân trang không hợp lệ"
        );
    }

    // Chi lay don cua khach hang dang dang nhap
    Criteria criteria = Criteria.where("customerId")
            .is(customer.getId());

    // Loc theo trang thai
    if (status != null && !status.isBlank()
            && !"ALL".equals(status)) {

        if ("HOLD".equals(status)) {
            status = "PENDING_PAYMENT";
        }

        if (!Set.of(
                "PENDING_PAYMENT",
                "CONFIRMED",
                "COMPLETED",
                "CANCELLED",
                "EXPIRED"
        ).contains(status)) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Trạng thái đơn đặt sân không hợp lệ"
            );
        }

        criteria.and("status").is(status);
    }

    // Tim kiem theo ma booking
    if (keyword != null && !keyword.isBlank()) {
        if (keyword.length() > 100) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Từ khóa tìm kiếm quá dài"
            );
        }

        criteria.and("bookingCode").regex(
                Pattern.compile(
                        Pattern.quote(keyword.trim()),
                        Pattern.CASE_INSENSITIVE
                )
        );
    }

    // Kiem tra sap xep
    Sort.Direction direction;

    if ("createdAt,asc".equals(sort)) {
        direction = Sort.Direction.ASC;
    } else if ("createdAt,desc".equals(sort)) {
        direction = Sort.Direction.DESC;
    } else {
        throw new AppException(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR",
                "Kiểu sắp xếp không hợp lệ"
        );
    }

    Query query = new Query(criteria);

    // Dem tong so don truoc khi phan trang
    long totalElements =
            mongoTemplate.count(query, Booking.class);

    query.with(Sort.by(direction, "createdAt", "_id"));
    query.skip((long) page * size);
    query.limit(size);

    List<Booking> bookings =
            mongoTemplate.find(query, Booking.class);

    Instant now = Instant.now();

    List<BookingHistoryItem> data = bookings.stream()
            .map(booking -> new BookingHistoryItem(
                    booking.getId(),
                    booking.getBookingCode(),
                    booking.getCourtId(),
                    booking.getFacilityId(),
                    booking.getItems(),
                    booking.getTotalDurationMinutes(),
                    toView(booking, now).priceDetails(),
                    booking.getPaymentOption(),
                    booking.getStatus(),
                    booking.getPaymentStatus(),
                    booking.getHoldExpiresAt(),
                    booking.getCancellationDeadline(),
                    booking.getCreatedAt()
            ))
            .toList();

    long totalPages =
            (totalElements + size - 1) / size;

    Map<String, Object> meta = Map.of(
            "page", page,
            "size", size,
            "totalElements", totalElements,
            "totalPages", totalPages,
            "hasNext", (long) page + 1 < totalPages
    );

    return new BookingHistoryPage(data, meta);
}


    // Lay chi tiet booking cua khach hang dang dang nhap
    public BookingView getMyBooking(
            String authorizationHeader,
            String bookingId
    ) {
        return getMyBooking(
                authorizationHeader,
                bookingId,
                Instant.now()
        );
    }

    BookingView getMyBooking(
            String authorizationHeader,
            String bookingId,
            Instant now
    ) {
        User customer =
                authHelper.authenticateCustomer(authorizationHeader);

        if (customer.getRoles() == null
                || !customer.getRoles().contains("CUSTOMER")) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN_CUSTOMER_ONLY",
                    "Tài khoản không có quyền xem đơn đặt sân"
            );
        }

        if (bookingId == null || !ObjectId.isValid(bookingId)) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "ID đơn đặt sân không hợp lệ"
            );
        }

        Booking booking = mongoTemplate.findById(
                bookingId,
                Booking.class
        );

        // Chi cho phep xem booking cua chinh minh
        if (booking == null
                || !Objects.equals(
                        booking.getCustomerId(),
                        customer.getId()
                )) {
            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "BOOKING_NOT_FOUND",
                    "Không tìm thấy đơn đặt sân"
            );
        }

        Instant effectiveNow = now != null ? now : Instant.now();
        return toView(booking, effectiveNow);
    }
    // Tao booking va giu cho
    public CreationResult createBooking(
            String authorizationHeader,
            String idempotencyKey,
            CreateCustomerBookingRequest request
    ) {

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

        validateIdempotencyKey(idempotencyKey);

        // Cung tai khoan va key se tao cung booking ID
        String bookingId = generateBookingId(
                customer.getId(),
                idempotencyKey
        );

        // Kiem tra request da duoc xu ly hay chua
        Booking existing = mongoTemplate.findById(
                bookingId,
                Booking.class
        );

        if (existing != null) {
            return replayBooking(
                    existing,
                    customer.getId(),
                    request
            );
        }

        // Khong ghi du lieu neu Database chua san sang
        verifyDatabaseRequirements();

        // Su dung transaction rieng cho nghiep vu booking
        TransactionTemplate transactionTemplate =
                new TransactionTemplate(
                        new MongoTransactionManager(
                                mongoDatabaseFactory
                        )
                );

        // Thu lai toi da 3 lan khi co xung dot transaction
        for (int attempt = 1; attempt <= 3; attempt++) {

            try {

                return transactionTemplate.execute(
                        transaction -> {

                            // Kiem tra lai idempotency trong transaction
                            Booking previous =
                                    mongoTemplate.findById(
                                            bookingId,
                                            Booking.class
                                    );

                            if (previous != null) {

                                return replayBooking(
                                        previous,
                                        customer.getId(),
                                        request
                                );
                            }

                            // Kiem tra lai lich san va tinh gia
                            var prepared =
                                    customerBookingService
                                            .prepareBooking(
                                                    authorizationHeader,
                                                    request
                                            );

                            Booking booking = prepared.booking();

                            List<BookingSlot> slots =
                                    prepared.slots();

                            // Gan ID co dinh theo idempotency key
                            booking.setId(bookingId);

                            booking.setBookingCode(
                                    generateBookingCode(
                                            bookingId,
                                            booking.getCreatedAt()
                                    )
                            );

                            Instant now = Instant.now();

                            // Kiem tra lai tung khung gio
                            for (BookingSlot slot : slots) {

                                if (!slot.getStartAt().isAfter(now)) {
                                    throw slotUnavailable();
                                }

                                slot.setBookingId(bookingId);

                                // Giai phong HOLD da het han
                                releaseExpiredHold(slot, now);
                            }

                            // Luu booking cha
                            mongoTemplate.insert(booking);

                            // Luu toan bo booking slot
                            // Duplicate index se rollback transaction
                            mongoTemplate.insert(
                                    slots,
                                    BookingSlot.class
                            );

                            return new CreationResult(
                                    toView(booking),
                                    false
                            );
                        }
                );

            } catch (DuplicateKeyException ex) {

                // Kiem tra request trung idempotency key
                Booking previous = mongoTemplate.findById(
                        bookingId,
                        Booking.class
                );

                if (previous != null) {

                    return replayBooking(
                            previous,
                            customer.getId(),
                            request
                    );
                }

                throw slotUnavailable();

            } catch (RuntimeException ex) {

                // Loi nghiep vu giu nguyen ma loi
                if (ex instanceof AppException) {
                    throw ex;
                }

                MongoException mongoError =
                        findMongoException(ex);

                // Ket qua commit chua xac dinh
                if (mongoError != null
                        && mongoError.hasErrorLabel(
                                "UnknownTransactionCommitResult"
                        )) {

                    Booking previous =
                            mongoTemplate.findById(
                                    bookingId,
                                    Booking.class
                            );

                    if (previous != null) {

                        return replayBooking(
                                previous,
                                customer.getId(),
                                request
                        );
                    }

                    throw transactionUnavailable();
                }

                // Transaction bi xung dot, thu lai
                if (mongoError != null
                        && mongoError.hasErrorLabel(
                                "TransientTransactionError"
                        )) {

                    if (attempt < 3) {
                        continue;
                    }

                    throw transactionUnavailable();
                }

                throw ex;
            }
        }

        throw transactionUnavailable();
    }

    // Giai phong HOLD het han cua slot dang duoc dat
    private void releaseExpiredHold(
            BookingSlot slot,
            Instant now
    ) {

        Query query = Query.query(
                Criteria.where("courtId")
                        .is(slot.getCourtId())
                        .and("slotDate")
                        .is(slot.getSlotDate())
                        .and("startAt")
                        .is(slot.getStartAt())
                        .and("status")
                        .is("HOLD")
                        .and("expiresAt")
                        .ne(null)
                        .lte(now)
        );

        Update update = new Update()
                .set("status", "RELEASED")
                .set("updatedAt", now);

        mongoTemplate.updateMulti(
                query,
                update,
                BookingSlot.class
        );
    }

    // Kiem tra Database co ho tro transaction va unique index
    private void verifyDatabaseRequirements() {

        Document hello = mongoTemplate.executeCommand(
                new Document("hello", 1)
        );

        boolean supportsTransactions =
                hello.getString("setName") != null
                || "isdbgrid".equals(hello.getString("msg"));

        if (!supportsTransactions) {

            throw new AppException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "TRANSACTION_NOT_AVAILABLE",
                    "Database chưa hỗ trợ transaction để tạo đơn an toàn"
            );
        }

        boolean validIndex = false;

        Document expectedKey = new Document("courtId", 1)
                .append("slotDate", 1)
                .append("startAt", 1);

        for (Document index : mongoTemplate
                .getCollection("booking_slots")
                .listIndexes()) {

            if (!Boolean.TRUE.equals(index.get("unique"))) {
                continue;
            }

            if (!expectedKey.equals(index.get("key"))) {
                continue;
            }

            Document partialFilter =
                    index.get(
                            "partialFilterExpression",
                            Document.class
                    );

            if (partialFilter == null
                    || partialFilter.size() != 1) {
                continue;
            }

            Document statusFilter =
                    partialFilter.get(
                            "status",
                            Document.class
                    );

            if (statusFilter == null
                    || statusFilter.size() != 1) {
                continue;
            }

            Object values = statusFilter.get("$in");

            if (values instanceof List<?> statuses
                    && new HashSet<>(statuses).equals(
                            Set.of("HOLD", "BOOKED")
                    )) {

                validIndex = true;
                break;
            }
        }

        if (!validIndex) {

            throw new AppException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "BOOKING_INDEX_NOT_AVAILABLE",
                    "Database chưa có index chống đặt trùng khung giờ"
            );
        }
    }

    // Kiem tra idempotency key
    private void validateIdempotencyKey(String key) {

        if (key == null
                || !key.matches("[A-Za-z0-9._:-]{1,128}")) {

            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key không hợp lệ hoặc chưa được cung cấp"
            );
        }
    }

    // Tao booking ID co dinh tu user ID va key
    private String generateBookingId(
            String customerId,
            String key
    ) {

        try {

            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    (customerId + ":" + key)
                            .getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of()
                    .formatHex(hash)
                    .substring(0, 24);

        } catch (NoSuchAlgorithmException ex) {

            throw new IllegalStateException(ex);
        }
    }

    // Tao ma booking
    private String generateBookingCode(
            String bookingId,
            Instant now
    ) {

        String date = now.atZone(ZONE)
                .toLocalDate()
                .format(DateTimeFormatter.BASIC_ISO_DATE);

        return "SB-"
                + date
                + "-"
                + bookingId.toUpperCase(Locale.ROOT);
    }

    // Tra ve booking cu khi request duoc gui lai
    private CreationResult replayBooking(
            Booking booking,
            String customerId,
            CreateCustomerBookingRequest request
    ) {

        if (!Objects.equals(
                booking.getCustomerId(),
                customerId
        ) || !sameRequest(booking, request)) {

            throw new AppException(
                    HttpStatus.CONFLICT,
                    "IDEMPOTENCY_KEY_CONFLICT",
                    "Idempotency-Key đã được sử dụng cho yêu cầu khác"
            );
        }

        return new CreationResult(
                toView(booking),
                true
        );
    }

    // Kiem tra request co trung voi booking da tao khong
    private boolean sameRequest(
            Booking booking,
            CreateCustomerBookingRequest request
    ) {

        if (request == null
                || request.items() == null
                || booking.getItems() == null
                || !Objects.equals(
                        booking.getCourtId(),
                        request.courtId()
                )) {

            return false;
        }

        String note = request.note() == null
                ? ""
                : request.note().trim();

        String savedNote = booking.getNote() == null
                ? ""
                : booking.getNote().trim();

        if (!Objects.equals(note, savedNote)) {
            return false;
        }

        String paymentOption =
                request.paymentOption() == null
                        || request.paymentOption().isBlank()
                ? "DEPOSIT_20_PERCENT"
                : request.paymentOption();

        String savedPaymentOption = booking.getInitialPaymentOption();

        // Ho tro booking cu chua co initialPaymentOption
        if (savedPaymentOption == null || savedPaymentOption.isBlank()) {

        if ("PENDING_PAYMENT".equals(booking.getStatus())
                && "UNPAID".equals(booking.getPaymentStatus())) {

                savedPaymentOption = booking.getPaymentOption();

        } else {
                return false;
        }
        }

        // Kiem tra hinh thuc thanh toan ban dau
        if (!Objects.equals(savedPaymentOption, paymentOption)) {
        return false;
        }

        try {

            List<String> requestedSlots =
                    request.items().stream()
                            .map(item ->
                                    item.bookingDate()
                                    + "|"
                                    + OffsetDateTime.parse(
                                            item.startAt()
                                    ).toInstant()
                                    + "|"
                                    + OffsetDateTime.parse(
                                            item.endAt()
                                    ).toInstant()
                            )
                            .sorted()
                            .toList();

            List<String> savedSlots =
                    booking.getItems().stream()
                            .map(item ->
                                    item.getBookingDate()
                                    + "|"
                                    + item.getStartAt()
                                    + "|"
                                    + item.getEndAt()
                            )
                            .sorted()
                            .toList();

            return savedSlots.equals(requestedSlots);

        } catch (RuntimeException ex) {

            return false;
        }
    }

    // Kiem tra dieu kien bat dau thanh toan lan dau theo du lieu booking va gio he thong
    public PaymentEligibility evaluatePaymentEligibility(
            Booking booking,
            Instant now
    ) {
        Instant current = now != null ? now : Instant.now();

        String status = booking.getStatus();
        if ("CONFIRMED".equals(status)) {
            return ineligible(
                    "BOOKING_ALREADY_CONFIRMED",
                    "Đơn đặt sân đã được xác nhận, không thể bắt đầu thanh toán lại."
            );
        }
        if ("CANCELLED".equals(status)) {
            return ineligible(
                    "BOOKING_CANCELLED",
                    "Đơn đặt sân đã bị hủy."
            );
        }
        if ("EXPIRED".equals(status)) {
            return ineligible(
                    "BOOKING_EXPIRED",
                    "Đơn đặt sân đã hết hạn giữ chỗ."
            );
        }
        if ("COMPLETED".equals(status)) {
            return ineligible(
                    "BOOKING_COMPLETED",
                    "Đơn đặt sân đã hoàn thành."
            );
        }
        if (!"PENDING_PAYMENT".equals(status)) {
            return ineligible(
                    "BOOKING_STATUS_NOT_ELIGIBLE",
                    "Trạng thái đơn đặt sân không hợp lệ để thanh toán."
            );
        }

        if (!"UNPAID".equals(booking.getPaymentStatus())) {
            return ineligible(
                    "PAYMENT_STATUS_NOT_ELIGIBLE",
                    "Trạng thái thanh toán của đơn không cho phép bắt đầu thanh toán lần đầu."
            );
        }

        if (booking.getHoldExpiresAt() == null) {
            return ineligible(
                    "HOLD_EXPIRY_MISSING",
                    "Đơn đặt sân không có thông tin thời hạn giữ chỗ."
            );
        }

        if (!booking.getHoldExpiresAt().isAfter(current)) {
            return ineligible(
                    "HOLD_EXPIRED",
                    "Thời hạn giữ chỗ đã hết."
            );
        }

        List<BookingItem> items = booking.getItems();
        if (items == null || items.isEmpty()) {
            return ineligible(
                    "INVALID_BOOKING_ITEMS",
                    "Đơn đặt sân không có khung giờ hợp lệ."
            );
        }

        BigDecimal itemsTotalAmount = BigDecimal.ZERO;
        int itemsTotalDuration = 0;

        for (BookingItem item : items) {
            if (!isValidBookingItem(item)) {
                return ineligible(
                        "INVALID_BOOKING_ITEMS",
                        "Danh sách khung giờ của đơn đặt sân không hợp lệ."
                );
            }
            itemsTotalAmount = itemsTotalAmount.add(item.getAmount());
            itemsTotalDuration += item.getDurationMinutes();
        }

        if (hasOverlappingOrDuplicateItems(items)) {
            return ineligible(
                    "INVALID_BOOKING_ITEMS",
                    "Danh sách khung giờ bị trùng lặp hoặc chồng lấn."
            );
        }

        if (booking.getTotalDurationMinutes() == null
                || booking.getTotalDurationMinutes() != itemsTotalDuration) {
            return ineligible(
                    "INVALID_BOOKING_ITEMS",
                    "Tổng thời lượng đơn đặt sân không khớp với danh sách khung giờ."
            );
        }

        for (BookingItem item : items) {
            if (!item.getStartAt().isAfter(current)) {
                return ineligible(
                        "SLOT_ALREADY_STARTED",
                        "Một hoặc nhiều khung giờ đã bắt đầu hoặc đã qua."
                );
            }
        }

        PriceDetails price = booking.getPriceDetails();
        if (price == null) {
            return ineligible(
                    "INVALID_PRICE_DETAILS",
                    "Đơn đặt sân thiếu thông tin chi tiết giá."
            );
        }

        if (!"VND".equals(price.getCurrency())) {
            return ineligible(
                    "INVALID_CURRENCY",
                    "Đơn vị tiền tệ của đơn đặt sân không hợp lệ."
            );
        }

        BigDecimal totalAmount = price.getOriginalAmount();
        if (totalAmount == null || totalAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return ineligible(
                    "INVALID_TOTAL_AMOUNT",
                    "Tổng tiền của đơn đặt sân phải lớn hơn 0."
            );
        }

        if (itemsTotalAmount.compareTo(totalAmount) != 0) {
            return ineligible(
                    "INCONSISTENT_BOOKING_AMOUNT",
                    "Tổng tiền đơn đặt sân không khớp với tổng giá các khung giờ."
            );
        }

        BigDecimal expectedDeposit = totalAmount
                .multiply(DEPOSIT_RATE)
                .setScale(0, RoundingMode.HALF_UP);
        BigDecimal depositRequired = price.getDepositRequired();
        if (depositRequired == null
                || depositRequired.compareTo(BigDecimal.ZERO) <= 0
                || depositRequired.compareTo(expectedDeposit) != 0) {
            return ineligible(
                    "INVALID_DEPOSIT_AMOUNT",
                    "Số tiền đặt cọc không hợp lệ."
            );
        }

        BigDecimal paidAmount = price.getPaidAmount();
        BigDecimal remainingAmount = price.getRemainingAmount();
        if (paidAmount == null
                || paidAmount.compareTo(BigDecimal.ZERO) != 0
                || remainingAmount == null
                || remainingAmount.compareTo(totalAmount) != 0) {
            return ineligible(
                    "INCONSISTENT_PAYMENT_AMOUNTS",
                    "Số tiền đã thanh toán và số tiền còn lại không nhất quán."
            );
        }

        return new PaymentEligibility(true, null, null);
    }

    private boolean isValidBookingItem(BookingItem item) {
        if (item == null
                || item.getBookingDate() == null
                || !item.getBookingDate().matches("\\d{4}-\\d{2}-\\d{2}")
                || item.getStartAt() == null
                || item.getEndAt() == null
                || !item.getStartAt().isBefore(item.getEndAt())) {
            return false;
        }

        LocalDate bookingDate;
        try {
            bookingDate = LocalDate.parse(item.getBookingDate());
        } catch (DateTimeParseException ex) {
            return false;
        }

        LocalDate slotDateInZone = item.getStartAt().atZone(ZONE).toLocalDate();
        if (!bookingDate.equals(slotDateInZone)) {
            return false;
        }

        if (item.getDurationMinutes() == null || item.getDurationMinutes() <= 0) {
            return false;
        }

        Duration actualDuration = Duration.between(item.getStartAt(), item.getEndAt());
        if (!Duration.ofMinutes(item.getDurationMinutes()).equals(actualDuration)) {
            return false;
        }

        if (item.getUnitPrice() == null
                || item.getUnitPrice().compareTo(BigDecimal.ZERO) <= 0
                || item.getAmount() == null
                || item.getAmount().compareTo(BigDecimal.ZERO) <= 0
                || item.getAmount().compareTo(item.getUnitPrice()) != 0) {
            return false;
        }

        return true;
    }

    private boolean hasOverlappingOrDuplicateItems(List<BookingItem> items) {
        if (items.size() <= 1) {
            return false;
        }
        List<BookingItem> sorted = new ArrayList<>(items);
        sorted.sort(Comparator.comparing(BookingItem::getStartAt)
                .thenComparing(BookingItem::getEndAt));

        for (int i = 1; i < sorted.size(); i++) {
            BookingItem previous = sorted.get(i - 1);
            BookingItem current = sorted.get(i);
            if (current.getStartAt().isBefore(previous.getEndAt())) {
                return true;
            }
        }
        return false;
    }

    private PaymentEligibility ineligible(String code, String reason) {
        return new PaymentEligibility(false, code, reason);
    }

    // Chuyen Model thanh DTO tra ve
    private BookingView toView(Booking booking) {
        return toView(booking, Instant.now());
    }

    private BookingView toView(Booking booking, Instant serverTime) {
        Instant effectiveNow = serverTime != null ? serverTime : Instant.now();
        PriceDetails price = booking.getPriceDetails();

        BookingPriceView priceView = price == null
                ? null
                : new BookingPriceView(
                        price.getOriginalAmount(),
                        price.getOriginalAmount(),
                        price.getDepositRequired(),
                        price.getPaidAmount(),
                        price.getRemainingAmount(),
                        price.getCurrency()
                );

        PaymentEligibility eligibility =
                evaluatePaymentEligibility(booking, effectiveNow);

        return new BookingView(
                booking.getId(),
                booking.getBookingCode(),
                booking.getCourtId(),
                booking.getItems(),
                booking.getTotalDurationMinutes(),
                priceView,
                booking.getPaymentOption(),
                booking.getStatus(),
                booking.getPaymentStatus(),
                booking.getHoldExpiresAt(),
                booking.getCancellationDeadline(),
                eligibility.eligible(),
                eligibility.ineligibleReason(),
                eligibility.ineligibleCode(),
                effectiveNow
        );
    }

    // Tim loi MongoDB ben trong exception
    private MongoException findMongoException(
            Throwable error
    ) {

        Throwable current = error;

        while (current != null) {

            if (current instanceof MongoException mongoError) {
                return mongoError;
            }

            current = current.getCause();
        }

        return null;
    }

    private AppException slotUnavailable() {

        return new AppException(
                HttpStatus.CONFLICT,
                "SLOT_UNAVAILABLE",
                "Một hoặc nhiều khung giờ không còn khả dụng"
        );
    }

    private AppException transactionUnavailable() {

        return new AppException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "BOOKING_TRANSACTION_UNAVAILABLE",
                "Chưa thể xác nhận kết quả đặt sân. Vui lòng thử lại với cùng Idempotency-Key"
        );
    }
}

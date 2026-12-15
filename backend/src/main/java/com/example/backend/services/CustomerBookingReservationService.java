
package com.example.backend.services;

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
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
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

    // DTO thong tin gia tra ve Frontend
    public record BookingPriceView(
            BigDecimal originalAmount,
            BigDecimal totalAmount,
            BigDecimal depositRequired,
            BigDecimal paidAmount,
            BigDecimal remainingAmount,
            String currency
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
            Instant cancellationDeadline
    ) {}

    public record CreationResult(
            BookingView booking,
            boolean replayed
    ) {}
    // Lay chi tiet booking cua khach hang dang dang nhap
    public BookingView getMyBooking(
            String authorizationHeader,
            String bookingId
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

        return toView(booking);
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

        if (!Objects.equals(
                booking.getPaymentOption(),
                paymentOption
        )) {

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

    // Chuyen Model thanh DTO tra ve
    private BookingView toView(Booking booking) {

        PriceDetails price = booking.getPriceDetails();

        BookingPriceView priceView =
                new BookingPriceView(
                        price.getOriginalAmount(),
                        price.getOriginalAmount(),
                        price.getDepositRequired(),
                        price.getPaidAmount(),
                        price.getRemainingAmount(),
                        price.getCurrency()
                );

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
                booking.getCancellationDeadline()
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

package com.example.backend.services;

import com.example.backend.dtos.payment.CreateCustomerPaymentRequest;
import com.example.backend.dtos.payment.CustomerPaymentResponse;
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
import com.example.backend.services.CustomerPaymentService.PreparedPayment;
import com.mongodb.MongoException;
import com.mongodb.client.result.UpdateResult;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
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
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Service điều phối giao dịch thanh toán trong MongoDB Transaction cho CUSTOMER.
 * Bảo đảm idempotency, tuần tự hóa giao dịch đồng thời trên document Booking
 * và cung cấp quy trình xác nhận giao dịch nội bộ cho nguồn tin cậy.
 */
@Service
@RequiredArgsConstructor
public class CustomerPaymentTransactionService {

    private static final int MAX_TRANSACTION_ATTEMPTS = 5;
    private static final Set<String> VALID_PAYMENT_OPTIONS =
            Set.of("DEPOSIT_20_PERCENT", "FULL_PAYMENT");

    private final AuthHelper authHelper;
    private final CustomerPaymentService customerPaymentService;
    private final CustomerBookingReservationService customerBookingReservationService;
    private final BookingRepository bookingRepository;
    private final BookingSlotRepository bookingSlotRepository;
    private final PaymentRepository paymentRepository;
    private final MongoDatabaseFactory mongoDatabaseFactory;
    private final MongoTemplate mongoTemplate;

    public record CreationResult(
            CustomerPaymentResponse payment,
            boolean replayed
    ) {}

    /**
     * Dữ liệu xác nhận từ nguồn thanh toán đáng tin cậy (nội bộ / webhook đã verify).
     * Không nhận trực tiếp từ API khách hàng.
     */
    public record TrustedPaymentConfirmation(
            String paymentId,
            String provider,
            String transactionCode,
            String providerEventId,
            BigDecimal amount,
            String currency,
            Instant paidAt
    ) {}

    public record InternalConfirmationResult(
            CustomerPaymentResponse payment,
            boolean confirmed,
            boolean latePaymentRefundPending,
            boolean duplicateEvent
    ) {}

    public CreationResult createPayment(
            String authorizationHeader,
            String bookingId,
            String idempotencyKey,
            CreateCustomerPaymentRequest request
    ) {
        return createPayment(
                authorizationHeader,
                bookingId,
                idempotencyKey,
                request,
                null
        );
    }

    CreationResult createPayment(
            String authorizationHeader,
            String bookingId,
            String idempotencyKey,
            CreateCustomerPaymentRequest request,
            Instant fixedNow
    ) {
        User customer = authenticateCustomerOnly(
                authorizationHeader,
                "Tài khoản không có quyền thực hiện thanh toán đặt sân"
        );

        validateObjectId(bookingId, "ID đơn đặt sân không hợp lệ");
        validateIdempotencyKey(idempotencyKey);
        String normalizedOption = validatePaymentOption(request);

        String paymentId = generatePaymentId(customer.getId(), bookingId, idempotencyKey);

        // Kiểm tra nhanh replay trước khi mở transaction
        Payment existingPayment = paymentRepository.findById(paymentId).orElse(null);
        if (existingPayment != null) {
            Booking existingBooking = bookingRepository.findById(bookingId).orElse(null);
            return replayPayment(
                    existingPayment,
                    existingBooking,
                    customer.getId(),
                    bookingId,
                    normalizedOption
            );
        }

        verifyTransactionSupport();

        TransactionTemplate transactionTemplate =
                new TransactionTemplate(new MongoTransactionManager(mongoDatabaseFactory));

        for (int attempt = 1; attempt <= MAX_TRANSACTION_ATTEMPTS; attempt++) {
            try {
                return transactionTemplate.execute(status -> {
                    Payment previous = mongoTemplate.findById(paymentId, Payment.class);
                    Booking currentBooking = mongoTemplate.findById(bookingId, Booking.class);

                    if (previous != null) {
                        return replayPayment(
                                previous,
                                currentBooking,
                                customer.getId(),
                                bookingId,
                                normalizedOption
                        );
                    }

                    if (currentBooking == null
                            || !Objects.equals(currentBooking.getCustomerId(), customer.getId())) {
                        throw new AppException(
                                HttpStatus.NOT_FOUND,
                                "BOOKING_NOT_FOUND",
                                "Không tìm thấy đơn đặt sân"
                        );
                    }

                    Instant effectiveNow = fixedNow != null ? fixedNow : Instant.now();
                    Instant lockTimestamp = nextDistinctMillis(
                            effectiveNow,
                            currentBooking.getUpdatedAt()
                    );

                    // Lớp 2: Tuần tự hóa transaction bằng thao tác ghi có điều kiện trên Booking
                    Query lockQuery = Query.query(
                            Criteria.where("_id").is(bookingId)
                                    .and("customerId").is(customer.getId())
                                    .and("status").is("PENDING_PAYMENT")
                                    .and("paymentStatus").is("UNPAID")
                                    .and("holdExpiresAt").gt(effectiveNow)
                    );
                    Update lockUpdate = new Update().set("updatedAt", lockTimestamp);
                    Booking lockedBooking = mongoTemplate.findAndModify(
                            lockQuery,
                            lockUpdate,
                            FindAndModifyOptions.options().returnNew(true),
                            Booking.class
                    );

                    if (lockedBooking == null) {
                        customerPaymentService.preparePayment(
                                authorizationHeader,
                                bookingId,
                                request,
                                effectiveNow
                        );
                        throw new AppException(
                                HttpStatus.CONFLICT,
                                "BOOKING_NOT_ELIGIBLE_FOR_PAYMENT",
                                "Đơn đặt sân không đủ điều kiện để tạo giao dịch thanh toán"
                        );
                    }

                    Payment replayAfterLock = mongoTemplate.findById(paymentId, Payment.class);
                    if (replayAfterLock != null) {
                        return replayPayment(
                                replayAfterLock,
                                lockedBooking,
                                customer.getId(),
                                bookingId,
                                normalizedOption
                        );
                    }

                    PreparedPayment prepared = customerPaymentService.preparePayment(
                            authorizationHeader,
                            bookingId,
                            request,
                            effectiveNow
                    );

                    Instant writeNow = fixedNow != null ? fixedNow : Instant.now();
                    if (lockedBooking.getHoldExpiresAt() == null
                            || !lockedBooking.getHoldExpiresAt().isAfter(writeNow)) {
                        throw new AppException(
                                HttpStatus.CONFLICT,
                                "HOLD_EXPIRED",
                                "Thời hạn giữ chỗ đã hết."
                        );
                    }

                    Payment paymentToSave = prepared.payment();
                    paymentToSave.setId(paymentId);
                    paymentToSave.setCreatedAt(writeNow);
                    paymentToSave.setUpdatedAt(writeNow);

                    mongoTemplate.insert(paymentToSave);

                    return new CreationResult(
                            CustomerPaymentResponse.from(paymentToSave, lockedBooking),
                            false
                    );
                });
            } catch (DuplicateKeyException ex) {
                Payment existing = mongoTemplate.findById(paymentId, Payment.class);
                if (existing != null) {
                    Booking existingBooking = mongoTemplate.findById(bookingId, Booking.class);
                    return replayPayment(
                            existing,
                            existingBooking,
                            customer.getId(),
                            bookingId,
                            normalizedOption
                    );
                }
                throw ex;
            } catch (RuntimeException ex) {
                if (ex instanceof AppException) {
                    throw ex;
                }
                MongoException mongoError = findMongoException(ex);
                if (mongoError != null && mongoError.hasErrorLabel("UnknownTransactionCommitResult")) {
                    Payment committed = mongoTemplate.findById(paymentId, Payment.class);
                    if (committed != null) {
                        Booking currentBooking = mongoTemplate.findById(bookingId, Booking.class);
                        return replayPayment(
                                committed,
                                currentBooking,
                                customer.getId(),
                                bookingId,
                                normalizedOption
                        );
                    }
                    throw transactionUnavailable();
                }
                if (mongoError != null && mongoError.hasErrorLabel("TransientTransactionError")) {
                    if (attempt < MAX_TRANSACTION_ATTEMPTS) {
                        pauseBeforeRetry(attempt);
                        continue;
                    }
                    throw transactionUnavailable();
                }
                throw ex;
            }
        }

        throw transactionUnavailable();
    }


// Thong tin thanh toan phan tien con lai
public record RemainingPaymentInfo(
        String bookingId,
        BigDecimal amount,
        String currency
) {}

// Kiem tra dieu kien thanh toan phan con lai
public RemainingPaymentInfo prepareRemainingPayment(
        String authorizationHeader,
        String bookingId
) {
    User customer = authenticateCustomerOnly(
            authorizationHeader,
            "Tài khoản không có quyền thanh toán"
    );

    validateObjectId(
            bookingId,
            "ID đơn đặt sân không hợp lệ"
    );

    Booking booking = bookingRepository
            .findById(bookingId)
            .orElse(null);

    // Kiem tra quyen so huu don
    if (booking == null ||
            !Objects.equals(
                    booking.getCustomerId(),
                    customer.getId()
            )) {
        throw new AppException(
                HttpStatus.NOT_FOUND,
                "BOOKING_NOT_FOUND",
                "Không tìm thấy đơn đặt sân"
        );
    }

    // Chi thanh toan don da xac nhan va da dat coc
    if (!"CONFIRMED".equals(booking.getStatus())
            || !"DEPOSIT_PAID".equals(booking.getPaymentStatus())
            || !"DEPOSIT_20_PERCENT".equals(
                    booking.getPaymentOption()
            )) {
        throw new AppException(
                HttpStatus.CONFLICT,
                "PAYMENT_STATUS_NOT_ELIGIBLE",
                "Đơn không đủ điều kiện thanh toán phần còn lại"
        );
    }

    PriceDetails price = booking.getPriceDetails();

    // Kiem tra tinh hop le cua so tien
    if (price == null
            || price.getOriginalAmount() == null
            || price.getDepositRequired() == null
            || price.getPaidAmount() == null
            || price.getRemainingAmount() == null
            || !"VND".equals(price.getCurrency())) {
        throw new AppException(
                HttpStatus.CONFLICT,
                "INVALID_PRICE_DETAILS",
                "Thông tin thanh toán không hợp lệ"
        );
    }

    BigDecimal total = price.getOriginalAmount();
    BigDecimal paid = price.getPaidAmount();
    BigDecimal deposit = price.getDepositRequired();
    BigDecimal remaining = price.getRemainingAmount();

    if (total.signum() <= 0
            || deposit.signum() <= 0
            || remaining.signum() <= 0
            || paid.compareTo(deposit) != 0
            || remaining.compareTo(
                    total.subtract(paid)
            ) != 0
            || deposit.compareTo(
                    total.multiply(new BigDecimal("0.20"))
                        .setScale(0, java.math.RoundingMode.HALF_UP)
            ) != 0) {
        throw new AppException(
                HttpStatus.CONFLICT,
                "INVALID_REMAINING_AMOUNT",
                "Số tiền còn lại không hợp lệ"
        );
    }

    // Kiem tra lich su giao dich
    List<Payment> payments = paymentRepository
            .findByBookingIdOrderByCreatedAtDesc(
                    booking.getId()
            );

    boolean hasValidDeposit = payments.stream()
            .anyMatch(payment ->
                    "DEPOSIT".equals(payment.getPaymentType())
                    && "PAID".equals(payment.getStatus())
                    && "DEMO".equals(payment.getProvider())
                    && Objects.equals(
                            payment.getCustomerId(),
                            customer.getId()
                    )
                    && "VND".equals(payment.getCurrency())
                    && payment.getAmount() != null
                    && payment.getAmount()
                            .compareTo(deposit) == 0
            );

    if (!hasValidDeposit) {
        throw new AppException(
                HttpStatus.CONFLICT,
                "DEPOSIT_NOT_VERIFIED",
                "Không tìm thấy giao dịch đặt cọc mô phỏng hợp lệ"
        );
    }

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

    return new RemainingPaymentInfo(
            booking.getId(),
            remaining,
            price.getCurrency()
    );
}

// Kiem tra giao dich thanh toan con lai da duoc ghi nhan
private CustomerPaymentResponse findRemainingPaymentReplay(
        String customerId,
        String bookingId
) {
    Booking booking = bookingRepository
            .findById(bookingId)
            .orElse(null);

    if (booking == null
            || !Objects.equals(
                    booking.getCustomerId(), customerId
            )) {
        throw new AppException(
                HttpStatus.NOT_FOUND,
                "BOOKING_NOT_FOUND",
                "Không tìm thấy đơn đặt sân"
        );
    }

    Payment payment = mongoTemplate.findOne(
            Query.query(
                    Criteria.where("providerEventId")
                            .is("remaining:" + booking.getId())
            ),
            Payment.class
    );

    if (payment == null) {
        return null;
    }

    // Chi tra lai giao dich DEMO cua chinh khach hang
    if ("DEMO".equals(payment.getProvider())
            && "REMAINING".equals(payment.getPaymentType())
            && "PAID".equals(payment.getStatus())
            && Objects.equals(
                    payment.getCustomerId(), customerId
            )
            && Objects.equals(
                    payment.getBookingId(), booking.getId()
            )) {
        return CustomerPaymentResponse.from(
                payment, booking
        );
    }

    throw new AppException(
            HttpStatus.CONFLICT,
            "PAYMENT_ALREADY_EXISTS",
            "Khoản tiền còn lại đã được ghi nhận"
    );
}

// Thanh toan mo phong phan tien con lai
public CustomerPaymentResponse payRemaining(
        String authorizationHeader,
        String bookingId
) {
    User customer = authenticateCustomerOnly(
            authorizationHeader,
            "Tài khoản không có quyền thanh toán"
    );

    validateObjectId(
            bookingId,
            "ID đơn đặt sân không hợp lệ"
    );

    String normalizedBookingId =
            new org.bson.types.ObjectId(bookingId)
                    .toHexString();

    // Gui lai yeu cau khong tao giao dich moi
    CustomerPaymentResponse replay =
            findRemainingPaymentReplay(
                    customer.getId(),
                    normalizedBookingId
            );

    if (replay != null) {
        return replay;
    }

    verifyTransactionSupport();
    verifyPaymentConfirmationIndexes();

    TransactionTemplate transactionTemplate =
            new TransactionTemplate(
                    new MongoTransactionManager(
                            mongoDatabaseFactory
                    )
            );

    for (int attempt = 1;
         attempt <= MAX_TRANSACTION_ATTEMPTS;
         attempt++) {

        try {
            return transactionTemplate.execute(status -> {

                // Kiem tra lai trong transaction
                CustomerPaymentResponse existing =
                        findRemainingPaymentReplay(
                                customer.getId(),
                                normalizedBookingId
                        );

                if (existing != null) {
                    return existing;
                }

                RemainingPaymentInfo info =
                        prepareRemainingPayment(
                                authorizationHeader,
                                normalizedBookingId
                        );

                Booking booking = bookingRepository
                        .findById(normalizedBookingId)
                        .orElseThrow(() -> new AppException(
                                HttpStatus.NOT_FOUND,
                                "BOOKING_NOT_FOUND",
                                "Không tìm thấy đơn đặt sân"
                        ));

                Instant now = Instant.now();

                // Chi cap nhat neu don van dang da dat coc
                Query query = Query.query(
                        Criteria.where("_id")
                                .is(booking.getId())
                                .and("customerId")
                                .is(customer.getId())
                                .and("status")
                                .is("CONFIRMED")
                                .and("paymentStatus")
                                .is("DEPOSIT_PAID")
                                .and("priceDetails.remainingAmount")
                                .is(info.amount())
                );

                Update update = new Update()
                        .set(
                                "priceDetails.paidAmount",
                                booking.getPriceDetails()
                                        .getOriginalAmount()
                        )
                        .set(
                                "priceDetails.remainingAmount",
                                BigDecimal.ZERO
                        )
                        .set("paymentStatus", "PAID")
                        .set("updatedAt", nextDistinctMillis(
                                now, booking.getUpdatedAt()
                        ));

                Booking updated = mongoTemplate.findAndModify(
                        query,
                        update,
                        FindAndModifyOptions.options()
                                .returnNew(true),
                        Booking.class
                );

                if (updated == null) {
                    throw new AppException(
                            HttpStatus.CONFLICT,
                            "BOOKING_STATE_CHANGED",
                            "Trạng thái đơn đã thay đổi. Vui lòng tải lại"
                    );
                }

                // Tao giao dich voi ma duy nhat cho moi booking
                Payment payment = Payment.builder()
                        .bookingId(booking.getId())
                        .customerId(customer.getId())
                        .paymentType("REMAINING")
                        .amount(info.amount())
                        .currency(info.currency())
                        .method("ONLINE")
                        .provider("DEMO")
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

                Payment saved =
                        mongoTemplate.insert(payment);

                return CustomerPaymentResponse.from(
                        saved, updated
                );
            });

        } catch (DuplicateKeyException ex) {

            CustomerPaymentResponse committed =
                    findRemainingPaymentReplay(
                            customer.getId(),
                            normalizedBookingId
                    );

            if (committed != null) {
                return committed;
            }

            throw new AppException(
                    HttpStatus.CONFLICT,
                    "DUPLICATE_TRANSACTION_CODE",
                    "Giao dịch đã tồn tại"
            );

        } catch (RuntimeException ex) {

            if (ex instanceof AppException) {
                throw ex;
            }

            MongoException mongoError =
                    findMongoException(ex);

            if (mongoError != null
                    && mongoError.hasErrorLabel(
                            "UnknownTransactionCommitResult"
                    )) {

                CustomerPaymentResponse committed =
                        findRemainingPaymentReplay(
                                customer.getId(),
                                normalizedBookingId
                        );

                if (committed != null) {
                    return committed;
                }

                throw transactionUnavailable();
            }

            if (mongoError != null
                    && mongoError.hasErrorLabel(
                            "TransientTransactionError"
                    )) {

                if (attempt < MAX_TRANSACTION_ATTEMPTS) {
                    pauseBeforeRetry(attempt);
                    continue;
                }

                throw transactionUnavailable();
            }

            throw ex;
        }
    }

    throw transactionUnavailable();
}

// DTO ket qua huy don va hoan tien
public record CancellationResult(
        String bookingId,
        String status,
        String paymentStatus,
        BigDecimal paidAmount,
        BigDecimal refundAmount,
        String refundPaymentId,
        Instant cancelledAt,
        String cancelReason,
        String provider
) {}

// Huy don va hoan tien mo phong
public CancellationResult cancelBooking(
        String authorizationHeader,
        String bookingId,
        String reason
) {
    User customer = authenticateCustomerOnly(
            authorizationHeader,
            "Tài khoản không có quyền hủy đơn"
    );

    validateObjectId(
            bookingId,
            "ID đơn đặt sân không hợp lệ"
    );

    if (reason == null
            || reason.isBlank()
            || reason.trim().length() > 500) {
        throw new AppException(
                HttpStatus.BAD_REQUEST,
                "INVALID_CANCEL_REASON",
                "Lý do hủy đơn phải từ 1 đến 500 ký tự"
        );
    }

    String normalizedId =
            new org.bson.types.ObjectId(bookingId)
                    .toHexString();

    verifyTransactionSupport();
    verifyPaymentConfirmationIndexes();

    TransactionTemplate transactionTemplate =
            new TransactionTemplate(
                    new MongoTransactionManager(
                            mongoDatabaseFactory
                    )
            );

    for (int attempt = 1;
         attempt <= MAX_TRANSACTION_ATTEMPTS;
         attempt++) {

        try {
            return transactionTemplate.execute(status ->
                    cancelBookingInternal(
                            customer.getId(),
                            normalizedId,
                            reason.trim()
                    )
            );

        } catch (DuplicateKeyException ex) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "DUPLICATE_REFUND",
                    "Giao dịch hoàn tiền đã tồn tại. Vui lòng tải lại đơn"
            );

        } catch (RuntimeException ex) {

            if (ex instanceof AppException) {
                throw ex;
            }

            MongoException mongoError =
                    findMongoException(ex);

            if (mongoError != null
                    && mongoError.hasErrorLabel(
                            "UnknownTransactionCommitResult"
                    )) {
                throw new AppException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "CANCELLATION_RESULT_UNKNOWN",
                        "Chưa xác định kết quả hủy đơn. Vui lòng tải lại dữ liệu"
                );
            }

            if (mongoError != null
                    && mongoError.hasErrorLabel(
                            "TransientTransactionError"
                    )) {

                if (attempt < MAX_TRANSACTION_ATTEMPTS) {
                    pauseBeforeRetry(attempt);
                    continue;
                }

                throw new AppException(
                        HttpStatus.CONFLICT,
                        "BOOKING_STATE_CHANGED",
                        "Đơn đang được xử lý. Vui lòng thử lại"
                );
            }

            throw ex;
        }
    }

    throw transactionUnavailable();
}

// Xu ly huy don trong MongoDB Transaction
private CancellationResult cancelBookingInternal(
        String customerId,
        String bookingId,
        String reason
) {
    Booking booking = bookingRepository
            .findById(bookingId)
            .orElse(null);

    // Kiem tra quyen so huu
    if (booking == null
            || !Objects.equals(
                    booking.getCustomerId(), customerId
            )) {
        throw new AppException(
                HttpStatus.NOT_FOUND,
                "BOOKING_NOT_FOUND",
                "Không tìm thấy đơn đặt sân"
        );
    }

    // Kiem tra yeu cau huy da duoc xu ly
    Payment existingRefund = mongoTemplate.findOne(
            Query.query(
                    Criteria.where("providerEventId")
                            .is("refund:" + bookingId)
            ),
            Payment.class
    );

    if (existingRefund != null) {
        if ("CANCELLED".equals(booking.getStatus())
                && "CUSTOMER".equals(booking.getCancelledBy())
                && "REFUNDED".equals(booking.getPaymentStatus())
                && "REFUNDED".equals(existingRefund.getStatus())
                && "REFUND".equals(existingRefund.getPaymentType())
                && "DEMO".equals(existingRefund.getProvider())
                && Objects.equals(
                        existingRefund.getBookingId(), bookingId
                )
                && Objects.equals(
                        existingRefund.getCustomerId(), customerId
                )) {

            return new CancellationResult(
                    bookingId,
                    booking.getStatus(),
                    booking.getPaymentStatus(),
                    booking.getPriceDetails().getPaidAmount(),
                    existingRefund.getAmount(),
                    existingRefund.getId(),
                    booking.getCancelledAt(),
                    booking.getCancelReason(),
                    "DEMO"
            );
        }

        throw new AppException(
                HttpStatus.CONFLICT,
                "DUPLICATE_REFUND",
                "Đơn đã có giao dịch hoàn tiền"
        );
    }

    // Chi huy don da dat coc hoac thanh toan du
    if (!"CONFIRMED".equals(booking.getStatus())
            || !Set.of("DEPOSIT_PAID", "PAID")
                    .contains(booking.getPaymentStatus())) {
        throw new AppException(
                HttpStatus.CONFLICT,
                "BOOKING_CANNOT_BE_CANCELLED",
                "Đơn không đủ điều kiện hủy"
        );
    }

    Instant now = Instant.now();

    // Kiem tra thoi han 24 gio ke tu luc tao don
    if (booking.getCreatedAt() == null
            || booking.getCancellationDeadline() == null
            || now.isAfter(
                    booking.getCreatedAt().plusSeconds(86400)
            )
            || now.isAfter(
                    booking.getCancellationDeadline()
            )) {
        throw new AppException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "CANCELLATION_WINDOW_EXPIRED",
                "Đã quá thời hạn hủy đơn 24 giờ"
        );
    }

    List<BookingItem> items = booking.getItems();

    // Khong cho huy don da bat dau su dung san
    if (items == null
            || items.isEmpty()
            || items.stream().anyMatch(item ->
                    item == null
                    || item.getStartAt() == null
                    || !item.getStartAt().isAfter(now)
            )) {
        throw new AppException(
                HttpStatus.CONFLICT,
                "BOOKING_ALREADY_STARTED",
                "Đơn đã bắt đầu hoặc có khung giờ không hợp lệ"
        );
    }

    PriceDetails price = booking.getPriceDetails();

    if (price == null
            || price.getPaidAmount() == null
            || price.getPaidAmount().signum() <= 0
            || !"VND".equals(price.getCurrency())) {
        throw new AppException(
                HttpStatus.CONFLICT,
                "INVALID_PRICE_DETAILS",
                "Thông tin số tiền đã thanh toán không hợp lệ"
        );
    }

    BigDecimal refundAmount = price.getPaidAmount();

    List<Payment> payments = paymentRepository
            .findByBookingIdOrderByCreatedAtDesc(bookingId);

    BigDecimal verifiedPaidAmount = BigDecimal.ZERO;

    // Chi hoan nhung giao dich DEMO da thanh toan
    for (Payment payment : payments) {

        if ("FAILED".equals(payment.getStatus())) {
            continue;
        }

        if (!"PAID".equals(payment.getStatus())
                || !Set.of(
                        "DEPOSIT", "FULL", "REMAINING"
                ).contains(payment.getPaymentType())
                || !"DEMO".equals(payment.getProvider())
                || !Objects.equals(
                        payment.getCustomerId(), customerId
                )
                || !"VND".equals(payment.getCurrency())
                || payment.getAmount() == null
                || payment.getAmount().signum() <= 0) {

            throw new AppException(
                    HttpStatus.CONFLICT,
                    "REFUND_NOT_SUPPORTED",
                    "Đơn có giao dịch không hỗ trợ hoàn tiền mô phỏng"
            );
        }

        verifiedPaidAmount = verifiedPaidAmount
                .add(payment.getAmount());
    }

    if (verifiedPaidAmount.compareTo(refundAmount) != 0) {
        throw new AppException(
                HttpStatus.CONFLICT,
                "REFUND_AMOUNT_MISMATCH",
                "Số tiền hoàn không khớp lịch sử giao dịch"
        );
    }

    // Kiem tra cac slot cua booking
    List<BookingSlot> slots =
            bookingSlotRepository.findByBookingId(bookingId);

    if (slots.size() != items.size()
            || slots.stream().anyMatch(slot ->
                    !"BOOKED".equals(slot.getStatus())
                    || !Objects.equals(
                            slot.getCourtId(),
                            booking.getCourtId()
                    )
            )
            || items.stream().anyMatch(item ->
                    slots.stream().filter(slot ->
                            Objects.equals(
                                    slot.getSlotDate(),
                                    item.getBookingDate()
                            )
                            && Objects.equals(
                                    slot.getStartAt(),
                                    item.getStartAt()
                            )
                            && Objects.equals(
                                    slot.getEndAt(),
                                    item.getEndAt()
                            )
                    ).count() != 1
            )) {
        throw new AppException(
                HttpStatus.CONFLICT,
                "BOOKING_SLOTS_INVALID",
                "Dữ liệu khung giờ đặt sân không hợp lệ"
        );
    }

    // Cap nhat booking co dieu kien
    Query bookingQuery = Query.query(
            Criteria.where("_id").is(bookingId)
                    .and("customerId").is(customerId)
                    .and("status").is("CONFIRMED")
                    .and("paymentStatus")
                    .is(booking.getPaymentStatus())
    );

    Update bookingUpdate = new Update()
            .set("status", "CANCELLED")
            .set("paymentStatus", "REFUNDED")
            .set("cancelledBy", "CUSTOMER")
            .set("cancelledAt", now)
            .set("cancelReason", reason)
            .set("holdExpiresAt", null)
            .set("updatedAt", nextDistinctMillis(
                    now, booking.getUpdatedAt()
            ));

    Booking updated = mongoTemplate.findAndModify(
            bookingQuery,
            bookingUpdate,
            FindAndModifyOptions.options().returnNew(true),
            Booking.class
    );

    if (updated == null) {
        throw new AppException(
                HttpStatus.CONFLICT,
                "BOOKING_STATE_CHANGED",
                "Trạng thái đơn đã thay đổi"
        );
    }

    // Giai phong cac khung gio
    UpdateResult released = mongoTemplate.updateMulti(
            Query.query(
                    Criteria.where("bookingId").is(bookingId)
                            .and("status").is("BOOKED")
            ),
            new Update()
                    .set("status", "RELEASED")
                    .set("expiresAt", null)
                    .set("updatedAt", now),
            BookingSlot.class
    );

    if (released.getModifiedCount() != slots.size()) {
        throw new AppException(
                HttpStatus.CONFLICT,
                "SLOT_RELEASE_FAILED",
                "Không thể giải phóng đầy đủ khung giờ"
        );
    }

    // Tao giao dich hoan tien DEMO
    Payment refund = Payment.builder()
            .bookingId(bookingId)
            .customerId(customerId)
            .paymentType("REFUND")
            .amount(refundAmount)
            .currency("VND")
            .method("ONLINE")
            .provider("DEMO")
            .transactionCode("REFUND-" + bookingId)
            .providerEventId("refund:" + bookingId)
            .status("REFUNDED")
            .refundedAt(now)
            .createdAt(now)
            .updatedAt(now)
            .build();

    Payment savedRefund = mongoTemplate.insert(refund);

    return new CancellationResult(
            bookingId,
            updated.getStatus(),
            updated.getPaymentStatus(),
            refundAmount,
            refundAmount,
            savedRefund.getId(),
            updated.getCancelledAt(),
            updated.getCancelReason(),
            "DEMO"
    );
}

    // Thanh toan mo phong cho do an
public CustomerPaymentResponse simulatePayment(
        String authorizationHeader,
        String paymentId
) {
    // Kiem tra quyen va quyen so huu giao dich
    CustomerPaymentResponse payment =
            getMyPayment(authorizationHeader, paymentId);

    // Chi ho tro thanh toan lan dau
    if (!"DEPOSIT".equals(payment.paymentType())
            && !"FULL".equals(payment.paymentType())) {
        throw new AppException(
                HttpStatus.CONFLICT,
                "UNSUPPORTED_PAYMENT_TYPE",
                "Loại giao dịch không được hỗ trợ"
        );
    }

    // Neu da thanh toan demo thi tra lai ket qua cu
    if ("PAID".equals(payment.status())
            && "DEMO".equals(payment.provider())) {
        return payment;
    }

    // Chi xu ly giao dich dang cho thanh toan
    if (!"PENDING".equals(payment.status())
            || !"ONLINE".equals(payment.method())
            || (payment.provider() != null
                && !"DEMO".equals(payment.provider()))
            || payment.transactionCode() != null) {
        throw new AppException(
                HttpStatus.CONFLICT,
                "PAYMENT_STATUS_NOT_ELIGIBLE",
                "Giao dịch không đủ điều kiện thanh toán mô phỏng"
        );
    }

    // Tao thong tin xac nhan tu Backend
    TrustedPaymentConfirmation confirmation =
            new TrustedPaymentConfirmation(
                    paymentId,
                    "DEMO",
                    "DEMO-TXN-" + paymentId,
                    "DEMO-EVENT-" + paymentId,
                    payment.amount(),
                    payment.currency(),
                    Instant.now()
            );

        // Xac nhan bang MongoDB Transaction
        InternalConfirmationResult result =
                confirmVerifiedPayment(confirmation);

        return result.payment();
    }

    public CustomerPaymentResponse getMyPayment(
            String authorizationHeader,
            String paymentId
    ) {
        User customer = authenticateCustomerOnly(
                authorizationHeader,
                "Tài khoản không có quyền xem giao dịch thanh toán"
        );
        validateObjectId(paymentId, "ID giao dịch thanh toán không hợp lệ");

        Payment payment = paymentRepository.findById(paymentId).orElse(null);
        if (payment == null || !Objects.equals(payment.getCustomerId(), customer.getId())) {
            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "PAYMENT_NOT_FOUND",
                    "Không tìm thấy giao dịch thanh toán"
            );
        }

        Booking booking = payment.getBookingId() != null
                ? bookingRepository.findById(payment.getBookingId()).orElse(null)
                : null;
        if (booking == null || !Objects.equals(booking.getCustomerId(), customer.getId())) {
            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "PAYMENT_NOT_FOUND",
                    "Không tìm thấy giao dịch thanh toán"
            );
        }

        return CustomerPaymentResponse.from(payment, booking);
    }

    public List<CustomerPaymentResponse> getMyBookingPayments(
            String authorizationHeader,
            String bookingId
    ) {
        User customer = authenticateCustomerOnly(
                authorizationHeader,
                "Tài khoản không có quyền xem giao dịch thanh toán"
        );
        validateObjectId(bookingId, "ID đơn đặt sân không hợp lệ");

        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || !Objects.equals(booking.getCustomerId(), customer.getId())) {
            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "BOOKING_NOT_FOUND",
                    "Không tìm thấy đơn đặt sân"
            );
        }

        return paymentRepository.findByBookingIdOrderByCreatedAtDesc(booking.getId()).stream()
                .filter(Objects::nonNull)
                .filter(payment -> Objects.equals(payment.getCustomerId(), customer.getId()))
                .map(payment -> CustomerPaymentResponse.from(payment, booking))
                .toList();
    }

    /**
     * Nghiệp vụ xác nhận giao dịch nội bộ sau khi đã xác thực bằng chứng từ nguồn tin cậy.
     * Lưu ý: chưa cập nhật booking.paymentOption cho đến khi field bất biến initialPaymentOption được thông qua.
     */
    InternalConfirmationResult confirmVerifiedPayment(TrustedPaymentConfirmation confirmation) {
        return confirmVerifiedPayment(confirmation, null);
    }

    InternalConfirmationResult confirmVerifiedPayment(
            TrustedPaymentConfirmation confirmation,
            Instant fixedNow
    ) {
        validateTrustedConfirmation(confirmation);
        verifyTransactionSupport();
        verifyPaymentConfirmationIndexes();

        Payment existingByEvent = mongoTemplate.findOne(
                Query.query(Criteria.where("providerEventId").is(confirmation.providerEventId())),
                Payment.class
        );
        if (existingByEvent != null) {
            return handleDuplicateProviderEvent(existingByEvent, confirmation);
        }

        TransactionTemplate transactionTemplate =
                new TransactionTemplate(new MongoTransactionManager(mongoDatabaseFactory));

        for (int attempt = 1; attempt <= MAX_TRANSACTION_ATTEMPTS; attempt++) {
            try {
                return transactionTemplate.execute(status -> {
                    Payment duplicateEvent = mongoTemplate.findOne(
                            Query.query(Criteria.where("providerEventId")
                                    .is(confirmation.providerEventId())),
                            Payment.class
                    );
                    if (duplicateEvent != null) {
                        return handleDuplicateProviderEvent(duplicateEvent, confirmation);
                    }

                    Payment payment = mongoTemplate.findById(
                            confirmation.paymentId(),
                            Payment.class
                    );
                    if (payment == null) {
                        throw new AppException(
                                HttpStatus.NOT_FOUND,
                                "PAYMENT_NOT_FOUND",
                                "Không tìm thấy giao dịch thanh toán"
                        );
                    }

                    if (!"PENDING".equals(payment.getStatus())) {
                        throw new AppException(
                                HttpStatus.CONFLICT,
                                "PAYMENT_STATUS_NOT_ELIGIBLE",
                                "Giao dịch không còn ở trạng thái chờ xử lý"
                        );
                    }

                    if (!"VND".equals(payment.getCurrency())
                            || payment.getAmount() == null
                            || payment.getAmount().compareTo(confirmation.amount()) != 0) {
                        throw new AppException(
                                HttpStatus.CONFLICT,
                                "PAYMENT_AMOUNT_MISMATCH",
                                "Số tiền hoặc đơn vị tiền tệ xác nhận không khớp với giao dịch"
                        );
                    }

                    Booking booking = mongoTemplate.findById(payment.getBookingId(), Booking.class);
                    if (booking == null
                            || !Objects.equals(booking.getCustomerId(), payment.getCustomerId())) {
                        throw new AppException(
                                HttpStatus.NOT_FOUND,
                                "BOOKING_NOT_FOUND",
                                "Không tìm thấy đơn đặt sân của giao dịch"
                        );
                    }

                    validateBookingAmountMatchesPayment(payment, booking);

                    Instant effectiveNow = fixedNow != null ? fixedNow : Instant.now();
                    if (!isConfirmableBookingAndSlots(booking, effectiveNow)) {

                        if ("DEMO".equals(confirmation.provider())) {
                            throw new AppException(
                                    HttpStatus.CONFLICT,
                                    "BOOKING_NOT_ELIGIBLE_FOR_PAYMENT",
                                    "Đơn đặt sân đã hết hạn hoặc khung giờ không còn hợp lệ"
                            );
                        }

                        return markLatePaymentRefundPending(
        payment,
        booking,
        confirmation,
        effectiveNow
    );
}

return confirmBookingAndSlotsAtomically(
        payment,
        booking,
        confirmation,
        fixedNow
);
});
            } catch (DuplicateKeyException ex) {
                Payment byEvent = mongoTemplate.findOne(
                        Query.query(Criteria.where("providerEventId")
                                .is(confirmation.providerEventId())),
                        Payment.class
                );
                if (byEvent != null) {
                    return handleDuplicateProviderEvent(byEvent, confirmation);
                }
                throw new AppException(
                        HttpStatus.CONFLICT,
                        "DUPLICATE_TRANSACTION_CODE",
                        "Mã giao dịch từ nhà cung cấp đã tồn tại trong hệ thống"
                );
            } catch (RuntimeException ex) {
                if (ex instanceof AppException) {
                    throw ex;
                }
                MongoException mongoError = findMongoException(ex);
                if (mongoError != null && mongoError.hasErrorLabel("UnknownTransactionCommitResult")) {
                    Payment committedByEvent = mongoTemplate.findOne(
                            Query.query(Criteria.where("providerEventId")
                                    .is(confirmation.providerEventId())),
                            Payment.class
                    );
                    if (committedByEvent != null) {
                        return handleDuplicateProviderEvent(committedByEvent, confirmation);
                    }
                    throw transactionUnavailable();
                }
                if (mongoError != null && mongoError.hasErrorLabel("TransientTransactionError")) {
                    if (attempt < MAX_TRANSACTION_ATTEMPTS) {
                        pauseBeforeRetry(attempt);
                        continue;
                    }
                    throw transactionUnavailable();
                }
                throw ex;
            }
        }

        throw transactionUnavailable();
    }

    private void validateBookingAmountMatchesPayment(Payment payment, Booking booking) {
        String paymentType = payment.getPaymentType();
        if (!"DEPOSIT".equals(paymentType) && !"FULL".equals(paymentType)) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "UNSUPPORTED_PAYMENT_TYPE",
                    "Loại giao dịch không hỗ trợ xác nhận thanh toán lần đầu"
            );
        }

        PriceDetails price = booking.getPriceDetails();
        if (price == null || !"VND".equals(price.getCurrency())) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "PAYMENT_AMOUNT_MISMATCH",
                    "Đơn đặt sân không có thông tin giá VND hợp lệ"
            );
        }

        BigDecimal expectedBookingAmount = "FULL".equals(paymentType)
                ? price.getOriginalAmount()
                : price.getDepositRequired();

        if (expectedBookingAmount == null
                || expectedBookingAmount.compareTo(BigDecimal.ZERO) <= 0
                || payment.getAmount() == null
                || payment.getAmount().compareTo(expectedBookingAmount) != 0) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "PAYMENT_AMOUNT_MISMATCH",
                    "Số tiền giao dịch không khớp với số tiền của đơn đặt sân"
            );
        }
    }

    private InternalConfirmationResult handleDuplicateProviderEvent(
            Payment existingByEvent,
            TrustedPaymentConfirmation confirmation
    ) {
        boolean matchesAllFields =
                Objects.equals(existingByEvent.getId(), confirmation.paymentId())
                && Objects.equals(existingByEvent.getProvider(), confirmation.provider())
                && Objects.equals(existingByEvent.getTransactionCode(), confirmation.transactionCode())
                && Objects.equals(existingByEvent.getProviderEventId(), confirmation.providerEventId())
                && existingByEvent.getAmount() != null
                && existingByEvent.getAmount().compareTo(confirmation.amount()) == 0
                && Objects.equals(existingByEvent.getCurrency(), confirmation.currency());

        boolean isConfirmed = "PAID".equals(existingByEvent.getStatus());
        boolean isRefundPending = "REFUND_PENDING".equals(existingByEvent.getStatus());

        if (!matchesAllFields || (!isConfirmed && !isRefundPending)) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "DUPLICATE_PROVIDER_EVENT",
                    "Thông tin sự kiện xác nhận giao dịch bị trùng lặp hoặc không khớp với giao dịch đã ghi nhận"
            );
        }

        Booking booking = mongoTemplate.findById(existingByEvent.getBookingId(), Booking.class);
        return new InternalConfirmationResult(
                CustomerPaymentResponse.from(existingByEvent, booking),
                isConfirmed,
                isRefundPending,
                true
        );
    }

    private boolean isConfirmableBookingAndSlots(Booking booking, Instant now) {
        PaymentEligibility eligibility =
                customerBookingReservationService.evaluatePaymentEligibility(booking, now);
        if (!eligibility.eligible()) {
            return false;
        }
        List<BookingSlot> slots = bookingSlotRepository.findByBookingId(booking.getId());
        List<BookingItem> items = booking.getItems();
        if (slots == null || items == null || slots.size() != items.size()) {
            return false;
        }

        Map<String, BookingSlot> slotsByKey = new HashMap<>(slots.size());
        for (BookingSlot slot : slots) {
            if (slot == null
                    || !Objects.equals(booking.getId(), slot.getBookingId())
                    || !Objects.equals(booking.getCourtId(), slot.getCourtId())
                    || !"HOLD".equals(slot.getStatus())
                    || slot.getExpiresAt() == null
                    || !slot.getExpiresAt().isAfter(now)
                    || !slot.getExpiresAt().equals(booking.getHoldExpiresAt())) {
                return false;
            }
            String key = slot.getSlotDate() + "|" + slot.getStartAt() + "|" + slot.getEndAt();
            if (slotsByKey.putIfAbsent(key, slot) != null) {
                return false;
            }
        }

        for (BookingItem item : items) {
            String key = item.getBookingDate() + "|" + item.getStartAt() + "|" + item.getEndAt();
            if (slotsByKey.remove(key) == null) {
                return false;
            }
        }
        return slotsByKey.isEmpty();
    }

    private InternalConfirmationResult confirmBookingAndSlotsAtomically(
            Payment payment,
            Booking booking,
            TrustedPaymentConfirmation confirmation,
            Instant fixedNow
    ) {
        String paymentType = payment.getPaymentType();
        if (!"DEPOSIT".equals(paymentType) && !"FULL".equals(paymentType)) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "UNSUPPORTED_PAYMENT_TYPE",
                    "Loại giao dịch không hỗ trợ xác nhận thanh toán lần đầu"
            );
        }

        String expectedBookingOption = "FULL".equals(paymentType)
        ? "FULL_PAYMENT"
        : "DEPOSIT_20_PERCENT";

        // Giu lai hinh thuc thanh toan ban dau
        String initialPaymentOption = booking.getInitialPaymentOption();

        // Ho tro booking cu chua co field initialPaymentOption
        if (initialPaymentOption == null || initialPaymentOption.isBlank()) {
            initialPaymentOption = booking.getPaymentOption();
        }

        if (initialPaymentOption == null
                || !VALID_PAYMENT_OPTIONS.contains(initialPaymentOption)) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "INVALID_INITIAL_PAYMENT_OPTION",
                    "Hình thức thanh toán ban đầu không hợp lệ"
            );
        }

        Instant writeNow = fixedNow != null ? fixedNow : Instant.now();
        if (booking.getHoldExpiresAt() == null
        || !booking.getHoldExpiresAt().isAfter(writeNow)) {

        if ("DEMO".equals(confirmation.provider())) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "HOLD_EXPIRED",
                    "Đơn đặt sân đã hết thời hạn giữ chỗ"
            );
        }

        return markLatePaymentRefundPending(
                payment, booking, confirmation, writeNow
        );
    }

        PriceDetails price = booking.getPriceDetails();
        BigDecimal paidAmount = payment.getAmount();
        BigDecimal remainingAmount = "FULL".equals(paymentType)
                ? BigDecimal.ZERO
                : price.getOriginalAmount().subtract(paidAmount);
        String newPaymentStatus = "FULL".equals(paymentType) ? "PAID" : "DEPOSIT_PAID";

        Payment updatedPayment = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(payment.getId()).and("status").is("PENDING")),
                new Update()
                        .set("status", "PAID")
                        .set("paidAt", confirmation.paidAt())
                        .set("provider", confirmation.provider())
                        .set("transactionCode", confirmation.transactionCode())
                        .set("providerEventId", confirmation.providerEventId())
                        .set("updatedAt", writeNow),
                FindAndModifyOptions.options().returnNew(true),
                Payment.class
        );
        if (updatedPayment == null) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "PAYMENT_CONFIRMATION_CONFLICT",
                    "Không thể cập nhật trạng thái thanh toán"
            );
        }

        Booking updatedBooking = mongoTemplate.findAndModify(
                Query.query(
                        Criteria.where("_id").is(booking.getId())
                                .and("status").is("PENDING_PAYMENT")
                                .and("paymentStatus").is("UNPAID")
                                .and("holdExpiresAt").gt(writeNow)
                ),
                new Update()
                        .set("status", "CONFIRMED")
                        .set("initialPaymentOption", initialPaymentOption)
                        .set("paymentOption", expectedBookingOption)
                        .set("paymentStatus", newPaymentStatus)
                        .set("priceDetails.paidAmount", paidAmount)
                        .set("priceDetails.remainingAmount", remainingAmount)
                        .set("holdExpiresAt", null)
                        .set("updatedAt", writeNow),
                FindAndModifyOptions.options().returnNew(true),
                Booking.class
        );
        if (updatedBooking == null) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "BOOKING_CONFIRMATION_CONFLICT",
                    "Đơn đặt sân đã thay đổi trạng thái hoặc hết hạn giữ chỗ"
            );
        }

        UpdateResult slotResult = mongoTemplate.updateMulti(
                Query.query(
                        Criteria.where("bookingId").is(booking.getId())
                                .and("status").is("HOLD")
                                .and("expiresAt").ne(null).gt(writeNow)
                ),
                new Update()
                        .set("status", "BOOKED")
                        .set("expiresAt", null)
                        .set("updatedAt", writeNow),
                BookingSlot.class
        );

        int expectedSlots = booking.getItems() != null ? booking.getItems().size() : 0;
        if (slotResult.getModifiedCount() != expectedSlots) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "BOOKING_SLOTS_NOT_AVAILABLE",
                    "Không thể xác nhận toàn bộ khung giờ của đơn đặt sân"
            );
        }

        return new InternalConfirmationResult(
                CustomerPaymentResponse.from(updatedPayment, updatedBooking),
                true,
                false,
                false
        );
    }

    private InternalConfirmationResult markLatePaymentRefundPending(
            Payment payment,
            Booking booking,
            TrustedPaymentConfirmation confirmation,
            Instant now
    ) {
        String reason = "Giao dịch đã thu tiền sau khi hết hạn giữ chỗ hoặc mất khung giờ; cần đối soát hoàn tiền.";
        Payment updatedPayment = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(payment.getId()).and("status").is("PENDING")),
                new Update()
                        .set("status", "REFUND_PENDING")
                        .set("paidAt", confirmation.paidAt())
                        .set("provider", confirmation.provider())
                        .set("transactionCode", confirmation.transactionCode())
                        .set("providerEventId", confirmation.providerEventId())
                        .set("failureReason", reason)
                        .set("updatedAt", now),
                FindAndModifyOptions.options().returnNew(true),
                Payment.class
        );
        if (updatedPayment == null) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "PAYMENT_CONFIRMATION_CONFLICT",
                    "Không thể ghi nhận giao dịch chờ đối soát hoàn tiền"
            );
        }
        return new InternalConfirmationResult(
                CustomerPaymentResponse.from(updatedPayment, booking),
                false,
                true,
                false
        );
    }

    private CreationResult replayPayment(
            Payment payment,
            Booking booking,
            String customerId,
            String bookingId,
            String requestedOption
    ) {
        if (!Objects.equals(payment.getCustomerId(), customerId)
                || !Objects.equals(payment.getBookingId(), bookingId)
                || booking == null
                || !Objects.equals(booking.getCustomerId(), customerId)) {
            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "BOOKING_NOT_FOUND",
                    "Không tìm thấy đơn đặt sân"
            );
        }

        String savedOption = "DEPOSIT".equals(payment.getPaymentType())
                ? "DEPOSIT_20_PERCENT"
                : "FULL".equals(payment.getPaymentType()) ? "FULL_PAYMENT" : null;

        if (!Objects.equals(savedOption, requestedOption)) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "IDEMPOTENCY_KEY_CONFLICT",
                    "Idempotency-Key đã được sử dụng cho hình thức thanh toán khác"
            );
        }

        return new CreationResult(
                CustomerPaymentResponse.from(payment, booking),
                true
        );
    }

    private User authenticateCustomerOnly(String authorizationHeader, String forbiddenMessage) {
        User customer = authHelper.authenticateCustomer(authorizationHeader);
        if (customer.getRoles() == null || !customer.getRoles().contains("CUSTOMER")) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN_CUSTOMER_ONLY",
                    forbiddenMessage
            );
        }
        return customer;
    }

    private void validateObjectId(String id, String message) {
        if (id == null || !org.bson.types.ObjectId.isValid(id)) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    message
            );
        }
    }

    private void validateIdempotencyKey(String key) {
        if (key == null || !key.matches("[A-Za-z0-9._:-]{1,128}")) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key không hợp lệ hoặc chưa được cung cấp"
            );
        }
    }

    private String validatePaymentOption(CreateCustomerPaymentRequest request) {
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

    private void validateTrustedConfirmation(TrustedPaymentConfirmation confirmation) {
        if (confirmation == null
                || confirmation.paymentId() == null
                || !org.bson.types.ObjectId.isValid(confirmation.paymentId())
                || confirmation.provider() == null || confirmation.provider().isBlank()
                || confirmation.transactionCode() == null || confirmation.transactionCode().isBlank()
                || confirmation.providerEventId() == null || confirmation.providerEventId().isBlank()
                || confirmation.amount() == null || confirmation.amount().compareTo(BigDecimal.ZERO) <= 0
                || !"VND".equals(confirmation.currency())
                || confirmation.paidAt() == null) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PAYMENT_CONFIRMATION",
                    "Thông tin xác nhận giao dịch không hợp lệ"
            );
        }
    }

    private String generatePaymentId(String customerId, String bookingId, String key) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(
                    ("payment:" + customerId + ":" + bookingId + ":" + key)
                            .getBytes(StandardCharsets.UTF_8)
            );
            return HexFormat.of().formatHex(hash).substring(0, 24);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private Instant nextDistinctMillis(Instant now, Instant previousUpdatedAt) {
        long nowMillis = now.toEpochMilli();
        long prevMillis = previousUpdatedAt != null ? previousUpdatedAt.toEpochMilli() : -1L;
        return nowMillis > prevMillis
                ? Instant.ofEpochMilli(nowMillis)
                : Instant.ofEpochMilli(prevMillis + 1);
    }

    private void verifyTransactionSupport() {
        Document hello = mongoTemplate.executeCommand(new Document("hello", 1));
        boolean supportsTransactions =
                hello.getString("setName") != null
                || "isdbgrid".equals(hello.getString("msg"));

        if (!supportsTransactions) {
            throw new AppException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "TRANSACTION_NOT_AVAILABLE",
                    "Database chưa hỗ trợ transaction để xử lý giao dịch thanh toán an toàn"
            );
        }
    }

    private void verifyPaymentConfirmationIndexes() {
        boolean hasTxnIndex = false;
        boolean hasEventIndex = false;

        for (Document index : mongoTemplate.getCollection("payments").listIndexes()) {
            if (!Boolean.TRUE.equals(index.get("unique"))) {
                continue;
            }
            Document key = index.get("key", Document.class);
            Document partialFilter = index.get("partialFilterExpression", Document.class);
            if (key == null || partialFilter == null) {
                continue;
            }
            if (new Document("transactionCode", 1).equals(key)
                    && hasStringTypeFilter(partialFilter, "transactionCode")) {
                hasTxnIndex = true;
            }
            if (new Document("providerEventId", 1).equals(key)
                    && hasStringTypeFilter(partialFilter, "providerEventId")) {
                hasEventIndex = true;
            }
        }

        if (!hasTxnIndex || !hasEventIndex) {
            throw new AppException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "PAYMENT_INDEX_NOT_AVAILABLE",
                    "Database chưa có đủ unique partial index cho giao dịch thanh toán"
            );
        }
    }

    private boolean hasStringTypeFilter(Document partialFilter, String field) {
        if (partialFilter.size() != 1) {
            return false;
        }
        Document fieldFilter = partialFilter.get(field, Document.class);
        return fieldFilter != null
                && fieldFilter.size() == 1
                && "string".equals(fieldFilter.get("$type"));
    }

    private MongoException findMongoException(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof MongoException mongoError) {
                return mongoError;
            }
            current = current.getCause();
        }
        return null;
    }

    private void pauseBeforeRetry(int attempt) {
        try {
            Thread.sleep(15L * attempt);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private AppException transactionUnavailable() {
        return new AppException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "PAYMENT_TRANSACTION_UNAVAILABLE",
                "Chưa thể xác nhận kết quả giao dịch thanh toán. Vui lòng thử lại với cùng Idempotency-Key"
        );
    }
}

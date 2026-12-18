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
import com.example.backend.services.CustomerPaymentTransactionService.CreationResult;
import com.example.backend.services.CustomerPaymentTransactionService.InternalConfirmationResult;
import com.example.backend.services.CustomerPaymentTransactionService.TrustedPaymentConfirmation;
import com.mongodb.MongoException;
import com.mongodb.client.ListIndexesIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoCursor;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerPaymentTransactionServiceTest {

    private AuthHelper authHelper;
    private BookingRepository bookingRepository;
    private BookingSlotRepository bookingSlotRepository;
    private PaymentRepository paymentRepository;
    private MongoDatabaseFactory mongoDatabaseFactory;
    private MongoTemplate mongoTemplate;

    private CustomerPaymentTransactionService service;

    private static final String TOKEN = "Bearer customer-token";
    private static final String KEY = "pay-key-001";
    private static final String CUSTOMER_ID = "690100000000000000000001";
    private static final String OTHER_CUSTOMER_ID = "690100000000000000000099";
    private static final String FACILITY_ID = "690100000000000000000002";
    private static final String COURT_ID = "690100000000000000000003";
    private static final String BOOKING_ID = "690100000000000000000010";
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private LocalDate futureDate;
    private Instant now;

    @BeforeEach
    void setUp() {
        authHelper = mock(AuthHelper.class);
        bookingRepository = mock(BookingRepository.class);
        bookingSlotRepository = mock(BookingSlotRepository.class);
        paymentRepository = mock(PaymentRepository.class);
        mongoDatabaseFactory = mock(MongoDatabaseFactory.class);
        mongoTemplate = mock(MongoTemplate.class);

        CustomerBookingReservationService reservationService =
                new CustomerBookingReservationService(
                        authHelper,
                        mock(CustomerBookingService.class),
                        mongoDatabaseFactory,
                        mongoTemplate
                );

        CustomerPaymentService customerPaymentService =
                new CustomerPaymentService(
                        authHelper,
                        bookingRepository,
                        bookingSlotRepository,
                        paymentRepository,
                        reservationService
                );

        service = new CustomerPaymentTransactionService(
                authHelper,
                customerPaymentService,
                reservationService,
                bookingRepository,
                bookingSlotRepository,
                paymentRepository,
                mongoDatabaseFactory,
                mongoTemplate
        );

        futureDate = LocalDate.now(ZONE).plusDays(2);
        now = Instant.now();

        mockCustomer(List.of("CUSTOMER"));
    }

    private void mockCustomer(List<String> roles) {
        User user = User.builder()
                .id(CUSTOMER_ID)
                .status("ACTIVE")
                .roles(roles)
                .build();
        when(authHelper.authenticateCustomer(TOKEN)).thenReturn(user);
    }

    private String expectedPaymentId(String key) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256")
                .digest(("payment:" + CUSTOMER_ID + ":" + BOOKING_ID + ":" + key)
                        .getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(hash).substring(0, 24);
    }

    private Booking validBooking() {
        Instant startAt = OffsetDateTime.parse(futureDate + "T08:00:00+07:00").toInstant();
        Instant endAt = OffsetDateTime.parse(futureDate + "T09:00:00+07:00").toInstant();

        BookingItem item = BookingItem.builder()
                .bookingDate(futureDate.toString())
                .startAt(startAt)
                .endAt(endAt)
                .durationMinutes(60)
                .unitPrice(BigDecimal.valueOf(1000000))
                .amount(BigDecimal.valueOf(1000000))
                .build();

        PriceDetails price = PriceDetails.builder()
                .originalAmount(BigDecimal.valueOf(1000000))
                .depositRequired(BigDecimal.valueOf(200000))
                .paidAmount(BigDecimal.ZERO)
                .remainingAmount(BigDecimal.valueOf(1000000))
                .currency("VND")
                .build();

        return Booking.builder()
                .id(BOOKING_ID)
                .bookingCode("SB-PAY-001")
                .customerId(CUSTOMER_ID)
                .facilityId(FACILITY_ID)
                .courtId(COURT_ID)
                .items(List.of(item))
                .totalDurationMinutes(60)
                .priceDetails(price)
                .paymentOption("DEPOSIT_20_PERCENT")
                .status("PENDING_PAYMENT")
                .paymentStatus("UNPAID")
                .holdExpiresAt(now.plusSeconds(3600))
                .cancellationDeadline(now.plusSeconds(86400))
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    // UT01: Kiem tra Idempotency-Key va paymentOption bat buoc
    @Test
    void testInvalidIdempotencyKeyOrPaymentOption() {
        for (String badKey : List.of("", "bad key", "x".repeat(129))) {
            AppException ex = assertThrows(
                    AppException.class,
                    () -> service.createPayment(
                            TOKEN,
                            BOOKING_ID,
                            badKey,
                            new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
                    )
            );
            assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
            assertEquals("INVALID_IDEMPOTENCY_KEY", ex.getErrorCode());
        }

        AppException missingOption = assertThrows(
                AppException.class,
                () -> service.createPayment(TOKEN, BOOKING_ID, KEY, new CreateCustomerPaymentRequest(null))
        );
        assertEquals(HttpStatus.BAD_REQUEST, missingOption.getStatus());
        assertEquals("VALIDATION_ERROR", missingOption.getErrorCode());
        verifyNoInteractions(mongoTemplate, paymentRepository, bookingRepository);
    }

    // UT02: Khong cho phep tai khoan khong co role CUSTOMER
    @Test
    void testForbiddenNonCustomer() {
        mockCustomer(List.of("OWNER"));

        AppException ex = assertThrows(
                AppException.class,
                () -> service.createPayment(
                        TOKEN,
                        BOOKING_ID,
                        KEY,
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
                )
        );
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("FORBIDDEN_CUSTOMER_ONLY", ex.getErrorCode());
        verifyNoInteractions(mongoTemplate, paymentRepository, bookingRepository);
    }

    // UT03: Database Standalone (khong co Replica Set) van tao payment an toan bang khoa dieu kien Booking
    @Test
    void testStandaloneMongoFallbackWithoutTransaction() throws Exception {
        String paymentId = expectedPaymentId(KEY);
        Booking booking = validBooking();
        BookingItem item = booking.getItems().get(0);
        com.example.backend.models.BookingSlot holdSlot = com.example.backend.models.BookingSlot.builder()
                .bookingId(BOOKING_ID)
                .courtId(COURT_ID)
                .slotDate(item.getBookingDate())
                .startAt(item.getStartAt())
                .endAt(item.getEndAt())
                .status("HOLD")
                .expiresAt(booking.getHoldExpiresAt())
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.empty());
        when(paymentRepository.findByBookingIdOrderByCreatedAtDesc(BOOKING_ID)).thenReturn(List.of());
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingSlotRepository.findByBookingId(BOOKING_ID)).thenReturn(List.of(holdSlot));
        when(mongoTemplate.executeCommand(new Document("hello", 1)))
                .thenReturn(new Document("isWritablePrimary", true));
        when(mongoTemplate.findById(paymentId, Payment.class)).thenReturn(null);
        when(mongoTemplate.findById(BOOKING_ID, Booking.class)).thenReturn(booking);
        when(mongoTemplate.findAndModify(any(), any(), any(), eq(Booking.class))).thenReturn(booking);

        CreationResult result = service.createPayment(
                TOKEN,
                BOOKING_ID,
                KEY,
                new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
        );

        assertFalse(result.replayed());
        assertEquals(paymentId, result.payment().paymentId());
        verifyNoInteractions(mongoDatabaseFactory);
        verify(mongoTemplate).insert(any(Payment.class));
    }

    // UT04: Replay cung Idempotency-Key va cung paymentOption -> tra ve HTTP 200 (replayed = true)
    @Test
    void testReplaySameKeyAndSameOption() throws Exception {
        String paymentId = expectedPaymentId(KEY);
        Booking booking = validBooking();
        Payment existing = Payment.builder()
                .id(paymentId)
                .bookingId(BOOKING_ID)
                .customerId(CUSTOMER_ID)
                .paymentType("DEPOSIT")
                .amount(BigDecimal.valueOf(200000))
                .currency("VND")
                .method("ONLINE")
                .status("PENDING")
                .createdAt(now)
                .updatedAt(now)
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(existing));
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        CreationResult result = service.createPayment(
                TOKEN,
                BOOKING_ID,
                KEY,
                new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
        );

        assertTrue(result.replayed());
        assertEquals(paymentId, result.payment().paymentId());
        assertEquals("DEPOSIT_20_PERCENT", result.payment().paymentOption());
        assertEquals("PENDING", result.payment().status());
        assertEquals(0, BigDecimal.valueOf(800000).compareTo(result.payment().projectedRemainingAmount()));
        verifyNoInteractions(mongoDatabaseFactory, mongoTemplate);
    }

    // UT05: Replay cung Idempotency-Key nhung khac paymentOption -> 409 IDEMPOTENCY_KEY_CONFLICT
    @Test
    void testReplaySameKeyDifferentOptionConflict() throws Exception {
        String paymentId = expectedPaymentId(KEY);
        Booking booking = validBooking();
        Payment existing = Payment.builder()
                .id(paymentId)
                .bookingId(BOOKING_ID)
                .customerId(CUSTOMER_ID)
                .paymentType("DEPOSIT")
                .amount(BigDecimal.valueOf(200000))
                .currency("VND")
                .method("ONLINE")
                .status("PENDING")
                .createdAt(now)
                .updatedAt(now)
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(existing));
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        AppException ex = assertThrows(
                AppException.class,
                () -> service.createPayment(
                        TOKEN,
                        BOOKING_ID,
                        KEY,
                        new CreateCustomerPaymentRequest("FULL_PAYMENT")
                )
        );
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("IDEMPOTENCY_KEY_CONFLICT", ex.getErrorCode());
        verifyNoInteractions(mongoDatabaseFactory, mongoTemplate);
    }

    // UT06: Doc chi tiet va danh sach payment kiem tra quyen so huu
    @Test
    void testReadPaymentsOwnershipAndSuccess() {
        String paymentId = new ObjectId().toHexString();
        Booking booking = validBooking();
        Payment payment = Payment.builder()
                .id(paymentId)
                .bookingId(BOOKING_ID)
                .customerId(CUSTOMER_ID)
                .paymentType("FULL")
                .amount(BigDecimal.valueOf(1000000))
                .currency("VND")
                .method("ONLINE")
                .status("PENDING")
                .createdAt(now)
                .updatedAt(now)
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(paymentRepository.findByBookingIdOrderByCreatedAtDesc(BOOKING_ID))
                .thenReturn(List.of(payment));

        CustomerPaymentResponse single = service.getMyPayment(TOKEN, paymentId);
        assertEquals(paymentId, single.paymentId());
        assertEquals("FULL_PAYMENT", single.paymentOption());
        assertEquals(0, BigDecimal.ZERO.compareTo(single.projectedRemainingAmount()));

        List<CustomerPaymentResponse> list = service.getMyBookingPayments(TOKEN, BOOKING_ID);
        assertEquals(1, list.size());
        assertEquals(paymentId, list.get(0).paymentId());

        // Khong cho khach hang khac doc giao dich
        Payment otherPayment = Payment.builder()
                .id(paymentId)
                .bookingId(BOOKING_ID)
                .customerId(OTHER_CUSTOMER_ID)
                .build();
        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(otherPayment));

        AppException otherPaymentEx = assertThrows(
                AppException.class,
                () -> service.getMyPayment(TOKEN, paymentId)
        );
        assertEquals(HttpStatus.NOT_FOUND, otherPaymentEx.getStatus());
        assertEquals("PAYMENT_NOT_FOUND", otherPaymentEx.getErrorCode());

        Booking otherBooking = validBooking();
        otherBooking.setCustomerId(OTHER_CUSTOMER_ID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(otherBooking));

        AppException otherBookingEx = assertThrows(
                AppException.class,
                () -> service.getMyBookingPayments(TOKEN, BOOKING_ID)
        );
        assertEquals(HttpStatus.NOT_FOUND, otherBookingEx.getStatus());
        assertEquals("BOOKING_NOT_FOUND", otherBookingEx.getErrorCode());
    }

    // UT07: Xac nhan noi bo yeu cau du lieu tin cay va unique partial index tren payments
    @Test
    @SuppressWarnings("unchecked")
    void testInternalConfirmationRequiresValidPayloadAndPaymentIndexes() {
        String paymentId = new ObjectId().toHexString();

        AppException badConfirmation = assertThrows(
                AppException.class,
                () -> service.confirmVerifiedPayment(new TrustedPaymentConfirmation(
                        paymentId,
                        "DEMO",
                        "",
                        "evt-001",
                        BigDecimal.valueOf(200000),
                        "VND",
                        now
                ))
        );
        assertEquals(HttpStatus.BAD_REQUEST, badConfirmation.getStatus());
        assertEquals("INVALID_PAYMENT_CONFIRMATION", badConfirmation.getErrorCode());

        when(mongoTemplate.executeCommand(new Document("hello", 1)))
                .thenReturn(new Document("setName", "rs0"));

        MongoCollection<Document> collection = mock(MongoCollection.class);
        ListIndexesIterable<Document> indexes = mock(ListIndexesIterable.class);
        MongoCursor<Document> cursor = mock(MongoCursor.class);

        when(mongoTemplate.getCollection("payments")).thenReturn(collection);
        when(collection.listIndexes()).thenReturn(indexes);
        when(indexes.iterator()).thenReturn(cursor);
        when(cursor.hasNext()).thenReturn(false);

        AppException missingIndexes = assertThrows(
                AppException.class,
                () -> service.confirmVerifiedPayment(new TrustedPaymentConfirmation(
                        paymentId,
                        "TRUSTED_GATEWAY",
                        "TXN-001",
                        "EVT-001",
                        BigDecimal.valueOf(200000),
                        "VND",
                        now
                ))
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, missingIndexes.getStatus());
        assertEquals("PAYMENT_INDEX_NOT_AVAILABLE", missingIndexes.getErrorCode());
    }

    // UT08: Replay su kien xac nhan phai khop day du paymentId, provider, transactionCode, providerEventId, amount, currency
    @Test
    @SuppressWarnings("unchecked")
    void testReplayConfirmationValidatesAllSixFields() {
        String paymentId = new ObjectId().toHexString();
        stubValidConfirmationEnvironment();

        Payment existingPaid = Payment.builder()
                .id(paymentId)
                .bookingId(BOOKING_ID)
                .customerId(CUSTOMER_ID)
                .paymentType("DEPOSIT")
                .amount(BigDecimal.valueOf(200000))
                .currency("VND")
                .provider("TRUSTED_GATEWAY")
                .transactionCode("TXN-001")
                .providerEventId("EVT-001")
                .status("PAID")
                .paidAt(now)
                .createdAt(now)
                .updatedAt(now)
                .build();

        when(mongoTemplate.findOne(
                Query.query(Criteria.where("providerEventId").is("EVT-001")),
                Payment.class
        )).thenReturn(existingPaid);
        when(mongoTemplate.findById(BOOKING_ID, Booking.class)).thenReturn(validBooking());

        InternalConfirmationResult replayOk = service.confirmVerifiedPayment(new TrustedPaymentConfirmation(
                paymentId,
                "TRUSTED_GATEWAY",
                "TXN-001",
                "EVT-001",
                BigDecimal.valueOf(200000),
                "VND",
                now
        ));
        assertTrue(replayOk.duplicateEvent());
        assertTrue(replayOk.confirmed());

        // Sai provider / transactionCode / amount / paymentId -> 409 DUPLICATE_PROVIDER_EVENT
        List<TrustedPaymentConfirmation> mismatchedCases = List.of(
                new TrustedPaymentConfirmation(new ObjectId().toHexString(), "TRUSTED_GATEWAY", "TXN-001", "EVT-001", BigDecimal.valueOf(200000), "VND", now),
                new TrustedPaymentConfirmation(paymentId, "OTHER_PROVIDER", "TXN-001", "EVT-001", BigDecimal.valueOf(200000), "VND", now),
                new TrustedPaymentConfirmation(paymentId, "TRUSTED_GATEWAY", "TXN-OTHER", "EVT-001", BigDecimal.valueOf(200000), "VND", now),
                new TrustedPaymentConfirmation(paymentId, "TRUSTED_GATEWAY", "TXN-001", "EVT-001", BigDecimal.valueOf(999999), "VND", now)
        );
        for (TrustedPaymentConfirmation mismatch : mismatchedCases) {
            AppException ex = assertThrows(AppException.class, () -> service.confirmVerifiedPayment(mismatch));
            assertEquals(HttpStatus.CONFLICT, ex.getStatus());
            assertEquals("DUPLICATE_PROVIDER_EVENT", ex.getErrorCode());
        }
    }

    // UT09: Xu ly an toan DuplicateKeyException va UnknownTransactionCommitResult trong xac nhan
    @Test
    @SuppressWarnings("unchecked")
    void testConfirmHandlesDuplicateKeyAndUnknownTransactionCommitResult() {
        String paymentId = new ObjectId().toHexString();
        stubValidConfirmationEnvironment();
        TrustedPaymentConfirmation confirmation = new TrustedPaymentConfirmation(
                paymentId,
                "TRUSTED_GATEWAY",
                "TXN-DUP",
                "EVT-UNKNOWN",
                BigDecimal.valueOf(200000),
                "VND",
                now
        );

        when(mongoTemplate.findOne(
                Query.query(Criteria.where("providerEventId").is("EVT-UNKNOWN")),
                Payment.class
        )).thenReturn(null).thenReturn(null);

        // UnknownTransactionCommitResult khi chua thay du lieu -> 503 PAYMENT_TRANSACTION_UNAVAILABLE
        MongoException unknownCommit = new MongoException("commit uncertain");
        unknownCommit.addLabel("UnknownTransactionCommitResult");
        when(mongoDatabaseFactory.getSession(any())).thenThrow(unknownCommit);

        AppException unavailable = assertThrows(
                AppException.class,
                () -> service.confirmVerifiedPayment(confirmation)
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, unavailable.getStatus());
        assertEquals("PAYMENT_TRANSACTION_UNAVAILABLE", unavailable.getErrorCode());

        // UnknownTransactionCommitResult nhung da commit trong DB -> replay an toan
        Payment committed = Payment.builder()
                .id(paymentId)
                .bookingId(BOOKING_ID)
                .customerId(CUSTOMER_ID)
                .paymentType("DEPOSIT")
                .amount(BigDecimal.valueOf(200000))
                .currency("VND")
                .provider("TRUSTED_GATEWAY")
                .transactionCode("TXN-DUP")
                .providerEventId("EVT-UNKNOWN")
                .status("PAID")
                .paidAt(now)
                .build();
        when(mongoTemplate.findOne(
                Query.query(Criteria.where("providerEventId").is("EVT-UNKNOWN")),
                Payment.class
        )).thenReturn(null).thenReturn(committed);
        when(mongoTemplate.findById(BOOKING_ID, Booking.class)).thenReturn(validBooking());

        InternalConfirmationResult recovered = service.confirmVerifiedPayment(confirmation);
        assertTrue(recovered.duplicateEvent());
        assertTrue(recovered.confirmed());

        // DuplicateKeyException do trung transactionCode -> 409 DUPLICATE_TRANSACTION_CODE
        reset(mongoDatabaseFactory);
        when(mongoTemplate.findOne(
                Query.query(Criteria.where("providerEventId").is("EVT-UNKNOWN")),
                Payment.class
        )).thenReturn(null).thenReturn(null);
        when(mongoDatabaseFactory.getSession(any())).thenThrow(new DuplicateKeyException("dup txnCode"));

        AppException dupTxn = assertThrows(
                AppException.class,
                () -> service.confirmVerifiedPayment(confirmation)
        );
        assertEquals(HttpStatus.CONFLICT, dupTxn.getStatus());
        assertEquals("DUPLICATE_TRANSACTION_CODE", dupTxn.getErrorCode());
    }

    @SuppressWarnings("unchecked")
    private void stubValidConfirmationEnvironment() {
        when(mongoTemplate.executeCommand(new Document("hello", 1)))
                .thenReturn(new Document("setName", "rs0"));

        MongoCollection<Document> collection = mock(MongoCollection.class);
        ListIndexesIterable<Document> indexes = mock(ListIndexesIterable.class);

        Document txnIdx = new Document("unique", true)
                .append("key", new Document("transactionCode", 1))
                .append("partialFilterExpression", new Document("transactionCode", new Document("$type", "string")));
        Document evtIdx = new Document("unique", true)
                .append("key", new Document("providerEventId", 1))
                .append("partialFilterExpression", new Document("providerEventId", new Document("$type", "string")));

        when(mongoTemplate.getCollection("payments")).thenReturn(collection);
        when(collection.listIndexes()).thenReturn(indexes);
        when(indexes.iterator()).thenAnswer(invocation -> {
            MongoCursor<Document> cursor = mock(MongoCursor.class);
            java.util.Iterator<Document> it = List.of(txnIdx, evtIdx).iterator();
            when(cursor.hasNext()).thenAnswer(i -> it.hasNext());
            when(cursor.next()).thenAnswer(i -> it.next());
            return cursor;
        });
    }
}

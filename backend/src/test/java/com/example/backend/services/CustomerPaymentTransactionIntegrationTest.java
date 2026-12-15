package com.example.backend.services;

import com.example.backend.dtos.booking.CreateCustomerBookingRequest;
import com.example.backend.dtos.booking.CreateCustomerBookingRequest.BookingItemRequest;
import com.example.backend.dtos.payment.CreateCustomerPaymentRequest;
import com.example.backend.dtos.payment.CustomerPaymentResponse;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Booking;
import com.example.backend.models.BookingSlot;
import com.example.backend.models.Court;
import com.example.backend.models.Payment;
import com.example.backend.models.User;
import com.example.backend.repositories.BookingRepository;
import com.example.backend.repositories.BookingSlotRepository;
import com.example.backend.repositories.CourtRepository;
import com.example.backend.repositories.PaymentRepository;
import com.example.backend.security.AuthHelper;
import com.example.backend.services.CustomerBookingReservationService.CreationResult;
import com.example.backend.services.CustomerPaymentTransactionService.TrustedPaymentConfirmation;
import com.example.backend.services.PublicCourtAvailabilityService.AvailabilitySlotView;
import com.example.backend.services.PublicCourtAvailabilityService.AvailabilityView;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import com.example.backend.models.Facility;
import com.example.backend.repositories.FacilityRepository;
import com.example.backend.repositories.UserRepository;
import com.example.backend.security.JwtUtil;
import com.example.backend.dtos.booking.OwnerBookingDto;

import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.mongodb.repository.support.MongoRepositoryFactory;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(
        named = "RUN_PAYMENT_INTEGRATION_TESTS",
        matches = "true"
)
class CustomerPaymentTransactionIntegrationTest {

    private MongoClient mongoClient;
    private MongoTemplate mongoTemplate;
    private SimpleMongoClientDatabaseFactory factory;
    private String databaseName;

    private CustomerBookingReservationService reservationService;
    private CustomerPaymentTransactionService paymentTransactionService;
    private BookingRepository bookingRepository;
    private BookingSlotRepository bookingSlotRepository;
    private PaymentRepository paymentRepository;

    private static final String CUSTOMER_TOKEN = "Bearer customer-it-token";
    private static final String OTHER_TOKEN = "Bearer other-it-token";
    private static final String OWNER_TOKEN = "Bearer owner-it-token";

    private static final String CUSTOMER_ID = "690200000000000000000001";
    private static final String OTHER_CUSTOMER_ID = "690200000000000000000099";
    private static final String OWNER_ID = "690200000000000000000088";
    private static final String COURT_ID = "690200000000000000000002";
    private static final String FACILITY_ID = "690200000000000000000003";
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private LocalDate date;

    @BeforeEach
    void setUp() {
        databaseName = "sportbooking_it_payment_"
                + UUID.randomUUID().toString().replace("-", "");

        mongoClient = MongoClients.create(
                "mongodb://localhost:27017/?replicaSet=rs0&serverSelectionTimeoutMS=5000"
        );

        factory = new SimpleMongoClientDatabaseFactory(mongoClient, databaseName);
        mongoTemplate = new MongoTemplate(factory);

        mongoTemplate.createCollection(Booking.class);
        mongoTemplate.createCollection(BookingSlot.class);
        mongoTemplate.createCollection(Payment.class);

        // Unique partial index cho booking_slots theo HuongdantaoDB.md
        mongoTemplate.getCollection("booking_slots").createIndex(
                Indexes.ascending("courtId", "slotDate", "startAt"),
                new IndexOptions()
                        .unique(true)
                        .partialFilterExpression(Filters.in("status", "HOLD", "BOOKED"))
        );

        // Unique partial index cho payments theo HuongdantaoDB.md
        mongoTemplate.getCollection("payments").createIndex(
                Indexes.ascending("transactionCode"),
                new IndexOptions()
                        .unique(true)
                        .partialFilterExpression(
                                Filters.eq("transactionCode", new Document("$type", "string"))
                        )
        );
        mongoTemplate.getCollection("payments").createIndex(
                Indexes.ascending("providerEventId"),
                new IndexOptions()
                        .unique(true)
                        .partialFilterExpression(
                                Filters.eq("providerEventId", new Document("$type", "string"))
                        )
        );

        date = LocalDate.now(ZONE).plusDays(3);

        AuthHelper authHelper = mock(AuthHelper.class);
        when(authHelper.authenticateCustomer(CUSTOMER_TOKEN)).thenReturn(
                User.builder().id(CUSTOMER_ID).status("ACTIVE").roles(List.of("CUSTOMER")).build()
        );
        when(authHelper.authenticateCustomer(OTHER_TOKEN)).thenReturn(
                User.builder().id(OTHER_CUSTOMER_ID).status("ACTIVE").roles(List.of("CUSTOMER")).build()
        );
        when(authHelper.authenticateCustomer(OWNER_TOKEN)).thenReturn(
                User.builder().id(OWNER_ID).status("ACTIVE").roles(List.of("OWNER")).build()
        );

        CourtRepository courtRepository = mock(CourtRepository.class);
        when(courtRepository.findById(COURT_ID)).thenReturn(Optional.of(
                Court.builder()
                        .id(COURT_ID)
                        .facilityId(FACILITY_ID)
                        .name("San kiem thu thanh toan")
                        .status("AVAILABLE")
                        .build()
        ));

        PublicCourtAvailabilityService availabilityService = mock(PublicCourtAvailabilityService.class);
        when(availabilityService.getAvailability(COURT_ID, date.toString())).thenReturn(
                new AvailabilityView(
                        COURT_ID,
                        date.toString(),
                        ZONE.getId(),
                        List.of(
                                slot("08:00", "09:00", 400000),
                                slot("09:00", "10:00", 600000),
                                slot("10:00", "11:00", 500000)
                        )
                )
        );

        CustomerBookingService bookingService = new CustomerBookingService(
                authHelper,
                courtRepository,
                availabilityService
        );

        reservationService = new CustomerBookingReservationService(
                authHelper,
                bookingService,
                factory,
                mongoTemplate
        );

        MongoRepositoryFactory repositoryFactory = new MongoRepositoryFactory(mongoTemplate);
        bookingRepository = repositoryFactory.getRepository(BookingRepository.class);
        bookingSlotRepository = repositoryFactory.getRepository(BookingSlotRepository.class);
        paymentRepository = repositoryFactory.getRepository(PaymentRepository.class);

        CustomerPaymentService customerPaymentService = new CustomerPaymentService(
                authHelper,
                bookingRepository,
                bookingSlotRepository,
                paymentRepository,
                reservationService
        );

        paymentTransactionService = new CustomerPaymentTransactionService(
                authHelper,
                customerPaymentService,
                reservationService,
                bookingRepository,
                bookingSlotRepository,
                paymentRepository,
                factory,
                mongoTemplate
        );
    }

    @AfterEach
    void tearDown() {
        if (mongoClient != null) {
            try {
                if (databaseName != null
                        && databaseName.matches("sportbooking_it_payment_[0-9a-f]{32}")) {
                    mongoClient.getDatabase(databaseName).drop();
                }
            } finally {
                mongoClient.close();
            }
        }
    }

    private String dateTime(String time) {
        return date + "T" + time + ":00+07:00";
    }

    private AvailabilitySlotView slot(String start, String end, long price) {
        return new AvailabilitySlotView(
                date + "_" + start,
                start,
                end,
                dateTime(start),
                dateTime(end),
                start + " - " + end,
                BigDecimal.valueOf(price),
                "VND",
                "AVAILABLE",
                "AVAILABLE",
                null
        );
    }

    private CreationResult createDefaultBooking(String bookingKey) {
        CreateCustomerBookingRequest bookingRequest = new CreateCustomerBookingRequest(
                COURT_ID,
                List.of(
                        new BookingItemRequest(date.toString(), dateTime("08:00"), dateTime("09:00")),
                        new BookingItemRequest(date.toString(), dateTime("09:00"), dateTime("10:00"))
                ),
                null,
                "Payment integration test"
        );
        return reservationService.createBooking(CUSTOMER_TOKEN, bookingKey, bookingRequest);
    }

    // IT01: Tao Payment PENDING dat coc 20%, khong thay doi trang thai Booking/BookingSlot
    @Test
    void testCreateDepositPaymentPendingDoesNotMutateBookingOrSlots() {
        String bookingId = createDefaultBooking("bk-it-01").booking().bookingId();

        var result = paymentTransactionService.createPayment(
                CUSTOMER_TOKEN,
                bookingId,
                "pay-it-01",
                new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
        );

        assertFalse(result.replayed());
        assertEquals("PENDING", result.payment().status());
        assertEquals("DEPOSIT", result.payment().paymentType());
        assertEquals("DEPOSIT_20_PERCENT", result.payment().paymentOption());
        assertEquals(0, BigDecimal.valueOf(200000).compareTo(result.payment().amount()));
        assertEquals(0, BigDecimal.valueOf(800000).compareTo(result.payment().projectedRemainingAmount()));
        assertNull(result.payment().paidAt());
        assertNull(result.payment().transactionCode());

        Booking savedBooking = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals("PENDING_PAYMENT", savedBooking.getStatus());
        assertEquals("UNPAID", savedBooking.getPaymentStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(savedBooking.getPriceDetails().getPaidAmount()));
        assertEquals(0, BigDecimal.valueOf(1000000).compareTo(savedBooking.getPriceDetails().getRemainingAmount()));
        assertNotNull(savedBooking.getHoldExpiresAt());

        List<BookingSlot> slots = bookingSlotRepository.findByBookingId(bookingId);
        assertEquals(2, slots.size());
        assertTrue(slots.stream().allMatch(s -> "HOLD".equals(s.getStatus())));
    }

    // IT02: Tao Payment PENDING thanh toan 100%, giu nguyen booking.paymentOption va replay Idempotency-Key
    @Test
    void testCreateFullPaymentAndIdempotencyReplayAndConflict() {
        String bookingId = createDefaultBooking("bk-it-02").booking().bookingId();

        var first = paymentTransactionService.createPayment(
                CUSTOMER_TOKEN,
                bookingId,
                "pay-it-02",
                new CreateCustomerPaymentRequest("FULL_PAYMENT")
        );
        assertFalse(first.replayed());
        assertEquals("FULL", first.payment().paymentType());
        assertEquals(0, BigDecimal.valueOf(1000000).compareTo(first.payment().amount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(first.payment().projectedRemainingAmount()));

        Booking savedBooking = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals("DEPOSIT_20_PERCENT", savedBooking.getPaymentOption());

        // Replay cung key + cung option -> HTTP 200 (replayed = true), van chi co 1 payment
        var replay = paymentTransactionService.createPayment(
                CUSTOMER_TOKEN,
                bookingId,
                "pay-it-02",
                new CreateCustomerPaymentRequest("FULL_PAYMENT")
        );
        assertTrue(replay.replayed());
        assertEquals(first.payment().paymentId(), replay.payment().paymentId());
        assertEquals(1, paymentRepository.findByBookingIdOrderByCreatedAtDesc(bookingId).size());

        // Cung key nhung khac option -> 409 IDEMPOTENCY_KEY_CONFLICT
        AppException conflict = assertThrows(
                AppException.class,
                () -> paymentTransactionService.createPayment(
                        CUSTOMER_TOKEN,
                        bookingId,
                        "pay-it-02",
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
                )
        );
        assertEquals(HttpStatus.CONFLICT, conflict.getStatus());
        assertEquals("IDEMPOTENCY_KEY_CONFLICT", conflict.getErrorCode());
        assertEquals(1, paymentRepository.findByBookingIdOrderByCreatedAtDesc(bookingId).size());
    }

    // IT03: Hai request dong thoi CUNG Idempotency-Key -> chi tao 1 Payment
    @Test
    void testConcurrentSameIdempotencyKeyCreatesOnlyOnePayment() throws Exception {
        String bookingId = createDefaultBooking("bk-it-03").booking().bookingId();
        List<Object> results = runConcurrently(
                () -> paymentTransactionService.createPayment(
                        CUSTOMER_TOKEN,
                        bookingId,
                        "same-concurrent-key",
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
                ),
                () -> paymentTransactionService.createPayment(
                        CUSTOMER_TOKEN,
                        bookingId,
                        "same-concurrent-key",
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
                )
        );

        long successCount = results.stream()
                .filter(CustomerPaymentTransactionService.CreationResult.class::isInstance)
                .count();
        assertEquals(2, successCount);

        List<Payment> payments = paymentRepository.findByBookingIdOrderByCreatedAtDesc(bookingId);
        assertEquals(1, payments.size());
    }

    // IT04: Hai request dong thoi KHAC Idempotency-Key va KHAC paymentOption -> chi 1 thanh cong, 1 conflict
    @Test
    void testConcurrentDifferentKeysAndDifferentOptionsAllowsOnlyOne() throws Exception {
        String bookingId = createDefaultBooking("bk-it-04").booking().bookingId();
        List<Object> results = runConcurrently(
                () -> paymentTransactionService.createPayment(
                        CUSTOMER_TOKEN,
                        bookingId,
                        "concurrent-key-a",
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
                ),
                () -> paymentTransactionService.createPayment(
                        CUSTOMER_TOKEN,
                        bookingId,
                        "concurrent-key-b",
                        new CreateCustomerPaymentRequest("FULL_PAYMENT")
                )
        );

        long successCount = results.stream()
                .filter(CustomerPaymentTransactionService.CreationResult.class::isInstance)
                .count();
        long conflictCount = results.stream()
                .filter(AppException.class::isInstance)
                .map(AppException.class::cast)
                .filter(ex -> ex.getStatus() == HttpStatus.CONFLICT)
                .count();

        assertEquals(1, successCount);
        assertEquals(1, conflictCount);
        assertEquals(1, paymentRepository.findByBookingIdOrderByCreatedAtDesc(bookingId).size());
    }

    // IT05: Hai request dong thoi KHAC Idempotency-Key cung paymentOption -> chi 1 thanh cong
    @Test
    void testConcurrentDifferentKeysSameOptionAllowsOnlyOne() throws Exception {
        String bookingId = createDefaultBooking("bk-it-05").booking().bookingId();
        List<Object> results = runConcurrently(
                () -> paymentTransactionService.createPayment(
                        CUSTOMER_TOKEN,
                        bookingId,
                        "key-same-opt-1",
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
                ),
                () -> paymentTransactionService.createPayment(
                        CUSTOMER_TOKEN,
                        bookingId,
                        "key-same-opt-2",
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
                )
        );

        long successCount = results.stream()
                .filter(CustomerPaymentTransactionService.CreationResult.class::isInstance)
                .count();
        long pendingConflictCount = results.stream()
                .filter(AppException.class::isInstance)
                .map(AppException.class::cast)
                .filter(ex -> "PAYMENT_ALREADY_PENDING".equals(ex.getErrorCode()))
                .count();

        assertEquals(1, successCount);
        assertEquals(1, pendingConflictCount);
        assertEquals(1, paymentRepository.findByBookingIdOrderByCreatedAtDesc(bookingId).size());
    }

    // IT06: Kiem tra quyen so huu, role, booking het han va API doc khong lo giao dich
    @Test
    void testAuthorizationExpiredHoldAndReadOwnership() {
        String bookingId = createDefaultBooking("bk-it-06").booking().bookingId();
        var created = paymentTransactionService.createPayment(
                CUSTOMER_TOKEN,
                bookingId,
                "pay-it-06",
                new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
        );
        String paymentId = created.payment().paymentId();

        // Nguoi khac va OWNER khong co role CUSTOMER khong duoc tao hoac doc payment
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(
                AppException.class,
                () -> paymentTransactionService.createPayment(
                        OTHER_TOKEN,
                        bookingId,
                        "other-key",
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
                )
        ).getStatus());

        assertEquals(HttpStatus.FORBIDDEN, assertThrows(
                AppException.class,
                () -> paymentTransactionService.createPayment(
                        OWNER_TOKEN,
                        bookingId,
                        "owner-key",
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
                )
        ).getStatus());

        assertEquals(HttpStatus.NOT_FOUND, assertThrows(
                AppException.class,
                () -> paymentTransactionService.getMyPayment(OTHER_TOKEN, paymentId)
        ).getStatus());

        assertEquals(HttpStatus.NOT_FOUND, assertThrows(
                AppException.class,
                () -> paymentTransactionService.getMyBookingPayments(OTHER_TOKEN, bookingId)
        ).getStatus());

        // Tao booking moi o khung gio 10:00-11:00 va cho het han giu cho
        String expiredBookingId = reservationService.createBooking(
                CUSTOMER_TOKEN,
                "bk-it-06b",
                new CreateCustomerBookingRequest(
                        COURT_ID,
                        List.of(new BookingItemRequest(date.toString(), dateTime("10:00"), dateTime("11:00"))),
                        null,
                        "Expired hold test"
                )
        ).booking().bookingId();
        Instant past = Instant.now().minusSeconds(60);
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(expiredBookingId)),
                new Update().set("holdExpiresAt", past),
                Booking.class
        );
        AppException expiredEx = assertThrows(
                AppException.class,
                () -> paymentTransactionService.createPayment(
                        CUSTOMER_TOKEN,
                        expiredBookingId,
                        "pay-it-06b",
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
                )
        );
        assertEquals(HttpStatus.CONFLICT, expiredEx.getStatus());
        assertEquals("HOLD_EXPIRED", expiredEx.getErrorCode());
        assertTrue(paymentRepository.findByBookingIdOrderByCreatedAtDesc(expiredBookingId).isEmpty());
    }

    // IT07: Rollback khi slot khong con HOLD (sau khi findAndModify da cham vao Booking)
    @Test
    void testRollbackWhenSlotIsNotHold() {
        String bookingId = createDefaultBooking("bk-it-07").booking().bookingId();
        Instant originalUpdatedAt = bookingRepository.findById(bookingId).orElseThrow().getUpdatedAt();

        List<BookingSlot> slots = bookingSlotRepository.findByBookingId(bookingId);
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(slots.get(0).getId())),
                new Update().set("status", "RELEASED"),
                BookingSlot.class
        );

        AppException ex = assertThrows(
                AppException.class,
                () -> paymentTransactionService.createPayment(
                        CUSTOMER_TOKEN,
                        bookingId,
                        "pay-it-07",
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
                )
        );
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("BOOKING_SLOTS_NOT_AVAILABLE", ex.getErrorCode());

        assertTrue(paymentRepository.findByBookingIdOrderByCreatedAtDesc(bookingId).isEmpty());
        Booking afterRollback = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals(originalUpdatedAt.toEpochMilli(), afterRollback.getUpdatedAt().toEpochMilli());
    }

    // IT08: Xac nhan noi bo nguyen tu, idempotency su kien va thanh toan den muon
    @Test
    void testInternalConfirmationAtomicAndLatePaymentRefundPending() {
        // 1. Luong xac nhan dat coc 20% thanh cong
        String bookingId = createDefaultBooking("bk-it-08a").booking().bookingId();
        var created = paymentTransactionService.createPayment(
                CUSTOMER_TOKEN,
                bookingId,
                "pay-it-08a",
                new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
        );

        Instant paidAt = Instant.now();
        var confirmResult = paymentTransactionService.confirmVerifiedPayment(
                new TrustedPaymentConfirmation(
                        created.payment().paymentId(),
                        "TRUSTED_PROVIDER",
                        "TXN-IT-08A",
                        "EVT-IT-08A",
                        BigDecimal.valueOf(200000),
                        "VND",
                        paidAt
                )
        );

        assertTrue(confirmResult.confirmed());
        assertFalse(confirmResult.latePaymentRefundPending());
        assertFalse(confirmResult.duplicateEvent());

        Payment confirmedPayment = paymentRepository.findById(created.payment().paymentId()).orElseThrow();
        assertEquals("PAID", confirmedPayment.getStatus());

        Booking confirmedBooking = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals("CONFIRMED", confirmedBooking.getStatus());
        assertEquals("DEPOSIT_PAID", confirmedBooking.getPaymentStatus());
        assertEquals(0, BigDecimal.valueOf(200000).compareTo(confirmedBooking.getPriceDetails().getPaidAmount()));
        assertEquals(0, BigDecimal.valueOf(800000).compareTo(confirmedBooking.getPriceDetails().getRemainingAmount()));
        assertNull(confirmedBooking.getHoldExpiresAt());

        List<BookingSlot> confirmedSlots = bookingSlotRepository.findByBookingId(bookingId);
        assertTrue(confirmedSlots.stream().allMatch(s -> "BOOKED".equals(s.getStatus()) && s.getExpiresAt() == null));

        // Gui lap cung providerEventId -> idempotent
        var dupResult = paymentTransactionService.confirmVerifiedPayment(
                new TrustedPaymentConfirmation(
                        created.payment().paymentId(),
                        "TRUSTED_PROVIDER",
                        "TXN-IT-08A",
                        "EVT-IT-08A",
                        BigDecimal.valueOf(200000),
                        "VND",
                        paidAt
                )
        );
        assertTrue(dupResult.duplicateEvent());

        // Gui lap cung providerEventId nhung sai transactionCode -> 409 DUPLICATE_PROVIDER_EVENT
        assertEquals(HttpStatus.CONFLICT, assertThrows(
                AppException.class,
                () -> paymentTransactionService.confirmVerifiedPayment(
                        new TrustedPaymentConfirmation(
                                created.payment().paymentId(),
                                "TRUSTED_PROVIDER",
                                "TXN-IT-08A-TAMPERED",
                                "EVT-IT-08A",
                                BigDecimal.valueOf(200000),
                                "VND",
                                paidAt
                        )
                )
        ).getStatus());

        // Bao toan replay createBooking ban dau sau khi da thanh toan
        CreationResult replayedBooking = createDefaultBooking("bk-it-08a");
        assertTrue(replayedBooking.replayed());
        assertEquals("CONFIRMED", replayedBooking.booking().status());
    }

    // IT09: Thanh toan den muon khi booking het han giu cho -> Payment REFUND_PENDING, Booking/Slot khong CONFIRMED/BOOKED
    @Test
    void testLatePaymentMarksRefundPendingWithoutConfirmingBooking() {
        String bookingId = createDefaultBooking("bk-it-09").booking().bookingId();
        var created = paymentTransactionService.createPayment(
                CUSTOMER_TOKEN,
                bookingId,
                "pay-it-09",
                new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
        );

        // Gia lap hold da het han truoc khi webhook toi
        Instant expiredAt = Instant.now().minusSeconds(30);
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(bookingId)),
                new Update().set("holdExpiresAt", expiredAt),
                Booking.class
        );

        var lateResult = paymentTransactionService.confirmVerifiedPayment(
                new TrustedPaymentConfirmation(
                        created.payment().paymentId(),
                        "TRUSTED_PROVIDER",
                        "TXN-IT-09",
                        "EVT-IT-09",
                        BigDecimal.valueOf(200000),
                        "VND",
                        Instant.now()
                )
        );

        assertFalse(lateResult.confirmed());
        assertTrue(lateResult.latePaymentRefundPending());

        Payment payment = paymentRepository.findById(created.payment().paymentId()).orElseThrow();
        assertEquals("REFUND_PENDING", payment.getStatus());
        assertEquals("TXN-IT-09", payment.getTransactionCode());
        assertNotNull(payment.getFailureReason());

        Booking booking = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals("PENDING_PAYMENT", booking.getStatus());
        assertEquals("UNPAID", booking.getPaymentStatus());

        List<BookingSlot> slots = bookingSlotRepository.findByBookingId(bookingId);
        assertTrue(slots.stream().allMatch(s -> "HOLD".equals(s.getStatus())));
    }

    // IT10: Xac nhan FULL_PAYMENT va bao toan hinh thuc thanh toan ban dau
    @Test
    void testFullPaymentConfirmationAndInitialPaymentOption() {
        // Case A: Booking tao voi FULL_PAYMENT -> xac nhan FULL thanh cong
        CreationResult fullCreatedBooking = reservationService.createBooking(
                CUSTOMER_TOKEN,
                "bk-it-10-full",
                new CreateCustomerBookingRequest(
                        COURT_ID,
                        List.of(new BookingItemRequest(date.toString(), dateTime("10:00"), dateTime("11:00"))),
                        "FULL_PAYMENT",
                        "Full payment flow"
                )
        );
        String fullBookingId = fullCreatedBooking.booking().bookingId();
        var fullPayment = paymentTransactionService.createPayment(
                CUSTOMER_TOKEN,
                fullBookingId,
                "pay-it-10-full",
                new CreateCustomerPaymentRequest("FULL_PAYMENT")
        );

        var confirmedFull = paymentTransactionService.confirmVerifiedPayment(
                new TrustedPaymentConfirmation(
                        fullPayment.payment().paymentId(),
                        "TRUSTED_PROVIDER",
                        "TXN-IT-10-FULL",
                        "EVT-IT-10-FULL",
                        BigDecimal.valueOf(500000),
                        "VND",
                        Instant.now()
                )
        );
        assertTrue(confirmedFull.confirmed());
        Booking savedFullBooking = bookingRepository.findById(fullBookingId).orElseThrow();
        assertEquals("CONFIRMED", savedFullBooking.getStatus());
        assertEquals("PAID", savedFullBooking.getPaymentStatus());
        assertEquals("FULL_PAYMENT", savedFullBooking.getPaymentOption());
        assertEquals("FULL_PAYMENT", savedFullBooking.getInitialPaymentOption());
        assertEquals(0, BigDecimal.valueOf(500000).compareTo(savedFullBooking.getPriceDetails().getPaidAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(savedFullBooking.getPriceDetails().getRemainingAmount()));

        // Replay createBooking van hoat dong
        CreationResult replayFullBooking = reservationService.createBooking(
                CUSTOMER_TOKEN,
                "bk-it-10-full",
                new CreateCustomerBookingRequest(
                        COURT_ID,
                        List.of(new BookingItemRequest(date.toString(), dateTime("10:00"), dateTime("11:00"))),
                        "FULL_PAYMENT",
                        "Full payment flow"
                )
        );
        assertTrue(replayFullBooking.replayed());

        // Case B: Booking tao voi DEPOSIT_20_PERCENT nhung chon FULL_PAYMENT
        String depositBookingId = createDefaultBooking("bk-it-10-dep").booking().bookingId();
        var fullPaymentFromDeposit = paymentTransactionService.createPayment(
                CUSTOMER_TOKEN,
                depositBookingId,
                "pay-it-10-mismatch",
                new CreateCustomerPaymentRequest("FULL_PAYMENT")
        );
        String paymentId = fullPaymentFromDeposit.payment().paymentId();

        var simulated = paymentTransactionService.simulatePayment(CUSTOMER_TOKEN, paymentId);
        assertEquals("PAID", simulated.status());
        assertEquals("DEMO", simulated.provider());
        assertEquals("DEMO-TXN-" + paymentId, simulated.transactionCode());
        assertNotNull(simulated.paidAt());

        Booking savedBooking = bookingRepository.findById(depositBookingId).orElseThrow();
        assertEquals("CONFIRMED", savedBooking.getStatus());
        assertEquals("PAID", savedBooking.getPaymentStatus());
        assertEquals("DEPOSIT_20_PERCENT", savedBooking.getInitialPaymentOption());
        assertEquals("FULL_PAYMENT", savedBooking.getPaymentOption());
        assertEquals(0, BigDecimal.valueOf(1000000).compareTo(savedBooking.getPriceDetails().getPaidAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(savedBooking.getPriceDetails().getRemainingAmount()));
        assertNull(savedBooking.getHoldExpiresAt());

        List<BookingSlot> bookedSlots = bookingSlotRepository.findByBookingId(depositBookingId);
        assertEquals(2, bookedSlots.size());
        assertTrue(bookedSlots.stream().allMatch(s -> "BOOKED".equals(s.getStatus()) && s.getExpiresAt() == null));

        // Replay request tao booking ban dau phai thanh cong
        var replay = createDefaultBooking("bk-it-10-dep");
        assertTrue(replay.replayed());
        assertEquals(depositBookingId, replay.booking().bookingId());
        assertEquals("CONFIRMED", replay.booking().status());

        // Cung key nhung sua hinh thuc trong request goc phai bi tu choi
        AppException conflict = assertThrows(AppException.class, () -> reservationService.createBooking(
                CUSTOMER_TOKEN,
                "bk-it-10-dep",
                new CreateCustomerBookingRequest(
                        COURT_ID,
                        List.of(
                                new BookingItemRequest(date.toString(), dateTime("08:00"), dateTime("09:00")),
                                new BookingItemRequest(date.toString(), dateTime("09:00"), dateTime("10:00"))
                        ),
                        "FULL_PAYMENT",
                        "Payment integration test"
                )
        ));
        assertEquals(HttpStatus.CONFLICT, conflict.getStatus());
        assertEquals("IDEMPOTENCY_KEY_CONFLICT", conflict.getErrorCode());
        assertEquals(1, paymentRepository.findByBookingIdOrderByCreatedAtDesc(depositBookingId).size());
    }

    // IT11: Rollback da collection (payments, bookings, booking_slots) khi confirmVerifiedPayment that bai giua chung
    @Test
    void testRollbackAcrossAllThreeCollectionsDuringConfirmation() {
        String bookingId = createDefaultBooking("bk-it-11").booking().bookingId();
        var created = paymentTransactionService.createPayment(
                CUSTOMER_TOKEN,
                bookingId,
                "pay-it-11",
                new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
        );
        String paymentId = created.payment().paymentId();

        List<BookingSlot> originalSlots = bookingSlotRepository.findByBookingId(bookingId);
        // Tha 1 slot trong DB de updateMulti chi cap nhat duoc 1/2 slot, kich hoat rollback sau khi da ghi Payment & Booking
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(originalSlots.get(1).getId())),
                new Update().set("status", "RELEASED"),
                BookingSlot.class
        );

        // Dung stub BookingSlotRepository tra ve danh sach slot goc cho buoc kiem tra so bo nham test rollback that o buoc ghi
        BookingSlotRepository stubSlotRepo = mock(BookingSlotRepository.class);
        when(stubSlotRepo.findByBookingId(bookingId)).thenReturn(originalSlots);

        CustomerPaymentTransactionService txServiceWithSpy = new CustomerPaymentTransactionService(
                mock(AuthHelper.class),
                mock(CustomerPaymentService.class),
                reservationService,
                bookingRepository,
                stubSlotRepo,
                paymentRepository,
                mongoTemplate.getMongoDatabaseFactory(),
                mongoTemplate
        );

        AppException ex = assertThrows(
                AppException.class,
                () -> txServiceWithSpy.confirmVerifiedPayment(
                        new TrustedPaymentConfirmation(
                                paymentId,
                                "TRUSTED_PROVIDER",
                                "TXN-IT-11",
                                "EVT-IT-11",
                                BigDecimal.valueOf(200000),
                                "VND",
                                Instant.now()
                        )
                )
        );
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("BOOKING_SLOTS_NOT_AVAILABLE", ex.getErrorCode());

        // Kiem tra ca 3 collection deu duoc rollback nguyen ven
        Payment paymentAfter = paymentRepository.findById(paymentId).orElseThrow();
        assertEquals("PENDING", paymentAfter.getStatus());
        assertNull(paymentAfter.getPaidAt());
        assertNull(paymentAfter.getProviderEventId());

        Booking bookingAfter = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals("PENDING_PAYMENT", bookingAfter.getStatus());
        assertEquals("UNPAID", bookingAfter.getPaymentStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(bookingAfter.getPriceDetails().getPaidAmount()));
        assertNotNull(bookingAfter.getHoldExpiresAt());

        List<BookingSlot> slotsAfter = bookingSlotRepository.findByBookingId(bookingId);
        assertEquals("HOLD", slotsAfter.stream().filter(s -> s.getId().equals(originalSlots.get(0).getId())).findFirst().orElseThrow().getStatus());
        assertEquals("RELEASED", slotsAfter.stream().filter(s -> s.getId().equals(originalSlots.get(1).getId())).findFirst().orElseThrow().getStatus());
    }

    // IT12: Kiem tra doi chieu amount giua Payment va Booking va chan sai amount/currency khi xac nhan
    @Test
    void testConfirmRejectsAmountMismatchAgainstBookingOrConfirmation() {
        String bookingId = createDefaultBooking("bk-it-12").booking().bookingId();
        var created = paymentTransactionService.createPayment(
                CUSTOMER_TOKEN,
                bookingId,
                "pay-it-12",
                new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
        );
        String paymentId = created.payment().paymentId();

        // Sai amount tu su kien xac nhan
        assertEquals("PAYMENT_AMOUNT_MISMATCH", assertThrows(
                AppException.class,
                () -> paymentTransactionService.confirmVerifiedPayment(
                        new TrustedPaymentConfirmation(
                                paymentId,
                                "TRUSTED_PROVIDER",
                                "TXN-IT-12A",
                                "EVT-IT-12A",
                                BigDecimal.valueOf(199000),
                                "VND",
                                Instant.now()
                        )
                )
        ).getErrorCode());

        // Sai currency
        assertEquals("INVALID_PAYMENT_CONFIRMATION", assertThrows(
                AppException.class,
                () -> paymentTransactionService.confirmVerifiedPayment(
                        new TrustedPaymentConfirmation(
                                paymentId,
                                "TRUSTED_PROVIDER",
                                "TXN-IT-12B",
                                "EVT-IT-12B",
                                BigDecimal.valueOf(200000),
                                "USD",
                                Instant.now()
                        )
                )
        ).getErrorCode());

        // Lam lech amount cua Payment trong DB so voi depositRequired cua Booking -> bi chan
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(paymentId)),
                new Update().set("amount", BigDecimal.valueOf(250000)),
                Payment.class
        );
        assertEquals("PAYMENT_AMOUNT_MISMATCH", assertThrows(
                AppException.class,
                () -> paymentTransactionService.confirmVerifiedPayment(
                        new TrustedPaymentConfirmation(
                                paymentId,
                                "TRUSTED_PROVIDER",
                                "TXN-IT-12C",
                                "EVT-IT-12C",
                                BigDecimal.valueOf(250000),
                                "VND",
                                Instant.now()
                        )
                )
        ).getErrorCode());
    }

    // IT13: Thanh toan mo phong dat coc, kiem tra quyen va replay
    @Test
    void testSimulateDepositPayment() {
        String bookingId = createDefaultBooking("bk-demo-deposit").booking().bookingId();
        var created = paymentTransactionService.createPayment(
                CUSTOMER_TOKEN,
                bookingId,
                "pay-demo-deposit",
                new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
        );
        String paymentId = created.payment().paymentId();

        assertEquals(HttpStatus.NOT_FOUND, assertThrows(AppException.class,
                () -> paymentTransactionService.simulatePayment(OTHER_TOKEN, paymentId)).getStatus());
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(AppException.class,
                () -> paymentTransactionService.simulatePayment(OWNER_TOKEN, paymentId)).getStatus());
        assertEquals("PENDING", paymentRepository.findById(paymentId).orElseThrow().getStatus());

        var result = paymentTransactionService.simulatePayment(CUSTOMER_TOKEN, paymentId);
        assertEquals("PAID", result.status());
        assertEquals("DEMO", result.provider());
        assertEquals("DEMO-TXN-" + paymentId, result.transactionCode());
        assertNotNull(result.paidAt());

        Payment savedPayment = paymentRepository.findById(paymentId).orElseThrow();
        assertEquals("DEMO-EVENT-" + paymentId, savedPayment.getProviderEventId());
        assertEquals(0, BigDecimal.valueOf(200000).compareTo(savedPayment.getAmount()));

        Booking booking = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals("CONFIRMED", booking.getStatus());
        assertEquals("DEPOSIT_PAID", booking.getPaymentStatus());
        assertEquals("DEPOSIT_20_PERCENT", booking.getInitialPaymentOption());
        assertEquals("DEPOSIT_20_PERCENT", booking.getPaymentOption());
        assertEquals(0, BigDecimal.valueOf(200000).compareTo(booking.getPriceDetails().getPaidAmount()));
        assertEquals(0, BigDecimal.valueOf(800000).compareTo(booking.getPriceDetails().getRemainingAmount()));
        assertNull(booking.getHoldExpiresAt());

        List<BookingSlot> slots = bookingSlotRepository.findByBookingId(bookingId);
        assertEquals(2, slots.size());
        assertTrue(slots.stream().allMatch(s -> "BOOKED".equals(s.getStatus()) && s.getExpiresAt() == null));

        var replay = paymentTransactionService.simulatePayment(CUSTOMER_TOKEN, paymentId);
        assertEquals(paymentId, replay.paymentId());
        assertEquals("PAID", replay.status());
        assertEquals(result.transactionCode(), replay.transactionCode());
        assertEquals(1, paymentRepository.findByBookingIdOrderByCreatedAtDesc(bookingId).size());
        Booking afterReplay = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals(0, BigDecimal.valueOf(200000).compareTo(afterReplay.getPriceDetails().getPaidAmount()));
    }

    // IT14: Demo het han khong thu tien va khong tao yeu cau hoan tien gia
    @Test
    void testSimulatePaymentRejectsExpiredHold() {
        String bookingId = createDefaultBooking("bk-demo-expired").booking().bookingId();
        var created = paymentTransactionService.createPayment(
                CUSTOMER_TOKEN, bookingId, "pay-demo-expired",
                new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
        );
        String paymentId = created.payment().paymentId();
        Instant expiredAt = Instant.now().minusSeconds(60);
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(bookingId)),
                new Update().set("holdExpiresAt", expiredAt), Booking.class
        );
        mongoTemplate.updateMulti(
                Query.query(Criteria.where("bookingId").is(bookingId)),
                new Update().set("expiresAt", expiredAt), BookingSlot.class
        );

        AppException ex = assertThrows(AppException.class,
                () -> paymentTransactionService.simulatePayment(CUSTOMER_TOKEN, paymentId));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        Payment payment = paymentRepository.findById(paymentId).orElseThrow();
        assertEquals("PENDING", payment.getStatus());
        assertNull(payment.getPaidAt());
        assertNull(payment.getProviderEventId());
        Booking booking = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals("PENDING_PAYMENT", booking.getStatus());
        assertEquals("UNPAID", booking.getPaymentStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(booking.getPriceDetails().getPaidAmount()));
        List<BookingSlot> slots = bookingSlotRepository.findByBookingId(bookingId);
        assertEquals(2, slots.size());
        assertTrue(slots.stream().allMatch(s -> "HOLD".equals(s.getStatus())));
    }

    // IT15: Hai yeu cau xac nhan demo dong thoi khong cong tien hai lan
    @Test
    void testConcurrentSimulatePayment() throws Exception {
        String bookingId = createDefaultBooking("bk-demo-concurrent").booking().bookingId();
        var created = paymentTransactionService.createPayment(
                CUSTOMER_TOKEN, bookingId, "pay-demo-concurrent",
                new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT")
        );
        String paymentId = created.payment().paymentId();
        List<Object> results = runConcurrently(
                () -> paymentTransactionService.simulatePayment(CUSTOMER_TOKEN, paymentId),
                () -> paymentTransactionService.simulatePayment(CUSTOMER_TOKEN, paymentId)
        );
        for (Object result : results) {
            assertInstanceOf(CustomerPaymentResponse.class, result);
            var paymentResponse = (CustomerPaymentResponse) result;
            assertEquals(paymentId, paymentResponse.paymentId());
            assertEquals("PAID", paymentResponse.status());
        }
        assertEquals(1, paymentRepository.findByBookingIdOrderByCreatedAtDesc(bookingId).size());
        Booking booking = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals("CONFIRMED", booking.getStatus());
        assertEquals("DEPOSIT_PAID", booking.getPaymentStatus());
        assertEquals(0, BigDecimal.valueOf(200000).compareTo(booking.getPriceDetails().getPaidAmount()));
        assertEquals(0, BigDecimal.valueOf(800000).compareTo(booking.getPriceDetails().getRemainingAmount()));
        List<BookingSlot> slots = bookingSlotRepository.findByBookingId(bookingId);
        assertEquals(2, slots.size());
        assertTrue(slots.stream().allMatch(s -> "BOOKED".equals(s.getStatus()) && s.getExpiresAt() == null));
    }

    // IT16: Booking cu chua co initialPaymentOption duoc bao toan khi xac nhan
    @Test
    void testSimulateLegacyBookingPreservesInitialPaymentOption() {
        String bookingId = createDefaultBooking("bk-demo-legacy").booking().bookingId();
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(bookingId)),
                new Update().unset("initialPaymentOption"), Booking.class
        );
        assertNull(bookingRepository.findById(bookingId).orElseThrow().getInitialPaymentOption());
        assertTrue(createDefaultBooking("bk-demo-legacy").replayed());
        var created = paymentTransactionService.createPayment(
                CUSTOMER_TOKEN, bookingId, "pay-demo-legacy",
                new CreateCustomerPaymentRequest("FULL_PAYMENT")
        );
        var result = paymentTransactionService.simulatePayment(CUSTOMER_TOKEN, created.payment().paymentId());
        assertEquals("PAID", result.status());
        Booking booking = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals("DEPOSIT_20_PERCENT", booking.getInitialPaymentOption());
        assertEquals("FULL_PAYMENT", booking.getPaymentOption());
        assertEquals("CONFIRMED", booking.getStatus());
        assertTrue(createDefaultBooking("bk-demo-legacy").replayed());
    }

    private List<Object> runConcurrently(Callable<?> task1, Callable<?> task2) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try {
            Callable<Object> wrap1 = () -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                try {
                    return task1.call();
                } catch (AppException ex) {
                    return ex;
                }
            };
            Callable<Object> wrap2 = () -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                try {
                    return task2.call();
                } catch (AppException ex) {
                    return ex;
                }
            };

            Future<Object> f1 = executor.submit(wrap1);
            Future<Object> f2 = executor.submit(wrap2);

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            return List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

// Tao booking da thanh toan coc 20%
private String createDepositedBooking(String key) {
    String bookingId = createDefaultBooking(
            "booking-" + key
    ).booking().bookingId();

    var created = paymentTransactionService.createPayment(
            CUSTOMER_TOKEN,
            bookingId,
            "payment-" + key,
            new CreateCustomerPaymentRequest(
                    "DEPOSIT_20_PERCENT"
            )
    );

    paymentTransactionService.simulatePayment(
            CUSTOMER_TOKEN,
            created.payment().paymentId()
    );

    return bookingId;
}

// Kiem tra du lieu sau khi thanh toan du
private void assertFullyPaid(String bookingId) {
    Booking booking = bookingRepository
            .findById(bookingId)
            .orElseThrow();

    assertEquals("CONFIRMED", booking.getStatus());
    assertEquals("PAID", booking.getPaymentStatus());

    assertEquals(0, BigDecimal.valueOf(1000000)
            .compareTo(
                    booking.getPriceDetails().getPaidAmount()
            ));

    assertEquals(0, BigDecimal.ZERO.compareTo(
            booking.getPriceDetails().getRemainingAmount()
    ));

    var payments = paymentRepository
            .findByBookingIdOrderByCreatedAtDesc(bookingId);

    assertEquals(2, payments.size());

    assertEquals(1L, payments.stream()
            .filter(p ->
                    "REMAINING".equals(p.getPaymentType())
                    && "PAID".equals(p.getStatus()))
            .count());

    assertTrue(
            bookingSlotRepository.findByBookingId(bookingId)
                    .stream()
                    .allMatch(s ->
                            "BOOKED".equals(s.getStatus()))
    );
}

// IT17: Thanh toan 80% va gui lai yeu cau
@Test
void testPayRemainingAndReplay() {
    String bookingId =
            createDepositedBooking("remaining-replay");

    var result = paymentTransactionService.payRemaining(
            CUSTOMER_TOKEN,
            bookingId
    );

    assertEquals("PAID", result.status());
    assertEquals("DEMO", result.provider());
    assertEquals("REMAINING", result.paymentType());

    assertEquals(0, BigDecimal.valueOf(800000)
            .compareTo(result.amount()));

    assertEquals(
            "REMAINING-" + bookingId,
            result.transactionCode()
    );

    assertFullyPaid(bookingId);

    var replay = paymentTransactionService.payRemaining(
            CUSTOMER_TOKEN,
            bookingId
    );

    assertEquals(
            result.paymentId(),
            replay.paymentId()
    );

    assertFullyPaid(bookingId);
}

// IT18: Kiem tra quyen so huu
@Test
void testPayRemainingAuthorization() {
    String bookingId =
            createDepositedBooking("remaining-auth");

    assertEquals(
            HttpStatus.NOT_FOUND,
            assertThrows(
                    AppException.class,
                    () -> paymentTransactionService.payRemaining(
                            OTHER_TOKEN,
                            bookingId
                    )
            ).getStatus()
    );

    assertEquals(
            HttpStatus.FORBIDDEN,
            assertThrows(
                    AppException.class,
                    () -> paymentTransactionService.payRemaining(
                            OWNER_TOKEN,
                            bookingId
                    )
            ).getStatus()
    );

    assertEquals(
            1,
            paymentRepository
                    .findByBookingIdOrderByCreatedAtDesc(bookingId)
                    .size()
    );
}

// IT19: Khong thanh toan 80% neu chua dat coc
@Test
void testPayRemainingWithoutDeposit() {
    String bookingId = createDefaultBooking(
            "remaining-unpaid"
    ).booking().bookingId();

    assertThrows(
            AppException.class,
            () -> paymentTransactionService.payRemaining(
                    CUSTOMER_TOKEN,
                    bookingId
            )
    );

    assertTrue(paymentRepository
            .findByBookingIdOrderByCreatedAtDesc(bookingId)
            .isEmpty());
}

// IT20: Hai yeu cau CUSTOMER dong thoi
@Test
void testConcurrentPayRemaining() throws Exception {
    String bookingId =
            createDepositedBooking("remaining-concurrent");

    List<Object> results = runConcurrently(
            () -> paymentTransactionService.payRemaining(
                    CUSTOMER_TOKEN, bookingId
            ),
            () -> paymentTransactionService.payRemaining(
                    CUSTOMER_TOKEN, bookingId
            )
    );

    assertInstanceOf(
            CustomerPaymentResponse.class,
            results.get(0)
    );

    assertInstanceOf(
            CustomerPaymentResponse.class,
            results.get(1)
    );

    var first =
            (CustomerPaymentResponse) results.get(0);

    var second =
            (CustomerPaymentResponse) results.get(1);

    assertEquals(
            first.paymentId(),
            second.paymentId()
    );

    assertFullyPaid(bookingId);
}

// Tao OwnerService dung cung database kiem thu
private OwnerBookingService createTestOwnerService() {
    JwtUtil jwtUtil = mock(JwtUtil.class);

    when(jwtUtil.extractUserId(
            OWNER_TOKEN.substring(7)
    )).thenReturn(OWNER_ID);

    UserRepository userRepository =
            mock(UserRepository.class);

    when(userRepository.findById(OWNER_ID))
            .thenReturn(Optional.of(
                    User.builder()
                            .id(OWNER_ID)
                            .status("ACTIVE")
                            .roles(List.of("OWNER"))
                            .build()
            ));

    FacilityRepository facilityRepository =
            mock(FacilityRepository.class);

    when(facilityRepository.findById(FACILITY_ID))
            .thenReturn(Optional.of(
                    Facility.builder()
                            .id(FACILITY_ID)
                            .ownerId(OWNER_ID)
                            .name("Co so kiem thu")
                            .build()
            ));

    return new OwnerBookingService(
            bookingRepository,
            bookingSlotRepository,
            paymentRepository,
            mock(CourtRepository.class),
            facilityRepository,
            userRepository,
            jwtUtil,
            factory
    );
}

// IT21: CUSTOMER va OWNER thanh toan dong thoi
@Test
void testConcurrentCustomerAndOwnerPayment()
        throws Exception {

    String bookingId =
            createDepositedBooking("customer-owner");

    OwnerBookingService ownerService =
            createTestOwnerService();

    List<Object> results = runConcurrently(
            () -> paymentTransactionService.payRemaining(
                    CUSTOMER_TOKEN,
                    bookingId
            ),
            () -> ownerService.collectRemainingPayment(
                    OWNER_TOKEN,
                    bookingId,
                    "CASH"
            )
    );

    long successCount = results.stream()
            .filter(result ->
                    result instanceof CustomerPaymentResponse
                    || result instanceof OwnerBookingDto
            )
            .count();

    assertEquals(1L, successCount);

    for (Object result : results) {
        if (result instanceof AppException ex) {
            assertEquals(
                    HttpStatus.CONFLICT,
                    ex.getStatus()
            );
        }
    }

    assertFullyPaid(bookingId);
}

// IT22: Rollback neu insert payment that bai
@Test
void testRemainingPaymentRollback() {
    String bookingId =
            createDepositedBooking("remaining-rollback");

    // Tao ma giao dich trung trong database test
    mongoTemplate.insert(
            Payment.builder()
                    .bookingId("690200000000000000000077")
                    .customerId(OTHER_CUSTOMER_ID)
                    .paymentType("REMAINING")
                    .transactionCode(
                            "REMAINING-" + bookingId
                    )
                    .providerEventId("test-duplicate")
                    .amount(BigDecimal.valueOf(800000))
                    .status("PAID")
                    .currency("VND")
                    .build()
    );

    assertThrows(
            AppException.class,
            () -> paymentTransactionService.payRemaining(
                    CUSTOMER_TOKEN,
                    bookingId
            )
    );

    Booking booking = bookingRepository
            .findById(bookingId)
            .orElseThrow();

    assertEquals(
            "DEPOSIT_PAID",
            booking.getPaymentStatus()
    );

    assertEquals(
            0,
            BigDecimal.valueOf(200000).compareTo(
                    booking.getPriceDetails().getPaidAmount()
            )
    );

    assertEquals(
            0,
            BigDecimal.valueOf(800000).compareTo(
                    booking.getPriceDetails().getRemainingAmount()
            )
    );

    assertEquals(
            1,
            paymentRepository
                    .findByBookingIdOrderByCreatedAtDesc(bookingId)
                    .size()
    );
}

// Kiem tra du lieu sau khi huy don
private void assertCancelledBooking(
        String bookingId,
        long expectedRefund
) {
    Booking booking = bookingRepository
            .findById(bookingId)
            .orElseThrow();

    assertEquals("CANCELLED", booking.getStatus());
    assertEquals("REFUNDED", booking.getPaymentStatus());
    assertEquals("CUSTOMER", booking.getCancelledBy());
    assertNotNull(booking.getCancelledAt());
    assertNotNull(booking.getCancelReason());

    // Giu nguyen so tien da thu trong snapshot
    assertEquals(0, BigDecimal.valueOf(expectedRefund)
            .compareTo(
                    booking.getPriceDetails().getPaidAmount()
            ));

    List<Payment> refunds = paymentRepository
            .findByBookingIdOrderByCreatedAtDesc(bookingId)
            .stream()
            .filter(p -> "REFUND".equals(p.getPaymentType()))
            .toList();

    assertEquals(1, refunds.size());

    Payment refund = refunds.get(0);

    assertEquals("REFUNDED", refund.getStatus());
    assertEquals("DEMO", refund.getProvider());
    assertNotNull(refund.getRefundedAt());

    assertEquals(0, BigDecimal.valueOf(expectedRefund)
            .compareTo(refund.getAmount()));

    List<BookingSlot> slots =
            bookingSlotRepository.findByBookingId(bookingId);

    assertEquals(2, slots.size());

    assertTrue(slots.stream().allMatch(slot ->
            "RELEASED".equals(slot.getStatus())
            && slot.getExpiresAt() == null
    ));
}

// IT23: Huy don da dat coc 20% va replay
@Test
void testCancelDepositedBooking() {
    String bookingId =
            createDepositedBooking("cancel-deposit");

    var result = paymentTransactionService.cancelBooking(
            CUSTOMER_TOKEN,
            bookingId,
            "Ban dot xuat"
    );

    assertEquals("CANCELLED", result.status());
    assertEquals("REFUNDED", result.paymentStatus());

    assertEquals(0, BigDecimal.valueOf(200000)
            .compareTo(result.refundAmount()));

    assertCancelledBooking(bookingId, 200000);

    // Gui lai yeu cau khong duoc hoan tien hai lan
    var replay = paymentTransactionService.cancelBooking(
            CUSTOMER_TOKEN,
            bookingId,
            "Ban dot xuat"
    );

    assertEquals(
            result.refundPaymentId(),
            replay.refundPaymentId()
    );

    assertCancelledBooking(bookingId, 200000);
}

// IT24: Huy don da thanh toan 100%
@Test
void testCancelFullyPaidBooking() {
    String bookingId = createDefaultBooking(
            "cancel-full"
    ).booking().bookingId();

    var created = paymentTransactionService.createPayment(
            CUSTOMER_TOKEN,
            bookingId,
            "cancel-full-payment",
            new CreateCustomerPaymentRequest("FULL_PAYMENT")
    );

    paymentTransactionService.simulatePayment(
            CUSTOMER_TOKEN,
            created.payment().paymentId()
    );

    paymentTransactionService.cancelBooking(
            CUSTOMER_TOKEN,
            bookingId,
            "Khong the tham gia"
    );

    assertCancelledBooking(bookingId, 1000000);
}

// IT25: Huy don sau khi thanh toan not 80%
@Test
void testCancelAfterRemainingPayment() {
    String bookingId =
            createDepositedBooking("cancel-remaining");

    paymentTransactionService.payRemaining(
            CUSTOMER_TOKEN,
            bookingId
    );

    paymentTransactionService.cancelBooking(
            CUSTOMER_TOKEN,
            bookingId,
            "Thay doi ke hoach"
    );

    assertCancelledBooking(bookingId, 1000000);

    assertEquals(3, paymentRepository
            .findByBookingIdOrderByCreatedAtDesc(bookingId)
            .size());
}

// IT26: Khong cho huy don qua 24 gio
@Test
void testCancelAfterDeadline() {
    String bookingId =
            createDepositedBooking("cancel-expired");

    Instant createdAt =
            Instant.now().minusSeconds(90000);

    mongoTemplate.updateFirst(
            Query.query(
                    Criteria.where("_id").is(bookingId)
            ),
            new Update()
                    .set("createdAt", createdAt)
                    .set(
                            "cancellationDeadline",
                            createdAt.plusSeconds(86400)
                    ),
            Booking.class
    );

    AppException ex = assertThrows(
            AppException.class,
            () -> paymentTransactionService.cancelBooking(
                    CUSTOMER_TOKEN,
                    bookingId,
                    "Qua thoi han"
            )
    );

    assertEquals(
            HttpStatus.UNPROCESSABLE_ENTITY,
            ex.getStatus()
    );

    assertEquals(
            "CANCELLATION_WINDOW_EXPIRED",
            ex.getErrorCode()
    );

    assertEquals("CONFIRMED", bookingRepository
            .findById(bookingId)
            .orElseThrow()
            .getStatus());

    assertEquals(1, paymentRepository
            .findByBookingIdOrderByCreatedAtDesc(bookingId)
            .size());

    assertTrue(bookingSlotRepository
            .findByBookingId(bookingId)
            .stream()
            .allMatch(s -> "BOOKED".equals(s.getStatus())));
}

// IT27: Kiem tra quyen so huu va ly do huy
@Test
void testCancelBookingAuthorization() {
    String bookingId =
            createDepositedBooking("cancel-auth");

    assertEquals(
            HttpStatus.NOT_FOUND,
            assertThrows(
                    AppException.class,
                    () -> paymentTransactionService.cancelBooking(
                            OTHER_TOKEN,
                            bookingId,
                            "Huy don nguoi khac"
                    )
            ).getStatus()
    );

    assertEquals(
            HttpStatus.FORBIDDEN,
            assertThrows(
                    AppException.class,
                    () -> paymentTransactionService.cancelBooking(
                            OWNER_TOKEN,
                            bookingId,
                            "Huy don"
                    )
            ).getStatus()
    );

    assertEquals(
            HttpStatus.BAD_REQUEST,
            assertThrows(
                    AppException.class,
                    () -> paymentTransactionService.cancelBooking(
                            CUSTOMER_TOKEN,
                            bookingId,
                            ""
                    )
            ).getStatus()
    );

    assertEquals(1, paymentRepository
            .findByBookingIdOrderByCreatedAtDesc(bookingId)
            .size());
}

// IT28: Hai yeu cau huy dong thoi
@Test
void testConcurrentCancellation() throws Exception {
    String bookingId =
            createDepositedBooking("cancel-concurrent");

    List<Object> results = runConcurrently(
            () -> paymentTransactionService.cancelBooking(
                    CUSTOMER_TOKEN,
                    bookingId,
                    "Huy lan 1"
            ),
            () -> paymentTransactionService.cancelBooking(
                    CUSTOMER_TOKEN,
                    bookingId,
                    "Huy lan 2"
            )
    );

    var first = assertInstanceOf(
            CustomerPaymentTransactionService
                    .CancellationResult.class,
            results.get(0)
    );

    var second = assertInstanceOf(
            CustomerPaymentTransactionService
                    .CancellationResult.class,
            results.get(1)
    );

    assertEquals(
            first.refundPaymentId(),
            second.refundPaymentId()
    );

    assertCancelledBooking(bookingId, 200000);
}

// IT29: Thanh toan va huy don dong thoi
@Test
void testConcurrentRemainingAndCancellation()
        throws Exception {

    String bookingId =
            createDepositedBooking("pay-and-cancel");

    List<Object> results = runConcurrently(
            () -> paymentTransactionService.payRemaining(
                    CUSTOMER_TOKEN,
                    bookingId
            ),
            () -> paymentTransactionService.cancelBooking(
                    CUSTOMER_TOKEN,
                    bookingId,
                    "Huy khi dang thanh toan"
            )
    );

    boolean paymentSucceeded =
            results.get(0) instanceof CustomerPaymentResponse;

    assertInstanceOf(
            CustomerPaymentTransactionService
                    .CancellationResult.class,
            results.get(1)
    );

    if (!paymentSucceeded) {
        AppException ex = assertInstanceOf(
                AppException.class,
                results.get(0)
        );

        assertEquals(
                HttpStatus.CONFLICT,
                ex.getStatus()
        );
    }

    // Hoan dung so tien thuc te da ghi nhan
    assertCancelledBooking(
            bookingId,
            paymentSucceeded ? 1000000 : 200000
    );
}

// IT30: Khong hoan tien DEMO cho khoan thu tai san
@Test
void testRejectRefundForVenuePayment() {
    String bookingId =
            createDepositedBooking("cancel-venue");

    OwnerBookingService ownerService =
            createTestOwnerService();

    ownerService.collectRemainingPayment(
            OWNER_TOKEN,
            bookingId,
            "CASH"
    );

    AppException ex = assertThrows(
            AppException.class,
            () -> paymentTransactionService.cancelBooking(
                    CUSTOMER_TOKEN,
                    bookingId,
                    "Yeu cau hoan tien"
            )
    );

    assertEquals(
            "REFUND_NOT_SUPPORTED",
            ex.getErrorCode()
    );

    assertFullyPaid(bookingId);
}

// IT31: Dat lai khung gio sau khi huy
@Test
void testRebookReleasedSlots() {
    String bookingId =
            createDepositedBooking("cancel-rebook");

    paymentTransactionService.cancelBooking(
            CUSTOMER_TOKEN,
            bookingId,
            "Giai phong khung gio"
    );

    assertCancelledBooking(bookingId, 200000);

    String newBookingId = createDefaultBooking(
            "rebook-after-cancel"
    ).booking().bookingId();

    assertNotEquals(bookingId, newBookingId);

    assertEquals(
            "PENDING_PAYMENT",
            bookingRepository.findById(newBookingId)
                    .orElseThrow().getStatus()
    );

    List<BookingSlot> newSlots =
            bookingSlotRepository.findByBookingId(newBookingId);

    assertEquals(2, newSlots.size());

    assertTrue(newSlots.stream()
            .allMatch(s -> "HOLD".equals(s.getStatus())));
}

// IT32: Rollback khi tao giao dich hoan tien that bai
@Test
void testCancellationRollback() {
    String bookingId =
            createDepositedBooking("cancel-rollback");

    // Tao transactionCode trung trong database test
    mongoTemplate.insert(
            Payment.builder()
                    .bookingId("690200000000000000000078")
                    .customerId(OTHER_CUSTOMER_ID)
                    .paymentType("REFUND")
                    .transactionCode("REFUND-" + bookingId)
                    .providerEventId("test-duplicate-refund")
                    .amount(BigDecimal.valueOf(200000))
                    .currency("VND")
                    .status("REFUNDED")
                    .build()
    );

    assertThrows(
            AppException.class,
            () -> paymentTransactionService.cancelBooking(
                    CUSTOMER_TOKEN,
                    bookingId,
                    "Kiem tra rollback"
            )
    );

    Booking booking = bookingRepository
            .findById(bookingId)
            .orElseThrow();

    // Booking phai giu nguyen trang thai
    assertEquals("CONFIRMED", booking.getStatus());
    assertEquals("DEPOSIT_PAID", booking.getPaymentStatus());

    assertNull(booking.getCancelledAt());
    assertNull(booking.getCancelledBy());

    assertEquals(0, BigDecimal.valueOf(200000)
            .compareTo(
                    booking.getPriceDetails().getPaidAmount()
            ));

    // Khong duoc tao giao dich hoan tien
    assertEquals(1, paymentRepository
            .findByBookingIdOrderByCreatedAtDesc(bookingId)
            .size());

    // Khong duoc giai phong slot
    List<BookingSlot> slots =
            bookingSlotRepository.findByBookingId(bookingId);

    assertEquals(2, slots.size());

    assertTrue(slots.stream().allMatch(slot ->
            "BOOKED".equals(slot.getStatus())
    ));
}

// IT33: Tu choi huy don chua thanh toan
@Test
void testRejectCancelUnpaidBooking() {
    String bookingId = createDefaultBooking(
            "cancel-unpaid"
    ).booking().bookingId();

    AppException ex = assertThrows(
            AppException.class,
            () -> paymentTransactionService.cancelBooking(
                    CUSTOMER_TOKEN,
                    bookingId,
                    "Huy don chua thanh toan"
            )
    );

    assertEquals(HttpStatus.CONFLICT, ex.getStatus());

    assertEquals(
            "BOOKING_CANNOT_BE_CANCELLED",
            ex.getErrorCode()
    );

    Booking booking = bookingRepository
            .findById(bookingId)
            .orElseThrow();

    assertEquals("PENDING_PAYMENT", booking.getStatus());
    assertEquals("UNPAID", booking.getPaymentStatus());

    assertTrue(paymentRepository
            .findByBookingIdOrderByCreatedAtDesc(bookingId)
            .isEmpty());

    List<BookingSlot> slots =
            bookingSlotRepository.findByBookingId(bookingId);

    assertEquals(2, slots.size());

    assertTrue(slots.stream().allMatch(slot ->
            "HOLD".equals(slot.getStatus())
    ));
}

// IT34: Tu choi huy don da bat dau choi
@Test
void testRejectCancelStartedBooking() {
    String bookingId =
            createDepositedBooking("cancel-started");

    // Gia lap mot khung gio da bat dau
    mongoTemplate.updateFirst(
            Query.query(
                    Criteria.where("_id").is(bookingId)
            ),
            new Update()
                    .set(
                            "items.0.startAt",
                            Instant.now().minusSeconds(60)
                    ),
            Booking.class
    );

    AppException ex = assertThrows(
            AppException.class,
            () -> paymentTransactionService.cancelBooking(
                    CUSTOMER_TOKEN,
                    bookingId,
                    "Huy sau gio bat dau"
            )
    );

    assertEquals(HttpStatus.CONFLICT, ex.getStatus());

    assertEquals(
            "BOOKING_ALREADY_STARTED",
            ex.getErrorCode()
    );

    assertEquals("CONFIRMED", bookingRepository
            .findById(bookingId)
            .orElseThrow()
            .getStatus());

    assertEquals(1, paymentRepository
            .findByBookingIdOrderByCreatedAtDesc(bookingId)
            .size());
}

// IT35: CUSTOMER huy dong thoi OWNER thu tien
@Test
void testConcurrentOwnerCollectionAndCancellation()
        throws Exception {

    String bookingId =
            createDepositedBooking("owner-pay-cancel");

    OwnerBookingService ownerService =
            createTestOwnerService();

    List<Object> results = runConcurrently(
            () -> ownerService.collectRemainingPayment(
                    OWNER_TOKEN,
                    bookingId,
                    "CASH"
            ),
            () -> paymentTransactionService.cancelBooking(
                    CUSTOMER_TOKEN,
                    bookingId,
                    "Huy dong thoi voi thu tien"
            )
    );

    boolean ownerSucceeded =
            results.get(0) instanceof OwnerBookingDto;

    boolean cancelSucceeded =
            results.get(1) instanceof
                    CustomerPaymentTransactionService
                            .CancellationResult;

    // Chi mot trong hai nghiep vu thanh cong
    assertTrue(ownerSucceeded != cancelSucceeded);

    if (ownerSucceeded) {

        AppException ex = assertInstanceOf(
                AppException.class,
                results.get(1)
        );

        assertEquals(
                HttpStatus.CONFLICT,
                ex.getStatus()
        );

        // Owner thu tien thanh cong, khong hoan DEMO
        assertFullyPaid(bookingId);

    } else {

        AppException ex = assertInstanceOf(
                AppException.class,
                results.get(0)
        );

        assertEquals(
                HttpStatus.CONFLICT,
                ex.getStatus()
        );

        // Customer huy thanh cong va chi hoan tien coc
        assertCancelledBooking(bookingId, 200000);
    }
}

// Gia lap booking da qua han giu cho
private void forceHoldExpired(String bookingId) {

    Instant expiredAt = Instant.now().minusSeconds(60);

    mongoTemplate.updateFirst(
            Query.query(
                    Criteria.where("_id").is(bookingId)
            ),
            new Update().set("holdExpiresAt", expiredAt),
            Booking.class
    );

    mongoTemplate.updateMulti(
            Query.query(
                    Criteria.where("bookingId").is(bookingId)
            ),
            new Update().set("expiresAt", expiredAt),
            BookingSlot.class
    );
}

// Kiem tra booking da het han va giai phong slot
private void assertExpiredBooking(String bookingId) {

    Booking booking = bookingRepository
            .findById(bookingId)
            .orElseThrow();

    assertEquals("EXPIRED", booking.getStatus());
    assertEquals("UNPAID", booking.getPaymentStatus());

    assertEquals(0, BigDecimal.ZERO.compareTo(
            booking.getPriceDetails().getPaidAmount()
    ));

    List<BookingSlot> slots =
            bookingSlotRepository.findByBookingId(bookingId);

    assertEquals(2, slots.size());

    assertTrue(slots.stream().allMatch(slot ->
            "RELEASED".equals(slot.getStatus())
            && slot.getExpiresAt() == null
    ));
}

// IT36: Scheduler xu ly booking het han
@Test
void testExpireBookingAndReleaseSlots() {

    String bookingId = createDefaultBooking(
            "expiration-36"
    ).booking().bookingId();

    forceHoldExpired(bookingId);

    BookingExpirationService service =
            new BookingExpirationService(
                    mongoTemplate,
                    factory
            );

    BookingExpirationScheduler scheduler =
            new BookingExpirationScheduler(
                    mongoTemplate,
                    service
            );

    scheduler.processExpiredBookings();

    assertExpiredBooking(bookingId);

    assertTrue(paymentRepository
            .findByBookingIdOrderByCreatedAtDesc(bookingId)
            .isEmpty());

    // Chay lai khong duoc thay doi du lieu
    scheduler.processExpiredBookings();

    assertFalse(service.expireBooking(
            bookingId,
            Instant.now()
    ));

    assertExpiredBooking(bookingId);
}

// IT37: Khong xu ly booking chua het han
@Test
void testDoNotExpireActiveHold() {

    String bookingId = createDefaultBooking(
            "expiration-37"
    ).booking().bookingId();

    BookingExpirationService service =
            new BookingExpirationService(
                    mongoTemplate,
                    factory
            );

    BookingExpirationScheduler scheduler =
            new BookingExpirationScheduler(
                    mongoTemplate,
                    service
            );

    scheduler.processExpiredBookings();

    assertFalse(service.expireBooking(
            bookingId,
            Instant.now()
    ));

    Booking booking = bookingRepository
            .findById(bookingId)
            .orElseThrow();

    assertEquals("PENDING_PAYMENT", booking.getStatus());

    assertTrue(bookingSlotRepository
            .findByBookingId(bookingId)
            .stream()
            .allMatch(slot ->
                    "HOLD".equals(slot.getStatus())
            ));
}

// IT38: Khong giai phong booking da dat coc
@Test
void testDoNotExpireDepositedBooking() {

    String bookingId =
            createDepositedBooking("expiration-38");

    BookingExpirationService service =
            new BookingExpirationService(
                    mongoTemplate,
                    factory
            );

    assertFalse(service.expireBooking(
            bookingId,
            Instant.now()
    ));

    Booking booking = bookingRepository
            .findById(bookingId)
            .orElseThrow();

    assertEquals("CONFIRMED", booking.getStatus());
    assertEquals("DEPOSIT_PAID", booking.getPaymentStatus());

    assertTrue(bookingSlotRepository
            .findByBookingId(bookingId)
            .stream()
            .allMatch(slot ->
                    "BOOKED".equals(slot.getStatus())
            ));
}

// IT39: Khong giai phong booking da thanh toan du
@Test
void testDoNotExpireFullyPaidBooking() {

    String bookingId =
            createDepositedBooking("expiration-39");

    paymentTransactionService.payRemaining(
            CUSTOMER_TOKEN,
            bookingId
    );

    BookingExpirationService service =
            new BookingExpirationService(
                    mongoTemplate,
                    factory
            );

    assertFalse(service.expireBooking(
            bookingId,
            Instant.now()
    ));

    assertFullyPaid(bookingId);
}

// IT40: Dat lai khung gio sau khi booking het han
@Test
void testRebookAfterExpiration() {

    String bookingId = createDefaultBooking(
            "expiration-40"
    ).booking().bookingId();

    forceHoldExpired(bookingId);

    BookingExpirationService service =
            new BookingExpirationService(
                    mongoTemplate,
                    factory
            );

    assertTrue(service.expireBooking(
            bookingId,
            Instant.now()
    ));

    assertExpiredBooking(bookingId);

    String newBookingId = createDefaultBooking(
            "rebook-expiration-40"
    ).booking().bookingId();

    assertNotEquals(bookingId, newBookingId);

    List<BookingSlot> newSlots =
            bookingSlotRepository.findByBookingId(newBookingId);

    assertEquals(2, newSlots.size());

    assertTrue(newSlots.stream().allMatch(slot ->
            "HOLD".equals(slot.getStatus())
    ));

    // Booking cu van giu lich su EXPIRED
    assertExpiredBooking(bookingId);
}

// IT41: Tu choi thanh toan DEMO sau khi het han
@Test
void testRejectPaymentAfterExpiration() {

    String bookingId = createDefaultBooking(
            "expiration-41"
    ).booking().bookingId();

    var created = paymentTransactionService.createPayment(
            CUSTOMER_TOKEN,
            bookingId,
            "payment-expiration-41",
            new CreateCustomerPaymentRequest(
                    "DEPOSIT_20_PERCENT"
            )
    );

    forceHoldExpired(bookingId);

    BookingExpirationService service =
            new BookingExpirationService(
                    mongoTemplate,
                    factory
            );

    assertTrue(service.expireBooking(
            bookingId,
            Instant.now()
    ));

    assertThrows(
            AppException.class,
            () -> paymentTransactionService.simulatePayment(
                    CUSTOMER_TOKEN,
                    created.payment().paymentId()
            )
    );

    assertExpiredBooking(bookingId);

    Payment payment = paymentRepository
            .findById(created.payment().paymentId())
            .orElseThrow();

    assertEquals("PENDING", payment.getStatus());
}

// IT42: Scheduler va xac nhan thanh toan muon dong thoi
@Test
void testConcurrentExpirationAndLatePayment()
        throws Exception {

    String bookingId = createDefaultBooking(
            "expiration-42"
    ).booking().bookingId();

    var created = paymentTransactionService.createPayment(
            CUSTOMER_TOKEN,
            bookingId,
            "payment-expiration-42",
            new CreateCustomerPaymentRequest(
                    "DEPOSIT_20_PERCENT"
            )
    );

    forceHoldExpired(bookingId);

    BookingExpirationService service =
            new BookingExpirationService(
                    mongoTemplate,
                    factory
            );

    BookingExpirationScheduler scheduler =
            new BookingExpirationScheduler(
                    mongoTemplate,
                    service
            );

    runConcurrently(
            () -> {
                scheduler.processExpiredBookings();
                return true;
            },
            () -> paymentTransactionService.confirmVerifiedPayment(
                    new TrustedPaymentConfirmation(
                            created.payment().paymentId(),
                            "TRUSTED_PROVIDER",
                            "TXN-EXPIRATION-42",
                            "EVT-EXPIRATION-42",
                            BigDecimal.valueOf(200000),
                            "VND",
                            Instant.now()
                    )
            )
    );

    assertExpiredBooking(bookingId);

    Payment payment = paymentRepository
            .findById(created.payment().paymentId())
            .orElseThrow();

    // Giao dich thu tien muon can doi soat hoan tien
    assertEquals("REFUND_PENDING", payment.getStatus());
}

// IT43: Rollback khi giai phong slot that bai
@Test
void testExpirationRollback() {

    String bookingId = createDefaultBooking(
            "expiration-43"
    ).booking().bookingId();

    forceHoldExpired(bookingId);

    // Tao validator chi trong database kiem thu
    // Khong cho phep slot chuyen sang RELEASED
    mongoTemplate.executeCommand(
            new Document("collMod", "booking_slots")
                    .append(
                            "validator",
                            new Document(
                                    "status",
                                    new Document("$ne", "RELEASED")
                            )
                    )
                    .append("validationAction", "error")
                    .append("validationLevel", "strict")
    );

    BookingExpirationService service =
            new BookingExpirationService(
                    mongoTemplate,
                    factory
            );

    assertThrows(
            RuntimeException.class,
            () -> service.expireBooking(
                    bookingId,
                    Instant.now()
            )
    );

    // Booking phai rollback ve trang thai ban dau
    Booking booking = bookingRepository
            .findById(bookingId)
            .orElseThrow();

    assertEquals("PENDING_PAYMENT", booking.getStatus());

    List<BookingSlot> slots =
            bookingSlotRepository.findByBookingId(bookingId);

    assertEquals(2, slots.size());

    assertTrue(slots.stream().allMatch(slot ->
            "HOLD".equals(slot.getStatus())
    ));
}

}

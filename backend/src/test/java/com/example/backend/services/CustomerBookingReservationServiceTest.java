
package com.example.backend.services;

import com.example.backend.dtos.booking.CreateCustomerBookingRequest;
import com.example.backend.dtos.booking.CreateCustomerBookingRequest.BookingItemRequest;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Booking;
import com.example.backend.models.User;
import com.example.backend.models.embedded.BookingItem;
import com.example.backend.models.embedded.PriceDetails;
import com.example.backend.security.AuthHelper;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoCursor;
import com.mongodb.client.ListIndexesIterable;

import org.springframework.data.mongodb.core.query.Query;
import org.mockito.ArgumentCaptor;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerBookingReservationServiceTest {

    private AuthHelper authHelper;
    private CustomerBookingService bookingService;
    private MongoDatabaseFactory mongoDatabaseFactory;
    private MongoTemplate mongoTemplate;

    private CustomerBookingReservationService service;

    private static final String TOKEN =
            "Bearer test-token";

    private static final String KEY =
            "booking-test-001";

    private static final String CUSTOMER_ID =
            "690100000000000000000001";

    private static final String COURT_ID =
            "690100000000000000000002";

    private static final ZoneId ZONE =
            ZoneId.of("Asia/Ho_Chi_Minh");

    private LocalDate date;

    @BeforeEach
    void setUp() {
        authHelper = mock(AuthHelper.class);

        bookingService =
                mock(CustomerBookingService.class);

        mongoDatabaseFactory =
                mock(MongoDatabaseFactory.class);

        mongoTemplate = mock(MongoTemplate.class);

        service = new CustomerBookingReservationService(
                authHelper,
                bookingService,
                mongoDatabaseFactory,
                mongoTemplate
        );

        date = LocalDate.now(ZONE).plusDays(2);

        mockCustomer(List.of("CUSTOMER"));
    }

    private void mockCustomer(List<String> roles) {
        User user = User.builder()
                .id(CUSTOMER_ID)
                .status("ACTIVE")
                .roles(roles)
                .build();

        when(authHelper.authenticateCustomer(TOKEN))
                .thenReturn(user);
    }

    // Tao request hop le
    private CreateCustomerBookingRequest request(
            String note
    ) {
        return new CreateCustomerBookingRequest(
                COURT_ID,
                List.of(
                        new BookingItemRequest(
                                date.toString(),
                                date + "T08:00:00+07:00",
                                date + "T09:00:00+07:00"
                        )
                ),
                null,
                note
        );
    }

    // Tao ID du kien theo idempotency key
    private String expectedBookingId() throws Exception {
        byte[] hash = MessageDigest
                .getInstance("SHA-256")
                .digest(
                        (CUSTOMER_ID + ":" + KEY)
                                .getBytes(StandardCharsets.UTF_8)
                );

        return HexFormat.of()
                .formatHex(hash)
                .substring(0, 24);
    }

    // Gia lap booking da ton tai trong Database
    private Booking existingBooking() throws Exception {
        Instant now = Instant.now();

        BookingItem item = BookingItem.builder()
                .bookingDate(date.toString())
                .startAt(
                        OffsetDateTime.parse(
                                date + "T08:00:00+07:00"
                        ).toInstant()
                )
                .endAt(
                        OffsetDateTime.parse(
                                date + "T09:00:00+07:00"
                        ).toInstant()
                )
                .durationMinutes(60)
                .unitPrice(BigDecimal.valueOf(150000))
                .amount(BigDecimal.valueOf(150000))
                .build();

        PriceDetails price = PriceDetails.builder()
                .originalAmount(BigDecimal.valueOf(150000))
                .depositRequired(BigDecimal.valueOf(30000))
                .paidAmount(BigDecimal.ZERO)
                .remainingAmount(BigDecimal.valueOf(150000))
                .currency("VND")
                .build();

        return Booking.builder()
                .id(expectedBookingId())
                .bookingCode("SB-TEST-001")
                .customerId(CUSTOMER_ID)
                .courtId(COURT_ID)
                .items(List.of(item))
                .totalDurationMinutes(60)
                .priceDetails(price)
                .paymentOption("DEPOSIT_20_PERCENT")
                .status("PENDING_PAYMENT")
                .paymentStatus("UNPAID")
                .holdExpiresAt(now.plusSeconds(3600))
                .cancellationDeadline(now.plusSeconds(86400))
                .note("Kiem thu")
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    // TC01: Chua dang nhap
    @Test
    void testUnauthorized() {
        when(authHelper.authenticateCustomer(TOKEN))
                .thenThrow(new AppException(
                        HttpStatus.UNAUTHORIZED,
                        "UNAUTHORIZED",
                        "Vui long dang nhap"
                ));

        AppException ex = assertThrows(
                AppException.class,
                () -> service.createBooking(
                        TOKEN,
                        KEY,
                        request("Kiem thu")
                )
        );

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                ex.getStatus()
        );

        verifyNoInteractions(
                mongoTemplate,
                bookingService
        );
    }

    // TC02: Tai khoan khong co quyen CUSTOMER
    @Test
    void testForbiddenCustomer() {
        mockCustomer(List.of("OWNER"));

        AppException ex = assertThrows(
                AppException.class,
                () -> service.createBooking(
                        TOKEN,
                        KEY,
                        request("Kiem thu")
                )
        );

        assertEquals(
                HttpStatus.FORBIDDEN,
                ex.getStatus()
        );

        assertEquals(
                "FORBIDDEN_CUSTOMER_ONLY",
                ex.getErrorCode()
        );

        verifyNoInteractions(mongoTemplate);
    }

    // TC03: Idempotency-Key khong hop le
    @Test
    void testInvalidIdempotencyKey() {
        for (String invalidKey :
                List.of("", "key co khoang trang", "a".repeat(129))) {

            AppException ex = assertThrows(
                    AppException.class,
                    () -> service.createBooking(
                            TOKEN,
                            invalidKey,
                            request("Kiem thu")
                    )
            );

            assertEquals(
                    HttpStatus.BAD_REQUEST,
                    ex.getStatus()
            );

            assertEquals(
                    "INVALID_IDEMPOTENCY_KEY",
                    ex.getErrorCode()
            );
        }

        assertThrows(
                AppException.class,
                () -> service.createBooking(
                        TOKEN,
                        null,
                        request("Kiem thu")
                )
        );

        verifyNoInteractions(mongoTemplate);
    }

    // TC04: MongoDB Standalone (khong co Replica Set) van tao don an toan bang Partial Unique Index
    @Test
    @SuppressWarnings("unchecked")
    void testStandaloneMongoFallbackWithoutTransaction() throws Exception {
        Booking preparedBooking = existingBooking();

        when(mongoTemplate.findById(
                expectedBookingId(),
                Booking.class
        )).thenReturn(null);

        when(mongoTemplate.executeCommand(
                new Document("hello", 1)
        )).thenReturn(
                new Document("isWritablePrimary", true)
        );

        MongoCollection<Document> collection =
                mock(MongoCollection.class);
        ListIndexesIterable<Document> indexes =
                mock(ListIndexesIterable.class);
        MongoCursor<Document> cursor =
                mock(MongoCursor.class);

        Document validSlotIndex = new Document("unique", true)
                .append("key", new Document("courtId", 1).append("slotDate", 1).append("startAt", 1))
                .append("partialFilterExpression",
                        new Document("status", new Document("$in", List.of("HOLD", "BOOKED"))));

        when(mongoTemplate.getCollection("booking_slots"))
                .thenReturn(collection);
        when(collection.listIndexes())
                .thenReturn(indexes);
        when(indexes.iterator())
                .thenReturn(cursor);
        when(cursor.hasNext())
                .thenReturn(true, false);
        when(cursor.next())
                .thenReturn(validSlotIndex);

        com.example.backend.models.BookingSlot slot =
                com.example.backend.models.BookingSlot.builder()
                        .courtId(COURT_ID)
                        .slotDate(date.toString())
                        .startAt(preparedBooking.getItems().get(0).getStartAt())
                        .endAt(preparedBooking.getItems().get(0).getEndAt())
                        .status("HOLD")
                        .build();

        when(bookingService.prepareBooking(
                TOKEN,
                request("Kiem thu")
        )).thenReturn(
                new CustomerBookingService.PreparedBooking(
                        preparedBooking,
                        List.of(slot)
                )
        );

        var result = service.createBooking(
                TOKEN,
                KEY,
                request("Kiem thu")
        );

        assertFalse(result.replayed());
        assertEquals(expectedBookingId(), result.booking().bookingId());
        verifyNoInteractions(mongoDatabaseFactory);
        verify(mongoTemplate).insert(any(Booking.class));
        verify(mongoTemplate).insert(anyList(), eq(com.example.backend.models.BookingSlot.class));
    }

    // TC05: Database thieu unique partial index
    @Test
    @SuppressWarnings("unchecked")
    void testBookingIndexNotAvailable() throws Exception {
        when(mongoTemplate.findById(
                expectedBookingId(),
                Booking.class
        )).thenReturn(null);

        when(mongoTemplate.executeCommand(
                new Document("hello", 1)
        )).thenReturn(
                new Document("setName", "rs0")
        );

        MongoCollection<Document> collection =
                mock(MongoCollection.class);

        ListIndexesIterable<Document> indexes =
                mock(ListIndexesIterable.class);

        MongoCursor<Document> cursor =
                mock(MongoCursor.class);

        when(mongoTemplate.getCollection("booking_slots"))
                .thenReturn(collection);

        when(collection.listIndexes())
                .thenReturn(indexes);

        when(indexes.iterator())
                .thenReturn(cursor);

        when(cursor.hasNext())
                .thenReturn(false);

        AppException ex = assertThrows(
                AppException.class,
                () -> service.createBooking(
                        TOKEN,
                        KEY,
                        request("Kiem thu")
                )
        );

        assertEquals(
                HttpStatus.SERVICE_UNAVAILABLE,
                ex.getStatus()
        );

        assertEquals(
                "BOOKING_INDEX_NOT_AVAILABLE",
                ex.getErrorCode()
        );

        verifyNoInteractions(
                bookingService,
                mongoDatabaseFactory
        );
    }

    // TC06: Gui lai cung key va cung noi dung
    @Test
    void testReplayExistingBooking() throws Exception {
        Booking booking = existingBooking();

        when(mongoTemplate.findById(
                booking.getId(),
                Booking.class
        )).thenReturn(booking);

        var result = service.createBooking(
                TOKEN,
                KEY,
                request("Kiem thu")
        );

        assertTrue(result.replayed());

        assertEquals(
                booking.getId(),
                result.booking().bookingId()
        );

        assertEquals(
                "PENDING_PAYMENT",
                result.booking().status()
        );

        assertEquals(
                BigDecimal.valueOf(150000),
                result.booking().priceDetails().totalAmount()
        );

        verify(mongoTemplate).findById(
                booking.getId(),
                Booking.class
        );

        verifyNoMoreInteractions(mongoTemplate);

        verifyNoInteractions(
                bookingService,
                mongoDatabaseFactory
        );
    }

    // TC07: Cung key nhung noi dung khac
    @Test
    void testIdempotencyKeyConflict() throws Exception {
        Booking booking = existingBooking();

        when(mongoTemplate.findById(
                booking.getId(),
                Booking.class
        )).thenReturn(booking);

        AppException ex = assertThrows(
                AppException.class,
                () -> service.createBooking(
                        TOKEN,
                        KEY,
                        request("Noi dung da thay doi")
                )
        );

        assertEquals(
                HttpStatus.CONFLICT,
                ex.getStatus()
        );

        assertEquals(
                "IDEMPOTENCY_KEY_CONFLICT",
                ex.getErrorCode()
        );

        verifyNoInteractions(
                bookingService,
                mongoDatabaseFactory
        );
    }

// UT01: Khach hang xem booking cua chinh minh
@Test
void testGetMyBookingSuccess() throws Exception {

    Booking booking = existingBooking();

    when(mongoTemplate.findById(
            booking.getId(),
            Booking.class
    )).thenReturn(booking);

    var result = service.getMyBooking(
            TOKEN,
            booking.getId()
    );

    assertEquals(
            booking.getId(),
            result.bookingId()
    );

    assertEquals(
            booking.getBookingCode(),
            result.bookingCode()
    );

    assertEquals(
            BigDecimal.valueOf(150000),
            result.priceDetails().totalAmount()
    );

    assertEquals(
            "PENDING_PAYMENT",
            result.status()
    );
}

// UT02: Khong cho xem booking cua nguoi khac
@Test
void testGetOtherCustomerBooking() throws Exception {

    Booking booking = existingBooking();

    booking.setCustomerId(
            "690100000000000000000099"
    );

    when(mongoTemplate.findById(
            booking.getId(),
            Booking.class
    )).thenReturn(booking);

    AppException ex = assertThrows(
            AppException.class,
            () -> service.getMyBooking(
                    TOKEN,
                    booking.getId()
            )
    );

    assertEquals(
            HttpStatus.NOT_FOUND,
            ex.getStatus()
    );

    assertEquals(
            "BOOKING_NOT_FOUND",
            ex.getErrorCode()
    );
}

// UT03: ID booking khong hop le
@Test
void testGetBookingInvalidId() {

    AppException ex = assertThrows(
            AppException.class,
            () -> service.getMyBooking(TOKEN, "123")
    );

    assertEquals(
            HttpStatus.BAD_REQUEST,
            ex.getStatus()
    );

    assertEquals(
            "VALIDATION_ERROR",
            ex.getErrorCode()
    );

    verifyNoInteractions(mongoTemplate);
}

// UT04: Booking khong ton tai
@Test
void testGetBookingNotFound() {

    String bookingId = "000000000000000000000000";

    when(mongoTemplate.findById(
            bookingId,
            Booking.class
    )).thenReturn(null);

    AppException ex = assertThrows(
            AppException.class,
            () -> service.getMyBooking(
                    TOKEN,
                    bookingId
            )
    );

    assertEquals(
            HttpStatus.NOT_FOUND,
            ex.getStatus()
    );

    assertEquals(
            "BOOKING_NOT_FOUND",
            ex.getErrorCode()
    );
}

// UT05: Booking hop le, con thoi han giu cho va giu nguyen cac field cu cua BookingView
@Test
void testGetMyBookingEligibleAndPreservesLegacyFields() throws Exception {
    Booking booking = existingBooking();
    Instant fixedNow = booking.getCreatedAt().plusSeconds(60);

    when(mongoTemplate.findById(booking.getId(), Booking.class))
            .thenReturn(booking);

    var result = service.getMyBooking(TOKEN, booking.getId(), fixedNow);

    assertTrue(result.paymentEligible());
    assertNull(result.paymentIneligibleCode());
    assertNull(result.paymentIneligibleReason());
    assertEquals(fixedNow, result.serverTime());

    assertEquals(booking.getId(), result.bookingId());
    assertEquals(booking.getBookingCode(), result.bookingCode());
    assertEquals(booking.getCourtId(), result.courtId());
    assertEquals(booking.getItems(), result.items());
    assertEquals(booking.getTotalDurationMinutes(), result.totalDurationMinutes());
    assertEquals(booking.getPaymentOption(), result.paymentOption());
    assertEquals("PENDING_PAYMENT", result.status());
    assertEquals("UNPAID", result.paymentStatus());
    assertEquals(booking.getHoldExpiresAt(), result.holdExpiresAt());
    assertEquals(booking.getCancellationDeadline(), result.cancellationDeadline());
    assertNotNull(result.priceDetails());
    assertEquals(BigDecimal.valueOf(150000), result.priceDetails().originalAmount());
    assertEquals(BigDecimal.valueOf(150000), result.priceDetails().totalAmount());
    assertEquals(BigDecimal.valueOf(30000), result.priceDetails().depositRequired());
    assertEquals(BigDecimal.ZERO, result.priceDetails().paidAmount());
    assertEquals(BigDecimal.valueOf(150000), result.priceDetails().remainingAmount());
    assertEquals("VND", result.priceDetails().currency());

    verify(mongoTemplate, only()).findById(booking.getId(), Booking.class);
}

// UT06: Booking HOLD da het han va tai dung ranh gioi holdExpiresAt == now
@Test
void testGetMyBookingHoldExpiredAndExactBoundary() throws Exception {
    Booking booking = existingBooking();
    Instant boundary = booking.getHoldExpiresAt();

    when(mongoTemplate.findById(booking.getId(), Booking.class))
            .thenReturn(booking);

    var atBoundary = service.getMyBooking(TOKEN, booking.getId(), boundary);
    assertFalse(atBoundary.paymentEligible());
    assertEquals("HOLD_EXPIRED", atBoundary.paymentIneligibleCode());
    assertEquals("Thời hạn giữ chỗ đã hết.", atBoundary.paymentIneligibleReason());
    assertEquals(boundary, atBoundary.serverTime());
    assertEquals(booking.getId(), atBoundary.bookingId());

    var afterExpiry = service.getMyBooking(TOKEN, booking.getId(), boundary.plusSeconds(1));
    assertFalse(afterExpiry.paymentEligible());
    assertEquals("HOLD_EXPIRED", afterExpiry.paymentIneligibleCode());
}

// UT07: holdExpiresAt null
@Test
void testGetMyBookingHoldExpiresAtNull() throws Exception {
    Booking booking = existingBooking();
    booking.setHoldExpiresAt(null);

    when(mongoTemplate.findById(booking.getId(), Booking.class))
            .thenReturn(booking);

    var result = service.getMyBooking(TOKEN, booking.getId(), booking.getCreatedAt());

    assertFalse(result.paymentEligible());
    assertEquals("HOLD_EXPIRY_MISSING", result.paymentIneligibleCode());
    assertNotNull(result.paymentIneligibleReason());
    assertEquals(booking.getId(), result.bookingId());
}

// UT08: Booking da CONFIRMED, CANCELLED, EXPIRED, COMPLETED
@Test
void testGetMyBookingNonPendingStatuses() throws Exception {
    record StatusExpectation(String status, String paymentStatus, String expectedCode) {}
    List<StatusExpectation> cases = List.of(
            new StatusExpectation("CONFIRMED", "DEPOSIT_PAID", "BOOKING_ALREADY_CONFIRMED"),
            new StatusExpectation("CANCELLED", "REFUNDED", "BOOKING_CANCELLED"),
            new StatusExpectation("EXPIRED", "UNPAID", "BOOKING_EXPIRED"),
            new StatusExpectation("COMPLETED", "PAID", "BOOKING_COMPLETED")
    );

    for (StatusExpectation testCase : cases) {
        Booking booking = existingBooking();
        booking.setStatus(testCase.status());
        booking.setPaymentStatus(testCase.paymentStatus());

        when(mongoTemplate.findById(booking.getId(), Booking.class))
                .thenReturn(booking);

        var result = service.getMyBooking(TOKEN, booking.getId(), booking.getCreatedAt());

        assertFalse(result.paymentEligible());
        assertEquals(testCase.expectedCode(), result.paymentIneligibleCode());
        assertNotNull(result.paymentIneligibleReason());
        assertEquals(testCase.status(), result.status());
        assertEquals(booking.getBookingCode(), result.bookingCode());
    }
}

// UT09: Payment status khong phai UNPAID
@Test
void testGetMyBookingPaymentStatusNotUnpaid() throws Exception {
    for (String paymentStatus : List.of("DEPOSIT_PAID", "PAID", "PAYMENT_FAILED")) {
        Booking booking = existingBooking();
        booking.setPaymentStatus(paymentStatus);

        when(mongoTemplate.findById(booking.getId(), Booking.class))
                .thenReturn(booking);

        var result = service.getMyBooking(TOKEN, booking.getId(), booking.getCreatedAt());

        assertFalse(result.paymentEligible());
        assertEquals("PAYMENT_STATUS_NOT_ELIGIBLE", result.paymentIneligibleCode());
        assertNotNull(result.paymentIneligibleReason());
    }
}

// UT10: Tong tien bang 0, am hoac thieu priceDetails
@Test
void testGetMyBookingInvalidTotalAmount() throws Exception {
    for (BigDecimal invalidTotal : List.of(BigDecimal.ZERO, BigDecimal.valueOf(-50000))) {
        Booking booking = existingBooking();
        booking.getPriceDetails().setOriginalAmount(invalidTotal);
        booking.getPriceDetails().setRemainingAmount(invalidTotal);

        when(mongoTemplate.findById(booking.getId(), Booking.class))
                .thenReturn(booking);

        var result = service.getMyBooking(TOKEN, booking.getId(), booking.getCreatedAt());

        assertFalse(result.paymentEligible());
        assertEquals("INVALID_TOTAL_AMOUNT", result.paymentIneligibleCode());
    }

    Booking missingPrice = existingBooking();
    missingPrice.setPriceDetails(null);
    when(mongoTemplate.findById(missingPrice.getId(), Booking.class))
            .thenReturn(missingPrice);

    var missingResult = service.getMyBooking(TOKEN, missingPrice.getId(), missingPrice.getCreatedAt());
    assertFalse(missingResult.paymentEligible());
    assertEquals("INVALID_PRICE_DETAILS", missingResult.paymentIneligibleCode());
    assertNull(missingResult.priceDetails());
}

// UT11: Tien coc khong hop le va kiem tra quy tac HALF_UP
@Test
void testGetMyBookingInvalidDepositAndHalfUpRounding() throws Exception {
    Booking mismatchedDeposit = existingBooking();
    mismatchedDeposit.getPriceDetails().setDepositRequired(BigDecimal.valueOf(25000));

    when(mongoTemplate.findById(mismatchedDeposit.getId(), Booking.class))
            .thenReturn(mismatchedDeposit);

    var invalidResult = service.getMyBooking(
            TOKEN,
            mismatchedDeposit.getId(),
            mismatchedDeposit.getCreatedAt()
    );
    assertFalse(invalidResult.paymentEligible());
    assertEquals("INVALID_DEPOSIT_AMOUNT", invalidResult.paymentIneligibleCode());

    // 123458 * 20% = 24691.6 -> HALF_UP = 24692
    Booking roundedBooking = existingBooking();
    roundedBooking.getItems().get(0).setUnitPrice(BigDecimal.valueOf(123458));
    roundedBooking.getItems().get(0).setAmount(BigDecimal.valueOf(123458));
    roundedBooking.getPriceDetails().setOriginalAmount(BigDecimal.valueOf(123458));
    roundedBooking.getPriceDetails().setDepositRequired(BigDecimal.valueOf(24692));
    roundedBooking.getPriceDetails().setRemainingAmount(BigDecimal.valueOf(123458));

    when(mongoTemplate.findById(roundedBooking.getId(), Booking.class))
            .thenReturn(roundedBooking);

    var validRounded = service.getMyBooking(
            TOKEN,
            roundedBooking.getId(),
            roundedBooking.getCreatedAt()
    );
    assertTrue(validRounded.paymentEligible());
    assertNull(validRounded.paymentIneligibleCode());
}

// UT12: paidAmount hoac remainingAmount khong nhat quan hoac sai currency
@Test
void testGetMyBookingInconsistentAmountsAndCurrency() throws Exception {
    Booking paidNonZero = existingBooking();
    paidNonZero.getPriceDetails().setPaidAmount(BigDecimal.valueOf(10000));

    when(mongoTemplate.findById(paidNonZero.getId(), Booking.class))
            .thenReturn(paidNonZero);

    var paidResult = service.getMyBooking(TOKEN, paidNonZero.getId(), paidNonZero.getCreatedAt());
    assertFalse(paidResult.paymentEligible());
    assertEquals("INCONSISTENT_PAYMENT_AMOUNTS", paidResult.paymentIneligibleCode());

    Booking wrongRemaining = existingBooking();
    wrongRemaining.getPriceDetails().setRemainingAmount(BigDecimal.valueOf(120000));

    when(mongoTemplate.findById(wrongRemaining.getId(), Booking.class))
            .thenReturn(wrongRemaining);

    var remainingResult = service.getMyBooking(TOKEN, wrongRemaining.getId(), wrongRemaining.getCreatedAt());
    assertFalse(remainingResult.paymentEligible());
    assertEquals("INCONSISTENT_PAYMENT_AMOUNTS", remainingResult.paymentIneligibleCode());

    Booking wrongCurrency = existingBooking();
    wrongCurrency.getPriceDetails().setCurrency("USD");

    when(mongoTemplate.findById(wrongCurrency.getId(), Booking.class))
            .thenReturn(wrongCurrency);

    var currencyResult = service.getMyBooking(TOKEN, wrongCurrency.getId(), wrongCurrency.getCreatedAt());
    assertFalse(currencyResult.paymentEligible());
    assertEquals("INVALID_CURRENCY", currencyResult.paymentIneligibleCode());
}

// UT13: Booking khong co items hop le
@Test
void testGetMyBookingInvalidItems() throws Exception {
    Booking emptyItems = existingBooking();
    emptyItems.setItems(List.of());

    when(mongoTemplate.findById(emptyItems.getId(), Booking.class))
            .thenReturn(emptyItems);

    var emptyResult = service.getMyBooking(TOKEN, emptyItems.getId(), emptyItems.getCreatedAt());
    assertFalse(emptyResult.paymentEligible());
    assertEquals("INVALID_BOOKING_ITEMS", emptyResult.paymentIneligibleCode());

    Booking badRange = existingBooking();
    Instant start = badRange.getItems().get(0).getStartAt();
    badRange.getItems().get(0).setEndAt(start);

    when(mongoTemplate.findById(badRange.getId(), Booking.class))
            .thenReturn(badRange);

    var rangeResult = service.getMyBooking(TOKEN, badRange.getId(), badRange.getCreatedAt());
    assertFalse(rangeResult.paymentEligible());
    assertEquals("INVALID_BOOKING_ITEMS", rangeResult.paymentIneligibleCode());
}

// UT14: Khung gio da bat dau hoac da qua
@Test
void testGetMyBookingSlotAlreadyStarted() throws Exception {
    Booking booking = existingBooking();
    Instant slotStart = booking.getItems().get(0).getStartAt();
    booking.setHoldExpiresAt(slotStart.plusSeconds(1800));

    when(mongoTemplate.findById(booking.getId(), Booking.class))
            .thenReturn(booking);

    var atStart = service.getMyBooking(TOKEN, booking.getId(), slotStart);
    assertFalse(atStart.paymentEligible());
    assertEquals("SLOT_ALREADY_STARTED", atStart.paymentIneligibleCode());

    var afterStart = service.getMyBooking(TOKEN, booking.getId(), slotStart.plusSeconds(300));
    assertFalse(afterStart.paymentEligible());
    assertEquals("SLOT_ALREADY_STARTED", afterStart.paymentIneligibleCode());
}

// UT15: Kiem tra tinh nhat quan ngay, thoi luong, don gia va chong lan cua items
@Test
void testGetMyBookingStrictItemAndTotalConsistency() throws Exception {
    Booking mismatchedDate = existingBooking();
    mismatchedDate.getItems().get(0).setBookingDate(date.plusDays(1).toString());
    when(mongoTemplate.findById(mismatchedDate.getId(), Booking.class)).thenReturn(mismatchedDate);
    assertEquals(
            "INVALID_BOOKING_ITEMS",
            service.getMyBooking(TOKEN, mismatchedDate.getId(), mismatchedDate.getCreatedAt()).paymentIneligibleCode()
    );

    Booking mismatchedDuration = existingBooking();
    mismatchedDuration.getItems().get(0).setDurationMinutes(90);
    when(mongoTemplate.findById(mismatchedDuration.getId(), Booking.class)).thenReturn(mismatchedDuration);
    assertEquals(
            "INVALID_BOOKING_ITEMS",
            service.getMyBooking(TOKEN, mismatchedDuration.getId(), mismatchedDuration.getCreatedAt()).paymentIneligibleCode()
    );

    Booking mismatchedTotalDuration = existingBooking();
    mismatchedTotalDuration.setTotalDurationMinutes(120);
    when(mongoTemplate.findById(mismatchedTotalDuration.getId(), Booking.class)).thenReturn(mismatchedTotalDuration);
    assertEquals(
            "INVALID_BOOKING_ITEMS",
            service.getMyBooking(TOKEN, mismatchedTotalDuration.getId(), mismatchedTotalDuration.getCreatedAt()).paymentIneligibleCode()
    );

    Booking nullUnitPrice = existingBooking();
    nullUnitPrice.getItems().get(0).setUnitPrice(null);
    when(mongoTemplate.findById(nullUnitPrice.getId(), Booking.class)).thenReturn(nullUnitPrice);
    assertEquals(
            "INVALID_BOOKING_ITEMS",
            service.getMyBooking(TOKEN, nullUnitPrice.getId(), nullUnitPrice.getCreatedAt()).paymentIneligibleCode()
    );

    Booking mismatchedItemAmount = existingBooking();
    mismatchedItemAmount.getItems().get(0).setAmount(BigDecimal.valueOf(140000));
    when(mongoTemplate.findById(mismatchedItemAmount.getId(), Booking.class)).thenReturn(mismatchedItemAmount);
    assertEquals(
            "INVALID_BOOKING_ITEMS",
            service.getMyBooking(TOKEN, mismatchedItemAmount.getId(), mismatchedItemAmount.getCreatedAt()).paymentIneligibleCode()
    );

    Booking overlappingItems = existingBooking();
    BookingItem first = overlappingItems.getItems().get(0);
    BookingItem overlap = BookingItem.builder()
            .bookingDate(date.toString())
            .startAt(first.getStartAt().plusSeconds(1800))
            .endAt(first.getEndAt().plusSeconds(1800))
            .durationMinutes(60)
            .unitPrice(BigDecimal.valueOf(150000))
            .amount(BigDecimal.valueOf(150000))
            .build();
    overlappingItems.setItems(List.of(first, overlap));
    overlappingItems.setTotalDurationMinutes(120);
    when(mongoTemplate.findById(overlappingItems.getId(), Booking.class)).thenReturn(overlappingItems);
    assertEquals(
            "INVALID_BOOKING_ITEMS",
            service.getMyBooking(TOKEN, overlappingItems.getId(), overlappingItems.getCreatedAt()).paymentIneligibleCode()
    );

    Booking mismatchedTotalAmount = existingBooking();
    mismatchedTotalAmount.getPriceDetails().setOriginalAmount(BigDecimal.valueOf(200000));
    mismatchedTotalAmount.getPriceDetails().setDepositRequired(BigDecimal.valueOf(40000));
    mismatchedTotalAmount.getPriceDetails().setRemainingAmount(BigDecimal.valueOf(200000));
    when(mongoTemplate.findById(mismatchedTotalAmount.getId(), Booking.class)).thenReturn(mismatchedTotalAmount);
    assertEquals(
            "INCONSISTENT_BOOKING_AMOUNT",
            service.getMyBooking(TOKEN, mismatchedTotalAmount.getId(), mismatchedTotalAmount.getCreatedAt()).paymentIneligibleCode()
    );
}

// Kiem tra lay lich su dat san thanh cong
@Test
void testGetMyBookingsSuccess() throws Exception {
    Booking booking = existingBooking();

    when(mongoTemplate.count(any(Query.class), eq(Booking.class)))
            .thenReturn(1L);

    when(mongoTemplate.find(any(Query.class), eq(Booking.class)))
            .thenReturn(List.of(booking));

    var result = service.getMyBookings(
            TOKEN, null, null, 0, 10, "createdAt,desc"
    );

    assertEquals(1, result.data().size());
    assertEquals(booking.getId(), result.data().get(0).bookingId());
    assertEquals(1L, result.meta().get("totalElements"));
    assertEquals(1L, result.meta().get("totalPages"));
    assertEquals(false, result.meta().get("hasNext"));

    ArgumentCaptor<Query> captor =
            ArgumentCaptor.forClass(Query.class);

    verify(mongoTemplate).find(
            captor.capture(), eq(Booking.class)
    );

    // Kiem tra truy van chi lay don cua chinh khach hang
    assertEquals(
            CUSTOMER_ID,
            captor.getValue().getQueryObject().get("customerId")
    );
}

// Kiem tra khach hang chua dang nhap
@Test
void testGetMyBookingsUnauthorized() {
    when(authHelper.authenticateCustomer(TOKEN))
            .thenThrow(new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "UNAUTHORIZED",
                    "Vui long dang nhap"
            ));

    AppException ex = assertThrows(
            AppException.class,
            () -> service.getMyBookings(
                    TOKEN, null, null, 0, 10, "createdAt,desc"
            )
    );

    assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatus());
    verifyNoInteractions(mongoTemplate);
}

// Kiem tra tai khoan OWNER khong co quyen CUSTOMER
@Test
void testGetMyBookingsForbidden() {
    mockCustomer(List.of("OWNER"));

    AppException ex = assertThrows(
            AppException.class,
            () -> service.getMyBookings(
                    TOKEN, null, null, 0, 10, "createdAt,desc"
            )
    );

    assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    verifyNoInteractions(mongoTemplate);
}

// Kiem tra tham so phan trang khong hop le
@Test
void testGetMyBookingsInvalidPagination() {
    assertThrows(AppException.class,
            () -> service.getMyBookings(
                    TOKEN, null, null, -1, 10, "createdAt,desc"
            ));

    assertThrows(AppException.class,
            () -> service.getMyBookings(
                    TOKEN, null, null, 0, 0, "createdAt,desc"
            ));

    assertThrows(AppException.class,
            () -> service.getMyBookings(
                    TOKEN, null, null, 0, 101, "createdAt,desc"
            ));

    verifyNoInteractions(mongoTemplate);
}

// Kiem tra bo loc khong hop le
@Test
void testGetMyBookingsInvalidFilter() {
    assertThrows(AppException.class,
            () -> service.getMyBookings(
                    TOKEN, "ABC", null, 0, 10, "createdAt,desc"
            ));

    assertThrows(AppException.class,
            () -> service.getMyBookings(
                    TOKEN, null, "a".repeat(101), 0, 10, "createdAt,desc"
            ));

    assertThrows(AppException.class,
            () -> service.getMyBookings(
                    TOKEN, null, null, 0, 10, "customerId,asc"
            ));

    verifyNoInteractions(mongoTemplate);
}

// Kiem tra lich su rong
@Test
void testGetMyBookingsEmpty() {
    when(mongoTemplate.count(any(Query.class), eq(Booking.class)))
            .thenReturn(0L);

    when(mongoTemplate.find(any(Query.class), eq(Booking.class)))
            .thenReturn(List.of());

    var result = service.getMyBookings(
            TOKEN, null, null, 0, 10, "createdAt,desc"
    );

    assertTrue(result.data().isEmpty());
    assertEquals(0L, result.meta().get("totalElements"));
    assertEquals(0L, result.meta().get("totalPages"));
    assertEquals(false, result.meta().get("hasNext"));
}


}


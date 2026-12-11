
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

    // TC04: MongoDB khong ho tro transaction
    @Test
    void testTransactionNotAvailable() throws Exception {
        when(mongoTemplate.findById(
                expectedBookingId(),
                Booking.class
        )).thenReturn(null);

        when(mongoTemplate.executeCommand(
                new Document("hello", 1)
        )).thenReturn(
                new Document("isWritablePrimary", true)
        );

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
                "TRANSACTION_NOT_AVAILABLE",
                ex.getErrorCode()
        );

        verifyNoInteractions(
                bookingService,
                mongoDatabaseFactory
        );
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

}


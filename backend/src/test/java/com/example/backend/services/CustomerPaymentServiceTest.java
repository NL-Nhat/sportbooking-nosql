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
import com.example.backend.services.CustomerPaymentService.PreparedPayment;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerPaymentServiceTest {

    private AuthHelper authHelper;
    private BookingRepository bookingRepository;
    private BookingSlotRepository bookingSlotRepository;
    private PaymentRepository paymentRepository;
    private CustomerBookingReservationService reservationService;
    private CustomerPaymentService service;

    private static final String TOKEN = "Bearer customer-token";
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

        reservationService = new CustomerBookingReservationService(
                authHelper,
                mock(CustomerBookingService.class),
                mock(MongoDatabaseFactory.class),
                mock(MongoTemplate.class)
        );

        service = new CustomerPaymentService(
                authHelper,
                bookingRepository,
                bookingSlotRepository,
                paymentRepository,
                reservationService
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

    private Booking validBooking() {
        Instant start1 = OffsetDateTime.parse(futureDate + "T08:00:00+07:00").toInstant();
        Instant end1 = OffsetDateTime.parse(futureDate + "T09:00:00+07:00").toInstant();
        Instant start2 = OffsetDateTime.parse(futureDate + "T09:00:00+07:00").toInstant();
        Instant end2 = OffsetDateTime.parse(futureDate + "T10:00:00+07:00").toInstant();
        Instant holdExpiresAt = now.plusSeconds(3600);

        BookingItem item1 = BookingItem.builder()
                .bookingDate(futureDate.toString())
                .startAt(start1)
                .endAt(end1)
                .durationMinutes(60)
                .unitPrice(BigDecimal.valueOf(400000))
                .amount(BigDecimal.valueOf(400000))
                .build();

        BookingItem item2 = BookingItem.builder()
                .bookingDate(futureDate.toString())
                .startAt(start2)
                .endAt(end2)
                .durationMinutes(60)
                .unitPrice(BigDecimal.valueOf(600000))
                .amount(BigDecimal.valueOf(600000))
                .build();

        PriceDetails priceDetails = PriceDetails.builder()
                .originalAmount(BigDecimal.valueOf(1000000))
                .depositRequired(BigDecimal.valueOf(200000))
                .paidAmount(BigDecimal.ZERO)
                .remainingAmount(BigDecimal.valueOf(1000000))
                .currency("VND")
                .build();

        return Booking.builder()
                .id(BOOKING_ID)
                .bookingCode("SB-TEST-100")
                .customerId(CUSTOMER_ID)
                .facilityId(FACILITY_ID)
                .courtId(COURT_ID)
                .items(List.of(item1, item2))
                .totalDurationMinutes(120)
                .priceDetails(priceDetails)
                .paymentOption("DEPOSIT_20_PERCENT")
                .status("PENDING_PAYMENT")
                .paymentStatus("UNPAID")
                .holdExpiresAt(holdExpiresAt)
                .cancellationDeadline(now.plusSeconds(86400))
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    private List<BookingSlot> matchingSlots(Booking booking) {
        return booking.getItems().stream()
                .map(item -> BookingSlot.builder()
                        .id(new ObjectId().toHexString())
                        .courtId(booking.getCourtId())
                        .bookingId(booking.getId())
                        .slotDate(item.getBookingDate())
                        .startAt(item.getStartAt())
                        .endAt(item.getEndAt())
                        .status("HOLD")
                        .expiresAt(booking.getHoldExpiresAt())
                        .createdAt(now)
                        .updatedAt(now)
                        .build())
                .toList();
    }

    private void stubValidRepositories(Booking booking) {
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));
        when(bookingSlotRepository.findByBookingId(booking.getId())).thenReturn(matchingSlots(booking));
        when(paymentRepository.findByBookingIdOrderByCreatedAtDesc(booking.getId())).thenReturn(List.of());
    }

    private void verifyNoDatabaseWrites() {
        verify(bookingRepository, never()).save(any());
        verify(bookingRepository, never()).saveAll(any());
        verify(bookingRepository, never()).delete(any());
        verify(bookingSlotRepository, never()).save(any());
        verify(bookingSlotRepository, never()).saveAll(any());
        verify(bookingSlotRepository, never()).delete(any());
        verify(paymentRepository, never()).save(any());
        verify(paymentRepository, never()).saveAll(any());
        verify(paymentRepository, never()).delete(any());
    }

    // TC01, TC03, TC24, TC25: Chuan bi dat coc 20% thanh cong, khong ghi DB
    @Test
    void testPrepareDepositPaymentSuccess() {
        Booking booking = validBooking();
        stubValidRepositories(booking);

        PreparedPayment result = service.preparePayment(
                TOKEN,
                booking.getId(),
                new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT"),
                now
        );

        assertEquals(booking, result.booking());
        assertEquals("DEPOSIT_20_PERCENT", result.paymentOption());
        assertEquals(0, BigDecimal.valueOf(800000).compareTo(result.projectedRemainingAmount()));

        Payment payment = result.payment();
        assertNotNull(payment);
        assertTrue(ObjectId.isValid(payment.getId()));
        assertEquals(booking.getId(), payment.getBookingId());
        assertEquals(CUSTOMER_ID, payment.getCustomerId());
        assertEquals("DEPOSIT", payment.getPaymentType());
        assertEquals(0, BigDecimal.valueOf(200000).compareTo(payment.getAmount()));
        assertEquals("VND", payment.getCurrency());
        assertEquals("ONLINE", payment.getMethod());
        assertEquals("PENDING", payment.getStatus());
        assertEquals(now, payment.getCreatedAt());
        assertEquals(now, payment.getUpdatedAt());
        assertNull(payment.getPaidAt());
        assertNull(payment.getProvider());
        assertNull(payment.getTransactionCode());
        assertNull(payment.getProviderEventId());

        verifyNoDatabaseWrites();
    }

    // TC02, TC03: Chuan bi thanh toan 100% thanh cong va khong thay doi booking.paymentOption
    @Test
    void testPrepareFullPaymentSuccessAndPreservesBookingPaymentOption() {
        Booking booking = validBooking();
        stubValidRepositories(booking);

        PreparedPayment result = service.preparePayment(
                TOKEN,
                booking.getId(),
                new CreateCustomerPaymentRequest("FULL_PAYMENT"),
                now
        );

        assertEquals("FULL_PAYMENT", result.paymentOption());
        assertEquals(0, BigDecimal.ZERO.compareTo(result.projectedRemainingAmount()));
        assertEquals("DEPOSIT_20_PERCENT", booking.getPaymentOption());

        Payment payment = result.payment();
        assertEquals("FULL", payment.getPaymentType());
        assertEquals(0, BigDecimal.valueOf(1000000).compareTo(payment.getAmount()));
        assertEquals("PENDING", payment.getStatus());
        assertNull(payment.getPaidAt());

        verifyNoDatabaseWrites();
    }

    // TC04: Tien coc lam tron HALF_UP chinh xac
    @Test
    void testPrepareDepositHalfUpRounding() {
        Booking booking = validBooking();
        BookingItem item = BookingItem.builder()
                .bookingDate(futureDate.toString())
                .startAt(booking.getItems().get(0).getStartAt())
                .endAt(booking.getItems().get(0).getEndAt())
                .durationMinutes(60)
                .unitPrice(BigDecimal.valueOf(123458))
                .amount(BigDecimal.valueOf(123458))
                .build();
        booking.setItems(List.of(item));
        booking.setTotalDurationMinutes(60);
        booking.setPriceDetails(PriceDetails.builder()
                .originalAmount(BigDecimal.valueOf(123458))
                .depositRequired(BigDecimal.valueOf(24692))
                .paidAmount(BigDecimal.ZERO)
                .remainingAmount(BigDecimal.valueOf(123458))
                .currency("VND")
                .build());
        stubValidRepositories(booking);

        PreparedPayment result = service.preparePayment(
                TOKEN,
                booking.getId(),
                new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT"),
                now
        );

        assertEquals(0, BigDecimal.valueOf(24692).compareTo(result.payment().getAmount()));
        assertEquals(0, BigDecimal.valueOf(98766).compareTo(result.projectedRemainingAmount()));
        verifyNoDatabaseWrites();
    }

    // TC05, TC06: Request null, thieu paymentOption hoac paymentOption khong hop le
    @Test
    void testInvalidOrMissingPaymentOption() {
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(
                AppException.class,
                () -> service.preparePayment(TOKEN, BOOKING_ID, null, now)
        ).getStatus());

        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(
                AppException.class,
                () -> service.preparePayment(TOKEN, BOOKING_ID, new CreateCustomerPaymentRequest(null), now)
        ).getStatus());

        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(
                AppException.class,
                () -> service.preparePayment(TOKEN, BOOKING_ID, new CreateCustomerPaymentRequest("  "), now)
        ).getStatus());

        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(
                AppException.class,
                () -> service.preparePayment(TOKEN, BOOKING_ID, new CreateCustomerPaymentRequest("REMAINING"), now)
        ).getStatus());

        verifyNoInteractions(bookingRepository, bookingSlotRepository, paymentRepository);
    }

    // TC07: BookingId khong hop le
    @Test
    void testInvalidBookingId() {
        AppException ex = assertThrows(
                AppException.class,
                () -> service.preparePayment(
                        TOKEN,
                        "invalid-id",
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT"),
                        now
                )
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("VALIDATION_ERROR", ex.getErrorCode());
        verifyNoInteractions(bookingRepository, bookingSlotRepository, paymentRepository);
    }

    // TC08: Chua dang nhap
    @Test
    void testUnauthenticated() {
        when(authHelper.authenticateCustomer(TOKEN))
                .thenThrow(new AppException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Vui lòng đăng nhập"));

        AppException ex = assertThrows(
                AppException.class,
                () -> service.preparePayment(
                        TOKEN,
                        BOOKING_ID,
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT"),
                        now
                )
        );
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatus());
        verifyNoInteractions(bookingRepository, bookingSlotRepository, paymentRepository);
    }

    // TC09: Khong co role CUSTOMER
    @Test
    void testForbiddenNonCustomer() {
        mockCustomer(List.of("OWNER"));

        AppException ex = assertThrows(
                AppException.class,
                () -> service.preparePayment(
                        TOKEN,
                        BOOKING_ID,
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT"),
                        now
                )
        );
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("FORBIDDEN_CUSTOMER_ONLY", ex.getErrorCode());
        verifyNoInteractions(bookingRepository, bookingSlotRepository, paymentRepository);
    }

    // TC10, TC11: Booking khong ton tai hoac thuoc khach hang khac
    @Test
    void testBookingNotFoundOrOwnedByAnotherCustomer() {
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.empty());
        AppException notFound = assertThrows(
                AppException.class,
                () -> service.preparePayment(
                        TOKEN,
                        BOOKING_ID,
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT"),
                        now
                )
        );
        assertEquals(HttpStatus.NOT_FOUND, notFound.getStatus());
        assertEquals("BOOKING_NOT_FOUND", notFound.getErrorCode());

        Booking otherBooking = validBooking();
        otherBooking.setCustomerId(OTHER_CUSTOMER_ID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(otherBooking));
        AppException otherEx = assertThrows(
                AppException.class,
                () -> service.preparePayment(
                        TOKEN,
                        BOOKING_ID,
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT"),
                        now
                )
        );
        assertEquals(HttpStatus.NOT_FOUND, otherEx.getStatus());
        assertEquals("BOOKING_NOT_FOUND", otherEx.getErrorCode());
        verifyNoDatabaseWrites();
    }

    // TC12: Booking het han giu cho (bao gom ranh gioi holdExpiresAt == now)
    @Test
    void testBookingHoldExpiredAtBoundaryAndAfter() {
        Booking booking = validBooking();
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));

        AppException atBoundary = assertThrows(
                AppException.class,
                () -> service.preparePayment(
                        TOKEN,
                        booking.getId(),
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT"),
                        booking.getHoldExpiresAt()
                )
        );
        assertEquals(HttpStatus.CONFLICT, atBoundary.getStatus());
        assertEquals("HOLD_EXPIRED", atBoundary.getErrorCode());

        AppException afterExpiry = assertThrows(
                AppException.class,
                () -> service.preparePayment(
                        TOKEN,
                        booking.getId(),
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT"),
                        booking.getHoldExpiresAt().plusSeconds(1)
                )
        );
        assertEquals(HttpStatus.CONFLICT, afterExpiry.getStatus());
        assertEquals("HOLD_EXPIRED", afterExpiry.getErrorCode());
        verifyNoInteractions(bookingSlotRepository, paymentRepository);
    }

    // TC13, TC14: Booking CONFIRMED, CANCELLED hoac paymentStatus khac UNPAID
    @Test
    void testBookingStatusOrPaymentStatusNotEligible() {
        Booking confirmed = validBooking();
        confirmed.setStatus("CONFIRMED");
        when(bookingRepository.findById(confirmed.getId())).thenReturn(Optional.of(confirmed));
        AppException confirmedEx = assertThrows(
                AppException.class,
                () -> service.preparePayment(
                        TOKEN,
                        confirmed.getId(),
                        new CreateCustomerPaymentRequest("FULL_PAYMENT"),
                        now
                )
        );
        assertEquals(HttpStatus.CONFLICT, confirmedEx.getStatus());
        assertEquals("BOOKING_ALREADY_CONFIRMED", confirmedEx.getErrorCode());

        Booking cancelled = validBooking();
        cancelled.setStatus("CANCELLED");
        when(bookingRepository.findById(cancelled.getId())).thenReturn(Optional.of(cancelled));
        AppException cancelledEx = assertThrows(
                AppException.class,
                () -> service.preparePayment(
                        TOKEN,
                        cancelled.getId(),
                        new CreateCustomerPaymentRequest("FULL_PAYMENT"),
                        now
                )
        );
        assertEquals(HttpStatus.CONFLICT, cancelledEx.getStatus());
        assertEquals("BOOKING_CANCELLED", cancelledEx.getErrorCode());

        Booking paidStatus = validBooking();
        paidStatus.setPaymentStatus("DEPOSIT_PAID");
        when(bookingRepository.findById(paidStatus.getId())).thenReturn(Optional.of(paidStatus));
        AppException paymentStatusEx = assertThrows(
                AppException.class,
                () -> service.preparePayment(
                        TOKEN,
                        paidStatus.getId(),
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT"),
                        now
                )
        );
        assertEquals(HttpStatus.CONFLICT, paymentStatusEx.getStatus());
        assertEquals("PAYMENT_STATUS_NOT_ELIGIBLE", paymentStatusEx.getErrorCode());
    }

    // TC15, TC16: Du lieu gia khong hop le hoac tong gia items != originalAmount
    @Test
    void testInvalidPriceDetailsOrInconsistentItemsTotal() {
        Booking badDeposit = validBooking();
        badDeposit.getPriceDetails().setDepositRequired(BigDecimal.valueOf(150000));
        when(bookingRepository.findById(badDeposit.getId())).thenReturn(Optional.of(badDeposit));
        AppException depositEx = assertThrows(
                AppException.class,
                () -> service.preparePayment(
                        TOKEN,
                        badDeposit.getId(),
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT"),
                        now
                )
        );
        assertEquals(HttpStatus.CONFLICT, depositEx.getStatus());
        assertEquals("INVALID_DEPOSIT_AMOUNT", depositEx.getErrorCode());

        Booking mismatchedSum = validBooking();
        mismatchedSum.getItems().get(0).setUnitPrice(BigDecimal.valueOf(500000));
        mismatchedSum.getItems().get(0).setAmount(BigDecimal.valueOf(500000));
        when(bookingRepository.findById(mismatchedSum.getId())).thenReturn(Optional.of(mismatchedSum));
        AppException sumEx = assertThrows(
                AppException.class,
                () -> service.preparePayment(
                        TOKEN,
                        mismatchedSum.getId(),
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT"),
                        now
                )
        );
        assertEquals(HttpStatus.CONFLICT, sumEx.getStatus());
        assertEquals("INCONSISTENT_BOOKING_AMOUNT", sumEx.getErrorCode());
    }

    // TC17, TC18: Thieu slot, thua slot hoac trung slot
    @Test
    void testMissingExtraOrDuplicateBookingSlots() {
        Booking booking = validBooking();
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));
        List<BookingSlot> validSlots = matchingSlots(booking);

        // Thieu 1 slot
        when(bookingSlotRepository.findByBookingId(booking.getId()))
                .thenReturn(List.of(validSlots.get(0)));
        assertSlotsRejected(booking.getId());

        // Thua 1 slot
        BookingSlot extraSlot = BookingSlot.builder()
                .id(new ObjectId().toHexString())
                .courtId(booking.getCourtId())
                .bookingId(booking.getId())
                .slotDate(futureDate.toString())
                .startAt(OffsetDateTime.parse(futureDate + "T10:00:00+07:00").toInstant())
                .endAt(OffsetDateTime.parse(futureDate + "T11:00:00+07:00").toInstant())
                .status("HOLD")
                .expiresAt(booking.getHoldExpiresAt())
                .build();
        when(bookingSlotRepository.findByBookingId(booking.getId()))
                .thenReturn(List.of(validSlots.get(0), validSlots.get(1), extraSlot));
        assertSlotsRejected(booking.getId());

        // Trung slot (2 slot cung khung gio item 0)
        BookingSlot duplicateFirst = BookingSlot.builder()
                .id(new ObjectId().toHexString())
                .courtId(booking.getCourtId())
                .bookingId(booking.getId())
                .slotDate(validSlots.get(0).getSlotDate())
                .startAt(validSlots.get(0).getStartAt())
                .endAt(validSlots.get(0).getEndAt())
                .status("HOLD")
                .expiresAt(booking.getHoldExpiresAt())
                .build();
        when(bookingSlotRepository.findByBookingId(booking.getId()))
                .thenReturn(List.of(validSlots.get(0), duplicateFirst));
        assertSlotsRejected(booking.getId());
    }

    // TC19, TC20, TC21: Slot sai thoi gian/courtId, khong HOLD, het han hoac thieu expiresAt
    @Test
    void testInvalidSlotAttributesStatusOrExpiry() {
        Booking booking = validBooking();
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));

        // Sai courtId
        List<BookingSlot> wrongCourt = matchingSlots(booking);
        wrongCourt.get(0).setCourtId("690100000000000000000088");
        when(bookingSlotRepository.findByBookingId(booking.getId())).thenReturn(wrongCourt);
        assertSlotsRejected(booking.getId());

        // Sai thoi gian
        List<BookingSlot> wrongTime = matchingSlots(booking);
        wrongTime.get(1).setEndAt(wrongTime.get(1).getEndAt().plusSeconds(60));
        when(bookingSlotRepository.findByBookingId(booking.getId())).thenReturn(wrongTime);
        assertSlotsRejected(booking.getId());

        // Khong con HOLD (RELEASED / BOOKED)
        for (String status : List.of("RELEASED", "BOOKED")) {
            List<BookingSlot> badStatus = matchingSlots(booking);
            badStatus.get(0).setStatus(status);
            when(bookingSlotRepository.findByBookingId(booking.getId())).thenReturn(badStatus);
            assertSlotsRejected(booking.getId());
        }

        // Thieu expiresAt
        List<BookingSlot> missingExpiry = matchingSlots(booking);
        missingExpiry.get(0).setExpiresAt(null);
        when(bookingSlotRepository.findByBookingId(booking.getId())).thenReturn(missingExpiry);
        assertSlotsRejected(booking.getId());

        // expiresAt khong khop holdExpiresAt cua booking
        List<BookingSlot> mismatchedExpiry = matchingSlots(booking);
        mismatchedExpiry.get(0).setExpiresAt(booking.getHoldExpiresAt().minusSeconds(1));
        when(bookingSlotRepository.findByBookingId(booking.getId())).thenReturn(mismatchedExpiry);
        assertSlotsRejected(booking.getId());
    }

    // TC22, TC23: Da co giao dich PAID hoac PENDING; giao dich FAILED van duoc phep chuan bi lai
    @Test
    void testExistingPaidPendingAndFailedPayments() {
        Booking booking = validBooking();
        stubValidRepositories(booking);

        // Da co giao dich DEPOSIT PAID
        Payment paidDeposit = Payment.builder()
                .id(new ObjectId().toHexString())
                .bookingId(booking.getId())
                .paymentType("DEPOSIT")
                .status("PAID")
                .build();
        when(paymentRepository.findByBookingIdOrderByCreatedAtDesc(booking.getId()))
                .thenReturn(List.of(paidDeposit));

        AppException paidEx = assertThrows(
                AppException.class,
                () -> service.preparePayment(
                        TOKEN,
                        booking.getId(),
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT"),
                        now
                )
        );
        assertEquals(HttpStatus.CONFLICT, paidEx.getStatus());
        assertEquals("INITIAL_PAYMENT_ALREADY_PAID", paidEx.getErrorCode());

        // Da co giao dich PENDING
        Payment pendingPayment = Payment.builder()
                .id(new ObjectId().toHexString())
                .bookingId(booking.getId())
                .paymentType("DEPOSIT")
                .status("PENDING")
                .build();
        when(paymentRepository.findByBookingIdOrderByCreatedAtDesc(booking.getId()))
                .thenReturn(List.of(pendingPayment));

        AppException pendingEx = assertThrows(
                AppException.class,
                () -> service.preparePayment(
                        TOKEN,
                        booking.getId(),
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT"),
                        now
                )
        );
        assertEquals(HttpStatus.CONFLICT, pendingEx.getStatus());
        assertEquals("PAYMENT_ALREADY_PENDING", pendingEx.getErrorCode());

        // Chi co lich su FAILED -> van cho phep chuan bi giao dich moi
        Payment failedPayment = Payment.builder()
                .id(new ObjectId().toHexString())
                .bookingId(booking.getId())
                .paymentType("DEPOSIT")
                .status("FAILED")
                .build();
        when(paymentRepository.findByBookingIdOrderByCreatedAtDesc(booking.getId()))
                .thenReturn(List.of(failedPayment));

        PreparedPayment retried = service.preparePayment(
                TOKEN,
                booking.getId(),
                new CreateCustomerPaymentRequest("FULL_PAYMENT"),
                now
        );
        assertEquals("FULL", retried.payment().getPaymentType());
        assertEquals("PENDING", retried.payment().getStatus());
        verifyNoDatabaseWrites();
    }

    private void assertSlotsRejected(String bookingId) {
        AppException ex = assertThrows(
                AppException.class,
                () -> service.preparePayment(
                        TOKEN,
                        bookingId,
                        new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT"),
                        now
                )
        );
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("BOOKING_SLOTS_NOT_AVAILABLE", ex.getErrorCode());
        verifyNoDatabaseWrites();
    }
}

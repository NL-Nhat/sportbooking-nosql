
package com.example.backend.services;

import com.example.backend.dtos.booking.CreateCustomerBookingRequest;
import com.example.backend.dtos.booking.CreateCustomerBookingRequest.BookingItemRequest;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Court;
import com.example.backend.models.User;
import com.example.backend.repositories.CourtRepository;
import com.example.backend.security.AuthHelper;
import com.example.backend.services.PublicCourtAvailabilityService.AvailabilitySlotView;
import com.example.backend.services.PublicCourtAvailabilityService.AvailabilityView;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerBookingServiceTest {

    private AuthHelper authHelper;
    private CourtRepository courtRepository;
    private PublicCourtAvailabilityService availabilityService;
    private CustomerBookingService service;

    private static final ZoneId ZONE =
            ZoneId.of("Asia/Ho_Chi_Minh");

    private static final String TOKEN =
            "Bearer test-token";

    private static final String CUSTOMER_ID =
            "690100000000000000000001";

    private static final String COURT_ID =
            "690100000000000000000002";

    private static final String FACILITY_ID =
            "690100000000000000000003";

    private LocalDate date;

    @BeforeEach
    void setUp() {
        authHelper = mock(AuthHelper.class);
        courtRepository = mock(CourtRepository.class);
        availabilityService =
                mock(PublicCourtAvailabilityService.class);

        service = new CustomerBookingService(
                authHelper,
                courtRepository,
                availabilityService
        );

        date = LocalDate.now(ZONE).plusDays(2);

        mockCustomer(List.of("CUSTOMER"));
    }

    // Gia lap tai khoan
    private void mockCustomer(List<String> roles) {
        User customer = User.builder()
                .id(CUSTOMER_ID)
                .fullName("Nguyen Van A")
                .status("ACTIVE")
                .roles(roles)
                .build();

        when(authHelper.authenticateCustomer(TOKEN))
                .thenReturn(customer);
    }

    // Gia lap san
    private void mockCourt() {
        Court court = Court.builder()
                .id(COURT_ID)
                .facilityId(FACILITY_ID)
                .name("San bong so 1")
                .status("AVAILABLE")
                .build();

        when(courtRepository.findById(COURT_ID))
                .thenReturn(Optional.of(court));
    }

    // Tao timestamp theo mui gio Viet Nam
    private String dateTime(String time) {
        return date + "T" + time + ":00+07:00";
    }

    // Tao khung gio trong request
    private BookingItemRequest item(
            String start,
            String end
    ) {
        return new BookingItemRequest(
                date.toString(),
                dateTime(start),
                dateTime(end)
        );
    }

    // Tao slot Backend tra ve
    private AvailabilitySlotView slot(
            String start,
            String end,
            BigDecimal price,
            String status
    ) {
        return new AvailabilitySlotView(
                date + "_" + start,
                start,
                end,
                dateTime(start),
                dateTime(end),
                start + " - " + end,
                price,
                "VND",
                status,
                status,
                null
        );
    }

    // Gia lap lich san
    private void mockAvailability(
            List<AvailabilitySlotView> slots
    ) {
        when(availabilityService.getAvailability(
                COURT_ID,
                date.toString()
        )).thenReturn(
                new AvailabilityView(
                        COURT_ID,
                        date.toString(),
                        ZONE.getId(),
                        slots
                )
        );
    }

    // Tao request mac dinh
    private CreateCustomerBookingRequest request(
            BookingItemRequest... items
    ) {
        return new CreateCustomerBookingRequest(
                COURT_ID,
                List.of(items),
                null,
                " Kiem thu dat san "
        );
    }

    // Du lieu mac dinh
    private void mockDefaultData() {
        mockCourt();

        mockAvailability(List.of(
                slot(
                        "08:00",
                        "09:00",
                        BigDecimal.valueOf(150000),
                        "AVAILABLE"
                ),
                slot(
                        "10:00",
                        "12:00",
                        BigDecimal.valueOf(300000),
                        "AVAILABLE"
                )
        ));
    }

    // Kiem tra loi nghiep vu
    private void assertError(
            CreateCustomerBookingRequest request,
            HttpStatus status,
            String code
    ) {
        AppException ex = assertThrows(
                AppException.class,
                () -> service.prepareBooking(TOKEN, request)
        );

        assertEquals(status, ex.getStatus());
        assertEquals(code, ex.getErrorCode());
    }

    // TC01: Tao booking nhieu khung gio thanh cong
    @Test
    void testPrepareMultipleSlotsSuccess() {
        mockDefaultData();

        // Dao thu tu de kiem tra sap xep
        var result = service.prepareBooking(
                TOKEN,
                request(
                        item("10:00", "12:00"),
                        item("08:00", "09:00")
                )
        );

        var booking = result.booking();
        var price = booking.getPriceDetails();

        assertNotNull(booking.getId());
        assertTrue(booking.getBookingCode().startsWith("SB-"));

        assertEquals(CUSTOMER_ID, booking.getCustomerId());
        assertEquals(COURT_ID, booking.getCourtId());
        assertEquals(FACILITY_ID, booking.getFacilityId());

        assertEquals("PENDING_PAYMENT", booking.getStatus());
        assertEquals("UNPAID", booking.getPaymentStatus());

        assertEquals(
                "DEPOSIT_20_PERCENT",
                booking.getPaymentOption()
        );

        assertEquals(
                "Kiem thu dat san",
                booking.getNote()
        );

        assertEquals(2, booking.getItems().size());
        assertEquals(2, result.slots().size());
        assertEquals(180, booking.getTotalDurationMinutes());

        assertEquals(
                BigDecimal.valueOf(450000),
                price.getOriginalAmount()
        );

        assertEquals(
                BigDecimal.valueOf(90000),
                price.getDepositRequired()
        );

        assertEquals(
                BigDecimal.ZERO,
                price.getPaidAmount()
        );

        assertEquals(
                BigDecimal.valueOf(450000),
                price.getRemainingAmount()
        );

        assertEquals("VND", price.getCurrency());

        assertEquals(
                booking.getCreatedAt().plusSeconds(3600),
                booking.getHoldExpiresAt()
        );

        assertEquals(
                booking.getCreatedAt().plusSeconds(86400),
                booking.getCancellationDeadline()
        );

        assertEquals(
                OffsetDateTime.parse(dateTime("08:00"))
                        .toInstant(),
                booking.getItems().get(0).getStartAt()
        );

        assertEquals(
                BigDecimal.valueOf(150000),
                booking.getItems().get(0).getUnitPrice()
        );

        assertEquals(
                BigDecimal.valueOf(300000),
                booking.getItems().get(1).getAmount()
        );

        for (var bookingSlot : result.slots()) {
            assertEquals("HOLD", bookingSlot.getStatus());

            assertEquals(
                    booking.getId(),
                    bookingSlot.getBookingId()
            );

            assertEquals(
                    booking.getHoldExpiresAt(),
                    bookingSlot.getExpiresAt()
            );

            assertEquals(
                    date.toString(),
                    bookingSlot.getSlotDate()
            );
        }
    }

    // TC02: Tinh tien coc va lam tron
    @Test
    void testDepositRounding() {
        mockCourt();

        mockAvailability(List.of(
                slot(
                        "08:00",
                        "09:00",
                        BigDecimal.valueOf(150003),
                        "AVAILABLE"
                )
        ));

        var result = service.prepareBooking(
                TOKEN,
                request(item("08:00", "09:00"))
        );

        assertEquals(
                BigDecimal.valueOf(30001),
                result.booking()
                        .getPriceDetails()
                        .getDepositRequired()
        );
    }

    // TC03: Request null hoac ID khong hop le
    @Test
    void testInvalidRequest() {
        assertError(
                null,
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR"
        );

        assertError(
                new CreateCustomerBookingRequest(
                        "123",
                        List.of(item("08:00", "09:00")),
                        null,
                        ""
                ),
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR"
        );

        verifyNoInteractions(courtRepository);
    }

    // TC04: Danh sach slot rong hoac vuot gioi han
    @Test
    void testInvalidItemCount() {
        assertError(
                request(),
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR"
        );

        assertError(
                new CreateCustomerBookingRequest(
                        COURT_ID,
                        Collections.nCopies(
                                21,
                                item("08:00", "09:00")
                        ),
                        null,
                        ""
                ),
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR"
        );

        verifyNoInteractions(courtRepository);
    }

    // TC05: Tuy chon thanh toan va ghi chu khong hop le
    @Test
    void testInvalidPaymentOptionAndNote() {
        assertError(
                new CreateCustomerBookingRequest(
                        COURT_ID,
                        List.of(item("08:00", "09:00")),
                        "INVALID_OPTION",
                        ""
                ),
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR"
        );

        assertError(
                new CreateCustomerBookingRequest(
                        COURT_ID,
                        List.of(item("08:00", "09:00")),
                        null,
                        "a".repeat(501)
                ),
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR"
        );
    }

    // TC06: Tai khoan khong co role CUSTOMER
    @Test
    void testForbiddenCustomer() {
        mockCustomer(List.of("OWNER"));

        assertError(
                request(item("08:00", "09:00")),
                HttpStatus.FORBIDDEN,
                "FORBIDDEN_CUSTOMER_ONLY"
        );

        verifyNoInteractions(courtRepository);
    }

    // TC07: San khong ton tai
    @Test
    void testCourtNotFound() {
        when(courtRepository.findById(COURT_ID))
                .thenReturn(Optional.empty());

        assertError(
                request(item("08:00", "09:00")),
                HttpStatus.NOT_FOUND,
                "COURT_NOT_FOUND"
        );

        verifyNoInteractions(availabilityService);
    }

    // TC08: Ngay khong hop le
    @Test
    void testInvalidBookingDate() {
        mockCourt();

        var invalidItem = new BookingItemRequest(
                "2026-02-30",
                dateTime("08:00"),
                dateTime("09:00")
        );

        assertError(
                request(invalidItem),
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR"
        );
    }

    // TC09: Dat nhieu slot khac ngay
    @Test
    void testDifferentBookingDates() {
        mockCourt();

        var nextDay = new BookingItemRequest(
                date.plusDays(1).toString(),
                date.plusDays(1) + "T08:00:00+07:00",
                date.plusDays(1) + "T09:00:00+07:00"
        );

        assertError(
                request(
                        item("08:00", "09:00"),
                        nextDay
                ),
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR"
        );

        verifyNoInteractions(availabilityService);
    }

    // TC10: Thoi gian khong hop le
    @Test
    void testInvalidBookingTime() {
        mockDefaultData();

        var missingOffset = new BookingItemRequest(
                date.toString(),
                date + "T08:00:00",
                date + "T09:00:00"
        );

        assertError(
                request(missingOffset),
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR"
        );

        assertError(
                request(item("09:00", "08:00")),
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR"
        );

        // Khong khop chinh xac slot cau hinh
        assertError(
                request(item("08:00", "08:30")),
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR"
        );
    }

    // TC11: Khung gio trung lap
    @Test
    void testDuplicateSlots() {
        mockDefaultData();

        assertError(
                request(
                        item("08:00", "09:00"),
                        item("08:00", "09:00")
                ),
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR"
        );
    }

    // TC12: Slot HOLD, BOOKED hoac BLOCKED
    @Test
    void testUnavailableSlots() {
        mockCourt();

        for (String status :
                List.of("HOLD", "BOOKED", "BLOCKED")) {

            mockAvailability(List.of(
                    slot(
                            "08:00",
                            "09:00",
                            BigDecimal.valueOf(150000),
                            status
                    )
            ));

            assertError(
                    request(item("08:00", "09:00")),
                    HttpStatus.CONFLICT,
                    "SLOT_UNAVAILABLE"
            );
        }
    }

    // TC13: Slot khong co gia hop le
    @Test
    void testInvalidSlotPrice() {
        mockCourt();

        mockAvailability(List.of(
                slot(
                        "08:00",
                        "09:00",
                        null,
                        "AVAILABLE"
                )
        ));

        assertError(
                request(item("08:00", "09:00")),
                HttpStatus.CONFLICT,
                "PRICE_NOT_AVAILABLE"
        );

        mockAvailability(List.of(
                slot(
                        "08:00",
                        "09:00",
                        BigDecimal.ZERO,
                        "AVAILABLE"
                )
        ));

        assertError(
                request(item("08:00", "09:00")),
                HttpStatus.CONFLICT,
                "PRICE_NOT_AVAILABLE"
        );
    }

    // TC14: Khung gio da qua
    @Test
    void testPastSlot() {
        date = LocalDate.now(ZONE).minusDays(1);

        mockCourt();

        mockAvailability(List.of(
                slot(
                        "08:00",
                        "09:00",
                        BigDecimal.valueOf(150000),
                        "AVAILABLE"
                )
        ));

        assertError(
                request(item("08:00", "09:00")),
                HttpStatus.CONFLICT,
                "SLOT_UNAVAILABLE"
        );
    }
}

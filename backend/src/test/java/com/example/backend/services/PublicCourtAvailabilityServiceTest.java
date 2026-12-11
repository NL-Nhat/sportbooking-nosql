
package com.example.backend.services;

import com.example.backend.exceptions.AppException;

import com.example.backend.models.Court;
import com.example.backend.models.Facility;
import com.example.backend.models.SportsCategory;
import com.example.backend.models.OperatingHours;
import com.example.backend.models.PriceRule;
import com.example.backend.models.BookingSlot;
import com.example.backend.models.BlockedSlot;

import com.example.backend.models.embedded.TimeSlot;

import com.example.backend.repositories.CourtRepository;
import com.example.backend.repositories.FacilityRepository;
import com.example.backend.repositories.SportsCategoryRepository;
import com.example.backend.repositories.OperatingHoursRepository;
import com.example.backend.repositories.PriceRuleRepository;
import com.example.backend.repositories.BookingSlotRepository;
import com.example.backend.repositories.BlockedSlotRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.OffsetDateTime;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PublicCourtAvailabilityServiceTest {

    private CourtRepository courtRepository;

    private FacilityRepository facilityRepository;

    private SportsCategoryRepository sportsCategoryRepository;

    private OperatingHoursRepository operatingHoursRepository;

    private PriceRuleRepository priceRuleRepository;

    private BlockedSlotRepository blockedSlotRepository;

    private BookingSlotRepository bookingSlotRepository;

    private PublicCourtAvailabilityService service;

    private static final ZoneId ZONE =
            ZoneId.of("Asia/Ho_Chi_Minh");

    private static final String COURT_ID =
            "690100000000000000000001";

    private static final String FACILITY_ID =
            "690100000000000000000002";

    private static final String CATEGORY_ID =
            "690100000000000000000003";

    private LocalDate date;

    // Khoi tao truoc moi test case
    @BeforeEach
    void setUp() {

        courtRepository = mock(CourtRepository.class);

        facilityRepository = mock(FacilityRepository.class);

        sportsCategoryRepository =
                mock(SportsCategoryRepository.class);

        operatingHoursRepository =
                mock(OperatingHoursRepository.class);

        priceRuleRepository =
                mock(PriceRuleRepository.class);

        blockedSlotRepository =
                mock(BlockedSlotRepository.class);

        bookingSlotRepository =
                mock(BookingSlotRepository.class);

        service = new PublicCourtAvailabilityService(
                courtRepository,
                facilityRepository,
                sportsCategoryRepository,
                operatingHoursRepository,
                priceRuleRepository,
                blockedSlotRepository,
                bookingSlotRepository
        );

        // Su dung ngay tuong lai de test khong bi het han
        date = LocalDate.now(ZONE).plusDays(2);
    }

    // Tao san gia lap
    private Court createCourt(String status) {

        return Court.builder()
                .id(COURT_ID)
                .facilityId(FACILITY_ID)
                .categoryId(CATEGORY_ID)
                .name("San bong so 1")
                .status(status)
                .build();
    }

    // Tao co so gia lap
    private Facility createFacility(String status) {

        return Facility.builder()
                .id(FACILITY_ID)
                .name("Sport Center Da Nang")
                .status(status)
                .build();
    }

    // Tao danh muc gia lap
    private SportsCategory createCategory(String status) {

        return SportsCategory.builder()
                .id(CATEGORY_ID)
                .name("Bong da")
                .code("FOOTBALL")
                .status(status)
                .build();
    }

    // Gia lap san duoc phep cong khai
    private void mockPublicCourt() {

        when(courtRepository.findById(COURT_ID))
                .thenReturn(Optional.of(
                        createCourt("AVAILABLE")
                ));

        when(facilityRepository.findById(FACILITY_ID))
                .thenReturn(Optional.of(
                        createFacility("APPROVED")
                ));

        when(sportsCategoryRepository.findById(CATEGORY_ID))
                .thenReturn(Optional.of(
                        createCategory("ACTIVE")
                ));
    }

    // Tao mot khung gio
    private TimeSlot timeSlot(String start, String end) {

        return TimeSlot.builder()
                .startTime(start)
                .endTime(end)
                .build();
    }

    // Tao cau hinh gio hoat dong
    private OperatingHours createHours(
            List<TimeSlot> slots
    ) {

        return OperatingHours.builder()
                .courtId(COURT_ID)
                .repeatMode("DAILY")
                .effectiveFrom(date.minusDays(10).toString())
                .timeSlots(slots)
                .build();
    }

    // Chuyen gio Viet Nam thanh UTC
    private Instant atTime(String time) {

        return date.atTime(LocalTime.parse(time))
                .atZone(ZONE)
                .toInstant();
    }

    // Tao quy tac gia
    private PriceRule createRule(
            String id,
            long amount,
            int priority
    ) {

        return PriceRule.builder()
                .id(id)
                .courtId(COURT_ID)
                .name("Quy tac gia " + id)
                .daysOfWeek(List.of(
                        date.getDayOfWeek().getValue()
                ))
                .specificDates(List.of())
                .startTime("06:00")
                .endTime("22:00")
                .pricePerSlot(BigDecimal.valueOf(amount))
                .validFrom(date.minusDays(10).toString())
                .priority(priority)
                .status("ACTIVE")
                .build();
    }

    // Tao booking slot gia lap
    private BookingSlot createBookingSlot(
            String start,
            String end,
            String status,
            Instant expiresAt
    ) {

        return BookingSlot.builder()
                .courtId(COURT_ID)
                .slotDate(date.toString())
                .startAt(atTime(start))
                .endAt(atTime(end))
                .status(status)
                .expiresAt(expiresAt)
                .build();
    }

    // Gia lap danh sach booking slot
    private void mockBookingSlots(
            List<BookingSlot> slots
    ) {

        when(bookingSlotRepository
                .findByCourtIdInAndSlotDateAndStatusIn(
                        List.of(COURT_ID),
                        date.toString(),
                        List.of("HOLD", "BOOKED")
                ))
                .thenReturn(slots);
    }

    // Gia lap danh sach blocked slot
    private void mockBlockedSlots(
            List<BlockedSlot> slots
    ) {

        Instant dayStart =
                date.atStartOfDay(ZONE).toInstant();

        Instant dayEnd =
                date.plusDays(1)
                        .atStartOfDay(ZONE)
                        .toInstant();

        when(blockedSlotRepository
                .findByCourtIdAndStartAtLessThanAndEndAtGreaterThan(
                        COURT_ID,
                        dayEnd,
                        dayStart
                ))
                .thenReturn(slots);
    }

    // Gia lap danh sach quy tac gia
    private void mockPriceRules(
            List<PriceRule> rules
    ) {

        when(priceRuleRepository
                .findByCourtIdOrderByPriorityDesc(COURT_ID))
                .thenReturn(rules);
    }

    // Du lieu mac dinh gom 3 khung gio
    private void mockDefaultData() {

        mockPublicCourt();

        OperatingHours hours = createHours(List.of(

                timeSlot("08:00", "09:00"),

                timeSlot("09:00", "10:00"),

                timeSlot("10:00", "11:00")
        ));

        when(operatingHoursRepository.findByCourtId(COURT_ID))
                .thenReturn(Optional.of(hours));

        mockBookingSlots(List.of());

        mockBlockedSlots(List.of());

        mockPriceRules(List.of(
                createRule("rule-1", 150000, 1)
        ));
    }

    // Lay ket qua lich san
    private PublicCourtAvailabilityService.AvailabilityView
    getAvailability() {

        return service.getAvailability(
                COURT_ID,
                date.toString()
        );
    }

    // TC01: ID san khong hop le
    @Test
    void testInvalidCourtId() {

        AppException exception = assertThrows(
                AppException.class,
                () -> service.getAvailability(
                        "123",
                        date.toString()
                )
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatus()
        );

        verifyNoInteractions(courtRepository);
    }

    // TC02: Ngay khong hop le
    @Test
    void testInvalidDate() {

        for (String invalidDate : List.of(
                "",
                "15-12-2026",
                "2026-02-30",
                "2026-13-01"
        )) {

            AppException exception = assertThrows(
                    AppException.class,
                    () -> service.getAvailability(
                            COURT_ID,
                            invalidDate
                    )
            );

            assertEquals(
                    HttpStatus.BAD_REQUEST,
                    exception.getStatus()
            );

            assertEquals(
                    "INVALID_DATE_FORMAT",
                    exception.getErrorCode()
            );
        }

        verifyNoInteractions(courtRepository);
    }

    // TC03: San khong ton tai
    @Test
    void testCourtNotFound() {

        when(courtRepository.findById(COURT_ID))
                .thenReturn(Optional.empty());

        AppException exception = assertThrows(
                AppException.class,
                this::getAvailability
        );

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatus()
        );
    }

    // TC04: San dang bao tri
    @Test
    void testMaintenanceCourt() {

        when(courtRepository.findById(COURT_ID))
                .thenReturn(Optional.of(
                        createCourt("MAINTENANCE")
                ));

        AppException exception = assertThrows(
                AppException.class,
                this::getAvailability
        );

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatus()
        );

        verifyNoInteractions(facilityRepository);
    }

    // TC05: Co so chua duoc duyet
    @Test
    void testPendingFacility() {

        mockPublicCourt();

        when(facilityRepository.findById(FACILITY_ID))
                .thenReturn(Optional.of(
                        createFacility("PENDING")
                ));

        AppException exception = assertThrows(
                AppException.class,
                this::getAvailability
        );

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatus()
        );
    }

    // TC06: Danh muc khong hoat dong
    @Test
    void testInactiveCategory() {

        mockPublicCourt();

        when(sportsCategoryRepository.findById(CATEGORY_ID))
                .thenReturn(Optional.of(
                        createCategory("INACTIVE")
                ));

        AppException exception = assertThrows(
                AppException.class,
                this::getAvailability
        );

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatus()
        );
    }

    // TC07: San chua cau hinh gio hoat dong
    @Test
    void testMissingOperatingHours() {

        mockPublicCourt();

        when(operatingHoursRepository.findByCourtId(COURT_ID))
                .thenReturn(Optional.empty());

        var result = getAvailability();

        assertTrue(result.slots().isEmpty());

        verifyNoInteractions(
                blockedSlotRepository,
                bookingSlotRepository,
                priceRuleRepository
        );
    }

    // TC08: Lich hoat dong chua co hieu luc hoac da het han
    @Test
    void testOperatingHoursOutsideEffectiveDate() {

        mockPublicCourt();

        OperatingHours hours = createHours(List.of(
                timeSlot("08:00", "09:00")
        ));

        hours.setEffectiveFrom(
                date.plusDays(1).toString()
        );

        when(operatingHoursRepository.findByCourtId(COURT_ID))
                .thenReturn(Optional.of(hours));

        assertTrue(getAvailability().slots().isEmpty());

        hours.setEffectiveFrom(
                date.minusDays(10).toString()
        );

        hours.setEffectiveTo(
                date.minusDays(1).toString()
        );

        assertTrue(getAvailability().slots().isEmpty());
    }

    // TC09: Cau hinh gio bi chong lan hoac khong hop le
    @Test
    void testInvalidOperatingHours() {

        mockPublicCourt();

        OperatingHours hours = createHours(List.of(
                timeSlot("08:00", "10:00"),
                timeSlot("09:00", "11:00")
        ));

        when(operatingHoursRepository.findByCourtId(COURT_ID))
                .thenReturn(Optional.of(hours));

        AppException exception = assertThrows(
                AppException.class,
                this::getAvailability
        );

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatus()
        );

        assertEquals(
                "INVALID_OPERATING_HOURS",
                exception.getErrorCode()
        );

        hours.setTimeSlots(List.of(
                timeSlot("25:00", "26:00")
        ));

        assertThrows(
                AppException.class,
                this::getAvailability
        );
    }

    // TC10: Lay lich thanh cong va dung mui gio
    @Test
    void testAvailabilitySuccess() {

        mockDefaultData();

        // Co tinh dao thu tu de kiem tra sap xep
        OperatingHours hours = createHours(List.of(
                timeSlot("10:00", "11:00"),
                timeSlot("08:00", "09:00"),
                timeSlot("09:00", "10:00")
        ));

        when(operatingHoursRepository.findByCourtId(COURT_ID))
                .thenReturn(Optional.of(hours));

        var result = getAvailability();

        assertEquals(COURT_ID, result.courtId());

        assertEquals(date.toString(), result.date());

        assertEquals(
                "Asia/Ho_Chi_Minh",
                result.timezone()
        );

        assertEquals(3, result.slots().size());

        var firstSlot = result.slots().get(0);

        assertEquals("08:00", firstSlot.startTime());

        assertEquals("09:00", firstSlot.endTime());

        assertEquals(
                "08:00 - 09:00",
                firstSlot.slotLabel()
        );

        assertEquals(
                BigDecimal.valueOf(150000),
                firstSlot.price()
        );

        assertEquals("VND", firstSlot.currency());

        assertEquals(
                "AVAILABLE",
                firstSlot.availabilityStatus()
        );

        assertEquals(
                "AVAILABLE",
                firstSlot.status()
        );

        assertTrue(firstSlot.startAt().endsWith("+07:00"));

        assertTrue(firstSlot.endAt().endsWith("+07:00"));

        assertEquals(
                atTime("08:00"),
                OffsetDateTime.parse(firstSlot.startAt())
                        .toInstant()
        );

        assertTrue(
                result.slots().stream()
                        .allMatch(slot ->
                                "AVAILABLE".equals(slot.status()))
        );
    }

    // TC11: Khung gio da duoc dat
    @Test
    void testBookedSlot() {

        mockDefaultData();

        mockBookingSlots(List.of(
                createBookingSlot(
                        "08:00",
                        "09:00",
                        "BOOKED",
                        null
                )
        ));

        var result = getAvailability();

        assertEquals(
                "BOOKED",
                result.slots().get(0).status()
        );

        assertEquals(
                "AVAILABLE",
                result.slots().get(1).status()
        );
    }

    // TC12: HOLD van con han
    @Test
    void testActiveHold() {

        mockDefaultData();

        mockBookingSlots(List.of(
                createBookingSlot(
                        "08:00",
                        "09:00",
                        "HOLD",
                        Instant.now().plusSeconds(3600)
                )
        ));

        var result = getAvailability();

        assertEquals(
                "HOLD",
                result.slots().get(0).status()
        );
    }

    // TC13: HOLD da het han
    @Test
    void testExpiredHold() {

        mockDefaultData();

        mockBookingSlots(List.of(
                createBookingSlot(
                        "08:00",
                        "09:00",
                        "HOLD",
                        Instant.now().minusSeconds(3600)
                )
        ));

        var result = getAvailability();

        assertEquals(
                "AVAILABLE",
                result.slots().get(0).status()
        );
    }

    // TC14: HOLD thieu expiresAt
    @Test
    void testHoldWithoutExpiration() {

        mockDefaultData();

        mockBookingSlots(List.of(
                createBookingSlot(
                        "08:00",
                        "09:00",
                        "HOLD",
                        null
                )
        ));

        var result = getAvailability();

        // Khong cho dat khi du lieu HOLD bi thieu
        assertEquals(
                "HOLD",
                result.slots().get(0).status()
        );
    }

    // TC15: Lich chan va bien giao nhau
    @Test
    void testBlockedSlotOverlap() {

        mockDefaultData();

        BlockedSlot blocked = BlockedSlot.builder()
                .courtId(COURT_ID)
                .startAt(atTime("08:30"))
                .endAt(atTime("10:00"))
                .reason("Bao tri")
                .build();

        mockBlockedSlots(List.of(blocked));

        var result = getAvailability();

        assertEquals(
                "BLOCKED",
                result.slots().get(0).status()
        );

        assertEquals(
                "BLOCKED",
                result.slots().get(1).status()
        );

        // Slot bat dau luc 10:00 khong bi giao nhau
        assertEquals(
                "AVAILABLE",
                result.slots().get(2).status()
        );
    }

    // TC16: Nhieu trang thai cung trung mot slot
    @Test
    void testStatusPriority() {

        mockDefaultData();

        mockBookingSlots(List.of(

                createBookingSlot(
                        "08:00",
                        "09:00",
                        "HOLD",
                        Instant.now().plusSeconds(3600)
                ),

                createBookingSlot(
                        "08:30",
                        "09:00",
                        "BOOKED",
                        null
                )
        ));

        mockBlockedSlots(List.of(
                BlockedSlot.builder()
                        .courtId(COURT_ID)
                        .startAt(atTime("08:00"))
                        .endAt(atTime("09:00"))
                        .build()
        ));

        var result = getAvailability();

        // BOOKED uu tien hon HOLD va BLOCKED
        assertEquals(
                "BOOKED",
                result.slots().get(0).status()
        );
    }

    // TC17: Khong cho dat khung gio trong qua khu
    @Test
    void testPastDate() {

        date = LocalDate.now(ZONE).minusDays(1);

        mockDefaultData();

        var result = getAvailability();

        assertEquals(3, result.slots().size());

        assertTrue(
                result.slots().stream()
                        .allMatch(slot ->
                                "BLOCKED".equals(slot.status()))
        );

        assertEquals(
                "Khung giờ đã bắt đầu hoặc đã qua",
                result.slots().get(0).reason()
        );
    }

    // TC18: Khong co quy tac gia phu hop
    @Test
    void testMissingPriceRule() {

        mockDefaultData();

        mockPriceRules(List.of());

        var result = getAvailability();

        assertTrue(
                result.slots().stream()
                        .allMatch(slot ->
                                "BLOCKED".equals(slot.status()))
        );

        assertNull(result.slots().get(0).price());

        assertEquals(
                "Chưa có quy tắc giá phù hợp",
                result.slots().get(0).reason()
        );
    }

    // TC19: Uu tien ngay cu the, priority va ID
    @Test
    void testPriceRulePriority() {

        mockDefaultData();

        PriceRule weeklyRule =
                createRule("weekly", 100000, 100);

        PriceRule specificLow =
                createRule("specific-low", 200000, 1);

        specificLow.setSpecificDates(List.of(
                date.toString()
        ));

        PriceRule specificHighB =
                createRule("specific-b", 300000, 5);

        specificHighB.setSpecificDates(List.of(
                date.toString()
        ));

        PriceRule specificHighA =
                createRule("specific-a", 250000, 5);

        specificHighA.setSpecificDates(List.of(
                date.toString()
        ));

        mockPriceRules(List.of(
                weeklyRule,
                specificLow,
                specificHighB,
                specificHighA
        ));

        var result = getAvailability();

        // Ngay cu the uu tien hon ngay trong tuan
        // Priority 5 uu tien hon priority 1
        // Cung priority thi ID a uu tien hon b
        assertEquals(
                BigDecimal.valueOf(250000),
                result.slots().get(0).price()
        );
    }

    // TC20: Loai quy tac gia khong hop le
    @Test
    void testFilterInvalidPriceRules() {

        mockDefaultData();

        PriceRule inactiveRule =
                createRule("inactive", 100000, 100);

        inactiveRule.setStatus("INACTIVE");

        PriceRule expiredRule =
                createRule("expired", 110000, 100);

        expiredRule.setValidTo(
                date.minusDays(1).toString()
        );

        PriceRule futureRule =
                createRule("future", 120000, 100);

        futureRule.setValidFrom(
                date.plusDays(1).toString()
        );

        PriceRule zeroPrice =
                createRule("zero", 0, 100);

        PriceRule wrongDay =
                createRule("wrong-day", 130000, 100);

        int otherDay =
                date.getDayOfWeek().getValue() % 7 + 1;

        wrongDay.setDaysOfWeek(List.of(otherDay));

        PriceRule partialRule =
                createRule("partial", 140000, 100);

        // Chi bao phu 30 phut cua slot 08:00 - 09:00
        partialRule.setStartTime("08:00");

        partialRule.setEndTime("08:30");

        PriceRule validRule =
                createRule("valid", 150000, 1);

        mockPriceRules(List.of(
                inactiveRule,
                expiredRule,
                futureRule,
                zeroPrice,
                wrongDay,
                partialRule,
                validRule
        ));

        var result = getAvailability();

        assertEquals(
                BigDecimal.valueOf(150000),
                result.slots().get(0).price()
        );

        assertEquals(
                "AVAILABLE",
                result.slots().get(0).status()
        );
    }
}

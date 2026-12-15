
package com.example.backend.services;

import com.example.backend.exceptions.AppException;

import com.example.backend.models.Court;
import com.example.backend.models.Facility;
import com.example.backend.models.SportsCategory;
import com.example.backend.models.OperatingHours;
import com.example.backend.models.PriceRule;

import com.example.backend.models.embedded.TimeSlot;

import com.example.backend.repositories.CourtRepository;
import com.example.backend.repositories.FacilityRepository;
import com.example.backend.repositories.SportsCategoryRepository;
import com.example.backend.repositories.OperatingHoursRepository;
import com.example.backend.repositories.PriceRuleRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PublicCourtDetailServiceTest {

    private CourtRepository courtRepository;

    private FacilityRepository facilityRepository;

    private SportsCategoryRepository sportsCategoryRepository;

    private OperatingHoursRepository operatingHoursRepository;

    private PriceRuleRepository priceRuleRepository;

    private PublicCourtDetailService service;

    private final String courtId =
            "690100000000000000000001";

    private final String facilityId =
            "690100000000000000000002";

    private final String categoryId =
            "690100000000000000000003";

    // Khoi tao cac Repository gia lap
    @BeforeEach
    void setUp() {

        courtRepository =
                mock(CourtRepository.class);

        facilityRepository =
                mock(FacilityRepository.class);

        sportsCategoryRepository =
                mock(SportsCategoryRepository.class);

        operatingHoursRepository =
                mock(OperatingHoursRepository.class);

        priceRuleRepository =
                mock(PriceRuleRepository.class);

        service = new PublicCourtDetailService(
                courtRepository,
                facilityRepository,
                sportsCategoryRepository,
                operatingHoursRepository,
                priceRuleRepository
        );
    }

    // Tao san gia lap
    private Court createCourt(String status) {

        return Court.builder()
                .id(courtId)
                .facilityId(facilityId)
                .categoryId(categoryId)
                .name("San bong so 1")
                .description("San bong co nhan tao")
                .capacity(10)
                .attributes(Map.of(
                        "indoor", false,
                        "surfaceType", "Co nhan tao"
                ))
                .status(status)
                .build();
    }

    // Tao co so gia lap
    private Facility createFacility(String status) {

        return Facility.builder()
                .id(facilityId)
                .name("Sport Center Da Nang")
                .status(status)
                .avgRating(4.5)
                .reviewCount(10)
                .amenities(List.of(
                        "PARKING",
                        "CHANGING_ROOM"
                ))
                .build();
    }

    // Tao danh muc mon the thao
    private SportsCategory createCategory(String status) {

        return SportsCategory.builder()
                .id(categoryId)
                .name("Bong da")
                .code("FOOTBALL")
                .status(status)
                .build();
    }

    // Gia lap san, co so va danh muc hop le
    private void mockPublicCourt() {

        when(courtRepository.findById(courtId))
                .thenReturn(Optional.of(
                        createCourt("AVAILABLE")
                ));

        when(facilityRepository.findById(facilityId))
                .thenReturn(Optional.of(
                        createFacility("APPROVED")
                ));

        when(sportsCategoryRepository.findById(categoryId))
                .thenReturn(Optional.of(
                        createCategory("ACTIVE")
                ));
    }

    // Lay ngay hien tai theo mui gio Viet Nam
    private LocalDate today() {

        return LocalDate.now(
                ZoneId.of("Asia/Ho_Chi_Minh")
        );
    }

    // TC01: ID san khong hop le
    @Test
    void testInvalidCourtId() {

        AppException exception = assertThrows(
                AppException.class,
                () -> service.getCourtDetail("123")
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatus()
        );

        verifyNoInteractions(courtRepository);
    }

    // TC02: San khong ton tai
    @Test
    void testCourtNotFound() {

        when(courtRepository.findById(courtId))
                .thenReturn(Optional.empty());

        AppException exception = assertThrows(
                AppException.class,
                () -> service.getCourtDetail(courtId)
        );

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatus()
        );
    }

    // TC03: San dang bao tri
    @Test
    void testMaintenanceCourt() {

        when(courtRepository.findById(courtId))
                .thenReturn(Optional.of(
                        createCourt("MAINTENANCE")
                ));

        AppException exception = assertThrows(
                AppException.class,
                () -> service.getCourtDetail(courtId)
        );

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatus()
        );

        verifyNoInteractions(facilityRepository);
    }

    // TC04: Co so chua duoc duyet
    @Test
    void testPendingFacility() {

        when(courtRepository.findById(courtId))
                .thenReturn(Optional.of(
                        createCourt("AVAILABLE")
                ));

        when(facilityRepository.findById(facilityId))
                .thenReturn(Optional.of(
                        createFacility("PENDING")
                ));

        AppException exception = assertThrows(
                AppException.class,
                () -> service.getCourtDetail(courtId)
        );

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatus()
        );

        verifyNoInteractions(sportsCategoryRepository);
    }

    // TC05: Danh muc mon the thao khong hoat dong
    @Test
    void testInactiveCategory() {

        when(courtRepository.findById(courtId))
                .thenReturn(Optional.of(
                        createCourt("AVAILABLE")
                ));

        when(facilityRepository.findById(facilityId))
                .thenReturn(Optional.of(
                        createFacility("APPROVED")
                ));

        when(sportsCategoryRepository.findById(categoryId))
                .thenReturn(Optional.of(
                        createCategory("INACTIVE")
                ));

        AppException exception = assertThrows(
                AppException.class,
                () -> service.getCourtDetail(courtId)
        );

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatus()
        );
    }

    // TC06: Lay chi tiet san thanh cong
    @Test
    void testCourtDetailSuccess() {

        mockPublicCourt();

        OperatingHours hours = OperatingHours.builder()
                .courtId(courtId)
                .repeatMode("DAILY")
                .effectiveFrom(
                        today().minusDays(1).toString()
                )
                .timeSlots(List.of(
                        TimeSlot.builder()
                                .startTime("06:00")
                                .endTime("12:00")
                                .build(),

                        TimeSlot.builder()
                                .startTime("13:00")
                                .endTime("22:00")
                                .build()
                ))
                .build();

        PriceRule rule = PriceRule.builder()
                .courtId(courtId)
                .name("Gia ngay thuong")
                .pricePerSlot(
                        new BigDecimal("500000")
                )
                .daysOfWeek(List.of(1, 2, 3, 4, 5))
                .startTime("06:00")
                .endTime("22:00")
                .validFrom(
                        today().minusDays(1).toString()
                )
                .priority(1)
                .status("ACTIVE")
                .build();

        when(operatingHoursRepository
                .findByCourtId(courtId))
                .thenReturn(Optional.of(hours));

        when(priceRuleRepository
                .findByCourtIdOrderByPriorityDesc(courtId))
                .thenReturn(List.of(rule));

        var result = service.getCourtDetail(courtId);

        assertEquals(courtId, result.id());

        assertEquals("San bong so 1", result.name());

        assertEquals(
                Integer.valueOf(10),
                result.capacity()
        );

        assertEquals("AVAILABLE", result.status());

        assertEquals(
                "Sport Center Da Nang",
                result.facility().name()
        );

        assertEquals(
                "FOOTBALL",
                result.category().code()
        );

        assertEquals(
                false,
                result.attributes().get("indoor")
        );

        assertEquals(
                2,
                result.operatingHours().timeSlots().size()
        );

        assertEquals(
                "06:00",
                result.operatingHours()
                        .timeSlots()
                        .get(0)
                        .getStartTime()
        );

        assertEquals(
                1,
                result.priceRules().size()
        );

        assertEquals(
                new BigDecimal("500000"),
                result.priceMin()
        );
    }

    // TC07: Loc quy tac gia hop le
    @Test
    void testFilterPriceRules() {

        mockPublicCourt();

        String yesterday =
                today().minusDays(1).toString();

        String tomorrow =
                today().plusDays(1).toString();

        PriceRule activeRule = PriceRule.builder()
                .name("Gia dang ap dung")
                .pricePerSlot(
                        new BigDecimal("500000")
                )
                .status("ACTIVE")
                .build();

        PriceRule inactiveRule = PriceRule.builder()
                .name("Gia ngung hoat dong")
                .pricePerSlot(
                        new BigDecimal("100000")
                )
                .status("INACTIVE")
                .build();

        PriceRule expiredRule = PriceRule.builder()
                .name("Gia het han")
                .pricePerSlot(
                        new BigDecimal("200000")
                )
                .validTo(yesterday)
                .status("ACTIVE")
                .build();

        PriceRule invalidRule = PriceRule.builder()
                .name("Gia khong hop le")
                .pricePerSlot(BigDecimal.ZERO)
                .status("ACTIVE")
                .build();

        PriceRule pastSpecificDateRule =
                PriceRule.builder()
                        .name("Gia ngay da qua")
                        .pricePerSlot(
                                new BigDecimal("150000")
                        )
                        .specificDates(List.of(yesterday))
                        .status("ACTIVE")
                        .build();

        PriceRule futureRule = PriceRule.builder()
                .name("Gia tu ngay mai")
                .pricePerSlot(
                        new BigDecimal("300000")
                )
                .validFrom(tomorrow)
                .status("ACTIVE")
                .build();

        when(operatingHoursRepository
                .findByCourtId(courtId))
                .thenReturn(Optional.empty());

        when(priceRuleRepository
                .findByCourtIdOrderByPriorityDesc(courtId))
                .thenReturn(List.of(
                        activeRule,
                        inactiveRule,
                        expiredRule,
                        invalidRule,
                        pastSpecificDateRule,
                        futureRule
                ));

        var result = service.getCourtDetail(courtId);

        // Chi con gia dang ap dung va gia tuong lai
        assertEquals(2, result.priceRules().size());

        assertTrue(
                result.priceRules().stream()
                        .anyMatch(rule ->
                                "Gia dang ap dung"
                                        .equals(rule.name()))
        );

        assertTrue(
                result.priceRules().stream()
                        .anyMatch(rule ->
                                "Gia tu ngay mai"
                                        .equals(rule.name()))
        );

        // Gia tham khao khong lay quy tac chua co hieu luc
        assertEquals(
                new BigDecimal("500000"),
                result.priceMin()
        );
    }

    // TC08: San chua co gio hoat dong va bang gia
    @Test
    void testMissingHoursAndPrices() {

        mockPublicCourt();

        when(operatingHoursRepository
                .findByCourtId(courtId))
                .thenReturn(Optional.empty());

        when(priceRuleRepository
                .findByCourtIdOrderByPriorityDesc(courtId))
                .thenReturn(List.of());

        var result = service.getCourtDetail(courtId);

        assertEquals(courtId, result.id());

        assertNull(result.operatingHours());

        assertNull(result.priceMin());

        assertTrue(result.priceRules().isEmpty());
    }
}

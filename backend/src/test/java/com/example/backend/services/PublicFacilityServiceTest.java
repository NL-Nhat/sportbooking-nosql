
package com.example.backend.services;

import com.example.backend.models.Facility;
import com.example.backend.models.Court;
import com.example.backend.models.SportsCategory;
import com.example.backend.exceptions.AppException;

import com.example.backend.repositories.FacilityRepository;
import com.example.backend.repositories.CourtRepository;
import com.example.backend.repositories.SportsCategoryRepository;
import com.example.backend.repositories.PriceRuleRepository;
import com.example.backend.repositories.OperatingHoursRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PublicFacilityServiceTest {

    private FacilityRepository facilityRepository;
    private CourtRepository courtRepository;
    private SportsCategoryRepository sportsCategoryRepository;
    private PriceRuleRepository priceRuleRepository;
    private OperatingHoursRepository operatingHoursRepository;
    private MongoTemplate mongoTemplate;

    private PublicFacilityService service;

    private final String facilityId =
            "690100000000000000000001";

    private final String courtId =
            "690100000000000000000002";

    private final String categoryId =
            "690100000000000000000003";

    // Khởi tạo dữ liệu kiểm thử trước mỗi test case
    @BeforeEach
    void setUp() {

        facilityRepository = mock(FacilityRepository.class);
        courtRepository = mock(CourtRepository.class);

        sportsCategoryRepository =
                mock(SportsCategoryRepository.class);

        priceRuleRepository =
                mock(PriceRuleRepository.class);

        operatingHoursRepository =
                mock(OperatingHoursRepository.class);

        mongoTemplate = mock(MongoTemplate.class);

        service = new PublicFacilityService(
                facilityRepository,
                courtRepository,
                sportsCategoryRepository,
                mongoTemplate,
                priceRuleRepository,
                operatingHoursRepository
        );
    }

    // TC01: Kiểm tra số trang không hợp lệ
    @Test
    void testInvalidPage() {

        AppException exception = assertThrows(
                AppException.class,
                () -> service.getFacilities(
                        null,
                        null,
                        null,
                        null,
                        "createdAt,desc",
                        -1,
                        10
                )
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatus()
        );
    }

    // TC02: Kiểm tra kích thước trang không hợp lệ
    @Test
    void testInvalidPageSize() {

        AppException exception = assertThrows(
                AppException.class,
                () -> service.getFacilities(
                        null,
                        null,
                        null,
                        null,
                        "createdAt,desc",
                        0,
                        101
                )
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatus()
        );
    }

    // TC03: Kiểm tra ID cơ sở không hợp lệ
    @Test
    void testInvalidFacilityId() {

        AppException exception = assertThrows(
                AppException.class,
                () -> service.getFacilityDetail("123")
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatus()
        );
    }

    // TC04: Kiểm tra cơ sở không tồn tại
    @Test
    void testFacilityNotFound() {

        when(facilityRepository.findById(facilityId))
                .thenReturn(Optional.empty());

        AppException exception = assertThrows(
                AppException.class,
                () -> service.getFacilityDetail(facilityId)
        );

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatus()
        );
    }

    // TC05: Không công khai cơ sở chưa được duyệt
    @Test
    void testPendingFacility() {

        Facility facility = Facility.builder()
                .id(facilityId)
                .name("Cơ sở chờ duyệt")
                .status("PENDING")
                .build();

        when(facilityRepository.findById(facilityId))
                .thenReturn(Optional.of(facility));

        AppException exception = assertThrows(
                AppException.class,
                () -> service.getFacilityDetail(facilityId)
        );

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatus()
        );
    }

    // TC06: Lấy chi tiết cơ sở và sân đang hoạt động
    @Test
    void testFacilityDetailSuccess() {

        Facility facility = Facility.builder()
                .id(facilityId)
                .name("Sport Center Da Nang")
                .status("APPROVED")
                .build();

        SportsCategory category = SportsCategory.builder()
                .id(categoryId)
                .name("Bóng đá")
                .code("FOOTBALL")
                .status("ACTIVE")
                .build();

        Court court = Court.builder()
                .id(courtId)
                .facilityId(facilityId)
                .categoryId(categoryId)
                .name("Sân bóng số 1")
                .status("AVAILABLE")
                .capacity(10)
                .build();

        when(facilityRepository.findById(facilityId))
                .thenReturn(Optional.of(facility));

        when(sportsCategoryRepository
                .findByStatusOrderByNameAsc("ACTIVE"))
                .thenReturn(List.of(category));

        when(courtRepository.findByFacilityIdIn(
                List.of(facilityId)))
                .thenReturn(List.of(court));

        when(priceRuleRepository
                .findByCourtIdInOrderByPriorityDesc(
                        List.of(courtId)))
                .thenReturn(List.of());

        when(operatingHoursRepository.findByCourtIdIn(
                List.of(courtId)))
                .thenReturn(List.of());

        var result = service.getFacilityDetail(facilityId);

        assertNotNull(result);

        assertEquals(
                "Sport Center Da Nang",
                result.name()
        );

        assertEquals(
                "APPROVED",
                result.status()
        );

        assertEquals(1, result.courtCount());

        assertEquals(
                "Sân bóng số 1",
                result.courts().get(0).name()
        );

        assertEquals(
                "Bóng đá",
                result.courts().get(0).category().name()
        );

        assertEquals(
                10,
                result.courts().get(0).capacity()
        );
    }

    // TC07: Không hiển thị sân đang bảo trì
    @Test
    void testMaintenanceCourtHidden() {

        Facility facility = Facility.builder()
                .id(facilityId)
                .name("Sport Center Da Nang")
                .status("APPROVED")
                .build();

        SportsCategory category = SportsCategory.builder()
                .id(categoryId)
                .name("Bóng đá")
                .code("FOOTBALL")
                .status("ACTIVE")
                .build();

        Court court = Court.builder()
                .id(courtId)
                .facilityId(facilityId)
                .categoryId(categoryId)
                .name("Sân đang bảo trì")
                .status("MAINTENANCE")
                .build();

        when(facilityRepository.findById(facilityId))
                .thenReturn(Optional.of(facility));

        when(sportsCategoryRepository
                .findByStatusOrderByNameAsc("ACTIVE"))
                .thenReturn(List.of(category));

        when(courtRepository.findByFacilityIdIn(
                List.of(facilityId)))
                .thenReturn(List.of(court));

        var result = service.getFacilityDetail(facilityId);

        assertEquals(0, result.courtCount());
        assertTrue(result.courts().isEmpty());
    }

    // TC08: Danh sách cơ sở không có kết quả
    @Test
    void testEmptyFacilityList() {

        when(mongoTemplate.count(
                any(Query.class),
                eq(Facility.class)))
                .thenReturn(0L);

        when(mongoTemplate.find(
                any(Query.class),
                eq(Facility.class)))
                .thenReturn(List.of());

        var response = service.getFacilities(
                "khongtontai",
                null,
                null,
                null,
                "createdAt,desc",
                0,
                10
        );

        assertTrue(response.isSuccess());
        assertTrue(response.getData().isEmpty());
    }
}

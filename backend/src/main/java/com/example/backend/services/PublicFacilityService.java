
package com.example.backend.services;

import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.dtos.response.PageMeta;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Facility;
import com.example.backend.models.Court;
import com.example.backend.models.SportsCategory;
import com.example.backend.models.embedded.Address;
import com.example.backend.models.embedded.GeoJsonLocation;
import com.example.backend.models.embedded.ImageItem;
import com.example.backend.repositories.FacilityRepository;
import com.example.backend.repositories.CourtRepository;
import com.example.backend.repositories.SportsCategoryRepository;
import com.example.backend.models.PriceRule;
import com.example.backend.models.OperatingHours;
import com.example.backend.models.embedded.TimeSlot;
import com.example.backend.repositories.PriceRuleRepository;
import com.example.backend.repositories.OperatingHoursRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.stream.Collectors;

import lombok.RequiredArgsConstructor;

import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class PublicFacilityService {

    private final FacilityRepository facilityRepository;
    private final CourtRepository courtRepository;
    private final SportsCategoryRepository sportsCategoryRepository;
    private final MongoTemplate mongoTemplate;
    private final PriceRuleRepository priceRuleRepository;
    private final OperatingHoursRepository operatingHoursRepository;

    // Du lieu san duoc phep hien thi cong khai
    public record CourtView(
            String id,
            String name,
            String description,
            String categoryId,
            CategoryView category,
            Map<String, Object> attributes,
            List<ImageItem> images,
            Integer capacity,
            String status,
            BigDecimal priceMin
    ) {}

    public record CategoryView(
            String id,
            String name,
            String code
    ) {}

    public record FacilityView(
            String id,
            String name,
            String description,
            Address address,
            GeoJsonLocation location,
            List<ImageItem> images,
            List<String> amenities,
            String status,
            Double avgRating,
            Integer reviewCount,
            Integer courtCount,
            BigDecimal priceMin,
            TimeSlot hoursSummary,
            List<CourtView> courts
    ) {}

    // Lay danh sach co so da duoc duyet
    public ApiSuccessResponse<List<FacilityView>> getFacilities(
            String keyword,
            String district,
            String categoryId,
            String amenity,
            String sort,
            int page,
            int size
    ) {
        if (page < 0 || size < 1 || size > 100) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "page phải >= 0 và size từ 1 đến 100"
            );
        }

        Query query = new Query();

        // Chi hien thi co so da duoc Admin duyet
        query.addCriteria(
                Criteria.where("status").is("APPROVED")
        );

        // Tim kiem theo ten hoac dia chi
        if (keyword != null && !keyword.isBlank()) {
            Pattern pattern = Pattern.compile(
                    Pattern.quote(keyword.trim()),
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
            );

            query.addCriteria(new Criteria().orOperator(
                    Criteria.where("name").regex(pattern),
                    Criteria.where("address.province").regex(pattern),
                    Criteria.where("address.district").regex(pattern),
                    Criteria.where("address.ward").regex(pattern),
                    Criteria.where("address.detail").regex(pattern)
            ));
        }

        // Loc theo quan huyen
        if (district != null && !district.isBlank()) {
            query.addCriteria(
                    Criteria.where("address.district")
                            .regex(
                                "^" + Pattern.quote(district.trim()) + "$",
                                "i"
                            )
            );
        }

        // Loc theo tien ich
        if (amenity != null && !amenity.isBlank()) {
            query.addCriteria(
                    Criteria.where("amenities").is(amenity.trim())
            );
        }

        // Loc co so theo mon the thao
        if (categoryId != null && !categoryId.isBlank()) {
            if (!ObjectId.isValid(categoryId)) {
                throw new AppException(
                        HttpStatus.BAD_REQUEST,
                        "VALIDATION_ERROR",
                        "categoryId không hợp lệ"
                );
            }

            boolean activeCategory = sportsCategoryRepository
                    .findById(categoryId)
                    .map(category -> "ACTIVE".equals(category.getStatus()))
                    .orElse(false);

            if (!activeCategory) {
                return ApiSuccessResponse.success(
                        "Lấy danh sách cơ sở thành công",
                        List.of(),
                        PageMeta.of(page, size, 0)
                );
            }

            Query courtQuery = new Query();

            courtQuery.addCriteria(
                    Criteria.where("categoryId")
                            .is(new ObjectId(categoryId))
                            .and("status").is("AVAILABLE")
            );

            List<String> facilityIds = mongoTemplate
                    .find(courtQuery, Court.class)
                    .stream()
                    .map(Court::getFacilityId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();

            query.addCriteria(
                    Criteria.where("id").in(facilityIds)
            );
        }

        // Dem tong so ket qua truoc khi phan trang
        long total = mongoTemplate.count(query, Facility.class);

        // Sap xep theo danh gia hoac ngay tao
        Sort sorting = switch (sort) {
            case "avgRating,asc" ->
                    Sort.by(Sort.Direction.ASC, "avgRating");

            case "avgRating,desc" ->
                    Sort.by(Sort.Direction.DESC, "avgRating");

            case "createdAt,asc" ->
                    Sort.by(Sort.Direction.ASC, "createdAt");

            default ->
                    Sort.by(Sort.Direction.DESC, "createdAt");
        };

        query.with(sorting.and(Sort.by("id")));

        // Phan trang
        query.skip((long) page * size);
        query.limit(size);

        List<FacilityView> result = buildViews(
                mongoTemplate.find(query, Facility.class),
                false
        );

        return ApiSuccessResponse.success(
                "Lấy danh sách cơ sở thành công",
                result,
                PageMeta.of(page, size, total)
        );
    }

    // Lay chi tiet mot co so
        public FacilityView getFacilityDetail(String id) {

            if (!ObjectId.isValid(id)) {
                throw new AppException(
                        HttpStatus.BAD_REQUEST,
                        "VALIDATION_ERROR",
                        "ID cơ sở không hợp lệ"
                );
            }

            Facility facility = facilityRepository.findById(id)
                    .filter(f -> "APPROVED".equals(f.getStatus()))
                    .orElseThrow(() -> new AppException(
                            HttpStatus.NOT_FOUND,
                            "FACILITY_NOT_FOUND",
                            "Không tìm thấy cơ sở thể thao"
                    ));

            return buildViews(List.of(facility), true).get(0);
        }

    // Chuyen model thanh du lieu cong khai
    
// Lấy dữ liệu cơ sở và các sân liên quan
private List<FacilityView> buildViews(
        List<Facility> facilities,
        boolean includeCourts
) {
    if (facilities.isEmpty()) {
        return List.of();
    }

    String today = LocalDate.now(
            ZoneId.of("Asia/Ho_Chi_Minh")
    ).toString();

    List<String> facilityIds = facilities.stream()
            .map(Facility::getId)
            .toList();

    // Lấy danh mục môn thể thao đang hoạt động
    Map<String, SportsCategory> categories =
            sportsCategoryRepository
                    .findByStatusOrderByNameAsc("ACTIVE")
                    .stream()
                    .collect(Collectors.toMap(
                            SportsCategory::getId,
                            category -> category
                    ));

    // Lấy toàn bộ sân công khai thuộc các cơ sở
    List<Court> courts = courtRepository
            .findByFacilityIdIn(facilityIds)
            .stream()
            .filter(c -> "AVAILABLE".equals(c.getStatus()))
            .filter(c -> categories.containsKey(c.getCategoryId()))
            .toList();

    List<String> courtIds = courts.stream()
            .map(Court::getId)
            .toList();

    Map<String, List<Court>> courtsByFacility =
            courts.stream().collect(
                    Collectors.groupingBy(Court::getFacilityId)
            );

    List<PriceRule> priceRules = courtIds.isEmpty()
            ? List.of()
            : priceRuleRepository
                    .findByCourtIdInOrderByPriorityDesc(courtIds);

    List<OperatingHours> operatingHours = courtIds.isEmpty()
            ? List.of()
            : operatingHoursRepository.findByCourtIdIn(courtIds);

    // Tìm mức giá thấp nhất theo từng sân
    Map<String, BigDecimal> pricesByCourt = priceRules.stream()
            .filter(p -> "ACTIVE".equals(p.getStatus()))
            .filter(p -> p.getPricePerSlot() != null)
            .filter(p -> p.getPricePerSlot().signum() > 0)
            .filter(p -> p.getValidFrom() == null
                    || p.getValidFrom().compareTo(today) <= 0)
            .filter(p -> p.getValidTo() == null
                    || p.getValidTo().compareTo(today) >= 0)
            .filter(p -> p.getSpecificDates() == null
                    || p.getSpecificDates().isEmpty()
                    || p.getSpecificDates().stream()
                        .anyMatch(date -> date.compareTo(today) >= 0
                            && (p.getValidTo() == null
                                || date.compareTo(p.getValidTo()) <= 0)))
            .collect(Collectors.toMap(
                    PriceRule::getCourtId,
                    PriceRule::getPricePerSlot,
                    BigDecimal::min
            ));

    return facilities.stream().map(f -> {

        List<Court> facilityCourts =
                courtsByFacility.getOrDefault(
                        f.getId(), List.of()
                );

        List<CourtView> courtViews = facilityCourts.stream()
                .map(c -> {

                    SportsCategory category =
                            categories.get(c.getCategoryId());

                    return new CourtView(
                            c.getId(),
                            c.getName(),
                            c.getDescription(),
                            c.getCategoryId(),
                            new CategoryView(
                                    category.getId(),
                                    category.getName(),
                                    category.getCode()
                            ),
                            c.getAttributes(),
                            c.getImages() == null
                                    ? List.of() : c.getImages(),
                            c.getCapacity(),
                            c.getStatus(),
                            pricesByCourt.get(c.getId())
                    );
                })
                .toList();

        // Giá tham khảo thấp nhất của cơ sở
        BigDecimal priceMin = courtViews.stream()
                .map(CourtView::priceMin)
                .filter(Objects::nonNull)
                .min(BigDecimal::compareTo)
                .orElse(null);

        List<String> facilityCourtIds = facilityCourts.stream()
                .map(Court::getId)
                .toList();

        // Lấy khung giờ hoạt động
        List<TimeSlot> slots = operatingHours.stream()
                .filter(o -> facilityCourtIds.contains(o.getCourtId()))
                .filter(o -> o.getEffectiveFrom() == null
                        || o.getEffectiveFrom().compareTo(today) <= 0)
                .filter(o -> o.getEffectiveTo() == null
                        || o.getEffectiveTo().compareTo(today) >= 0)
                .filter(o -> o.getTimeSlots() != null)
                .flatMap(o -> o.getTimeSlots().stream())
                .filter(s -> s.getStartTime() != null
                        && s.getEndTime() != null)
                .toList();

        TimeSlot hoursSummary = null;

        if (!slots.isEmpty()) {
            String startTime = slots.stream()
                    .map(TimeSlot::getStartTime)
                    .min(Comparator.naturalOrder())
                    .orElse(null);

            String endTime = slots.stream()
                    .map(TimeSlot::getEndTime)
                    .max(Comparator.naturalOrder())
                    .orElse(null);

            hoursSummary = TimeSlot.builder()
                    .startTime(startTime)
                    .endTime(endTime)
                    .build();
        }

        return new FacilityView(
                f.getId(),
                f.getName(),
                f.getDescription(),
                f.getAddress(),
                f.getLocation(),
                f.getImages() == null ? List.of() : f.getImages(),
                f.getAmenities() == null ? List.of() : f.getAmenities(),
                f.getStatus(),
                f.getAvgRating() == null ? 0.0 : f.getAvgRating(),
                f.getReviewCount() == null ? 0 : f.getReviewCount(),
                facilityCourts.size(),
                priceMin,
                hoursSummary,
                includeCourts ? courtViews : null
        );

    }).toList();
}

}

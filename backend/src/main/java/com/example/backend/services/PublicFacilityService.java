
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

    // Du lieu san duoc phep hien thi cong khai
    public record CourtView(
            String id,
            String name,
            String description,
            String categoryId,
            Map<String, Object> attributes,
            List<ImageItem> images,
            Integer capacity,
            String status
    ) {}

    // Du lieu co so duoc phep hien thi cong khai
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

        List<FacilityView> result = mongoTemplate
                .find(query, Facility.class)
                .stream()
                .map(facility -> toView(facility, null))
                .toList();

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

        List<String> activeCategoryIds = sportsCategoryRepository
                .findByStatusOrderByNameAsc("ACTIVE")
                .stream()
                .map(SportsCategory::getId)
                .toList();

        // Chi lay cac san dang hoat dong
        List<CourtView> courts = courtRepository
                .findByFacilityIdOrderByCreatedAtAsc(id)
                .stream()
                .filter(c -> "AVAILABLE".equals(c.getStatus()))
                .filter(c -> activeCategoryIds.contains(c.getCategoryId()))
                .map(this::toCourtView)
                .toList();

        return toView(facility, courts);
    }

    // Chuyen model thanh du lieu cong khai
    private FacilityView toView(
            Facility f,
            List<CourtView> courts
    ) {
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
                courts
        );
    }

    private CourtView toCourtView(Court c) {
        return new CourtView(
                c.getId(),
                c.getName(),
                c.getDescription(),
                c.getCategoryId(),
                c.getAttributes(),
                c.getImages() == null ? List.of() : c.getImages(),
                c.getCapacity(),
                c.getStatus()
        );
    }
}


package com.example.backend.services;

import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.dtos.response.PageMeta;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Court;
import com.example.backend.models.Facility;
import com.example.backend.models.Review;
import com.example.backend.models.User;
import com.example.backend.models.embedded.OwnerReply;
import com.example.backend.security.AuthHelper;

import com.fasterxml.jackson.annotation.JsonInclude;

import lombok.RequiredArgsConstructor;

import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class CustomerReviewQueryService {

    private final MongoTemplate mongoTemplate;
    private final AuthHelper authHelper;

    // Du lieu danh gia tra ve Frontend
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ReviewView(
            String id,
            String bookingId,
            String facilityId,
            String facilityName,
            String courtId,
            String courtName,
            String customerName,
            String customerAvatar,
            Integer rating,
            String content,
            List<String> images,
            OwnerReply ownerReply,
            String status,
            Instant createdAt
    ) {}

    // Lay danh sach danh gia cong khai
    public ApiSuccessResponse<List<ReviewView>>
            getPublicReviews(
                    String facilityId,
                    String courtId,
                    int page,
                    int size
            ) {

        validatePagination(page, size);

        facilityId = normalizeId(facilityId);
        courtId = normalizeId(courtId);

        if (facilityId == null && courtId == null) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "REVIEW_FILTER_REQUIRED",
                    "Vui lòng chọn cơ sở hoặc sân"
            );
        }

        if (courtId != null) {

            Court court = mongoTemplate.findById(
                    courtId,
                    Court.class
            );

            if (court == null
                    || !"AVAILABLE".equals(court.getStatus())) {

                throw new AppException(
                        HttpStatus.NOT_FOUND,
                        "COURT_NOT_FOUND",
                        "Không tìm thấy sân"
                );
            }

            if (facilityId != null
                    && !Objects.equals(
                            facilityId,
                            court.getFacilityId()
                    )) {

                throw new AppException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_FACILITY_COURT",
                        "Sân không thuộc cơ sở đã chọn"
                );
            }

            facilityId = court.getFacilityId();
        }

        Facility facility = facilityId == null
                ? null
                : mongoTemplate.findById(
                        facilityId,
                        Facility.class
                );

        if (facility == null
                || !"APPROVED".equals(facility.getStatus())) {

            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "FACILITY_NOT_FOUND",
                    "Không tìm thấy cơ sở thể thao"
            );
        }

        Criteria criteria = Criteria
                .where("status").is("VISIBLE")
                .and("facilityId").is(facilityId);

        if (courtId != null) {
            criteria.and("courtId").is(courtId);
        }

        return getReviewPage(
                Query.query(criteria),
                page,
                size,
                false
        );
    }

    // Lay danh sach danh gia cua toi
    public ApiSuccessResponse<List<ReviewView>>
            getMyReviews(
                    String authorizationHeader,
                    int page,
                    int size
            ) {

        User customer = authHelper.authenticateCustomer(
                authorizationHeader
        );

        if (customer.getRoles() == null
                || !customer.getRoles().contains("CUSTOMER")) {

            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN_CUSTOMER_ONLY",
                    "Chức năng chỉ dành cho khách hàng"
            );
        }

        validatePagination(page, size);

        Query query = Query.query(
                Criteria.where("customerId")
                        .is(customer.getId())
        );

        return getReviewPage(
                query,
                page,
                size,
                true
        );
    }

    // Phan trang va sap xep danh gia
    private ApiSuccessResponse<List<ReviewView>>
            getReviewPage(
                    Query query,
                    int page,
                    int size,
                    boolean ownReviews
            ) {

        long total = mongoTemplate.count(
                query,
                Review.class
        );

        query.with(
                Sort.by(
                        Sort.Order.desc("createdAt"),
                        Sort.Order.desc("_id")
                )
        );

        query.skip((long) page * size);
        query.limit(size);

        List<Review> reviews = mongoTemplate.find(
                query,
                Review.class
        );

        List<ReviewView> result = toReviewViews(
                reviews,
                ownReviews
        );

        return ApiSuccessResponse.success(
                "Lấy danh sách đánh giá thành công",
                result,
                PageMeta.of(page, size, total)
        );
    }

    // Chuyen du lieu sang DTO tra ve Frontend
    private List<ReviewView> toReviewViews(
            List<Review> reviews,
            boolean ownReviews
    ) {

        if (reviews.isEmpty()) {
            return List.of();
        }

        List<String> customerIds = reviews.stream()
                .map(Review::getCustomerId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        List<String> facilityIds = reviews.stream()
                .map(Review::getFacilityId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        List<String> courtIds = reviews.stream()
                .map(Review::getCourtId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        // Chi lay ten va avatar, khong lay mat khau
        Query customerQuery = Query.query(
                Criteria.where("_id").in(customerIds)
        );

        customerQuery.fields()
                .include("fullName")
                .include("avatar");

        Map<String, User> customers = new HashMap<>();

        for (User user : mongoTemplate.find(
                customerQuery,
                User.class
        )) {
            customers.put(user.getId(), user);
        }

        Map<String, Facility> facilities = new HashMap<>();

        for (Facility facility : mongoTemplate.find(
                Query.query(
                        Criteria.where("_id").in(facilityIds)
                ),
                Facility.class
        )) {
            facilities.put(facility.getId(), facility);
        }

        Map<String, Court> courts = new HashMap<>();

        for (Court court : mongoTemplate.find(
                Query.query(
                        Criteria.where("_id").in(courtIds)
                ),
                Court.class
        )) {
            courts.put(court.getId(), court);
        }

        List<ReviewView> result = new ArrayList<>();

        for (Review review : reviews) {

            User customer = customers.get(
                    review.getCustomerId()
            );

            Facility facility = facilities.get(
                    review.getFacilityId()
            );

            Court court = courts.get(
                    review.getCourtId()
            );

            result.add(new ReviewView(
                    review.getId(),

                    // Chi hien thi bookingId trong danh gia cua toi
                    ownReviews ? review.getBookingId() : null,

                    review.getFacilityId(),

                    facility != null
                            ? facility.getName()
                            : "Cơ sở thể thao",

                    review.getCourtId(),

                    court != null
                            ? court.getName()
                            : "Sân thể thao",

                    customer != null
                            && customer.getFullName() != null
                            ? customer.getFullName()
                            : "Khách hàng",

                    customer != null
                            ? customer.getAvatar()
                            : null,

                    review.getRating(),
                    review.getContent(),

                    review.getImages() != null
                            ? review.getImages()
                            : List.of(),

                    review.getOwnerReply(),
                    review.getStatus(),
                    review.getCreatedAt()
            ));
        }

        return result;
    }

    // Kiem tra ObjectId
    private String normalizeId(String id) {

        if (id == null) {
            return null;
        }

        if (!ObjectId.isValid(id)) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REVIEW_FILTER",
                    "Mã cơ sở hoặc sân không hợp lệ"
            );
        }

        return new ObjectId(id).toHexString();
    }

    // Kiem tra tham so phan trang
    private void validatePagination(
            int page,
            int size
    ) {

        if (page < 0 || page > 100000
                || size < 1 || size > 100) {

            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PAGINATION",
                    "Thông tin phân trang không hợp lệ"
            );
        }
    }
}

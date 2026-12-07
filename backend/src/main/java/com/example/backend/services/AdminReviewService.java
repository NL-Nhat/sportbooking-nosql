package com.example.backend.services;

import com.example.backend.dtos.booking.OwnerBookingDto.CourtSummary;
import com.example.backend.dtos.booking.OwnerBookingDto.CustomerSummary;
import com.example.backend.dtos.booking.OwnerBookingDto.FacilitySummary;
import com.example.backend.dtos.response.ApiErrorResponse.FieldErrorDetail;
import com.example.backend.dtos.response.PageMeta;
import com.example.backend.dtos.review.OwnerReviewDto;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Court;
import com.example.backend.models.Facility;
import com.example.backend.models.Review;
import com.example.backend.models.User;
import com.example.backend.repositories.CourtRepository;
import com.example.backend.repositories.FacilityRepository;
import com.example.backend.repositories.ReviewRepository;
import com.example.backend.repositories.UserRepository;
import com.example.backend.security.AuthHelper;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminReviewService {

    private static final Set<String> VALID_STATUSES = Set.of("VISIBLE", "HIDDEN");

    private final ReviewRepository reviewRepository;
    private final FacilityRepository facilityRepository;
    private final CourtRepository courtRepository;
    private final UserRepository userRepository;
    private final AuthHelper authHelper;

    @Data
    @AllArgsConstructor
    public static class PagedAdminReviews {
        private List<OwnerReviewDto> items;
        private PageMeta meta;
    }

    public PagedAdminReviews getAdminReviews(
            String authorizationHeader,
            Integer rating,
            String status,
            String facilityId,
            String keyword,
            int page,
            int size
    ) {
        authHelper.authenticateAdmin(authorizationHeader);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        List<Review> reviews = reviewRepository.findAllByOrderByCreatedAtDesc();

        if (rating != null) {
            reviews = reviews.stream()
                    .filter(r -> rating.equals(r.getRating()))
                    .collect(Collectors.toList());
        }

        String normalizedStatus = status != null ? status.trim().toUpperCase(Locale.ROOT) : "";
        if (!normalizedStatus.isEmpty() && !"ALL".equals(normalizedStatus)) {
            reviews = reviews.stream()
                    .filter(r -> normalizedStatus.equalsIgnoreCase(r.getStatus()))
                    .collect(Collectors.toList());
        }

        String normalizedFacilityId = facilityId != null ? facilityId.trim() : "";
        if (!normalizedFacilityId.isEmpty()) {
            reviews = reviews.stream()
                    .filter(r -> normalizedFacilityId.equals(r.getFacilityId()))
                    .collect(Collectors.toList());
        }

        if (reviews.isEmpty()) {
            return new PagedAdminReviews(Collections.emptyList(), PageMeta.of(safePage, safeSize, 0));
        }

        Set<String> customerIds = new LinkedHashSet<>();
        Set<String> facilityIds = new LinkedHashSet<>();
        Set<String> courtIds = new LinkedHashSet<>();
        for (Review r : reviews) {
            if (r.getCustomerId() != null) customerIds.add(r.getCustomerId());
            if (r.getFacilityId() != null) facilityIds.add(r.getFacilityId());
            if (r.getCourtId() != null) courtIds.add(r.getCourtId());
        }

        Map<String, User> customersById = new HashMap<>();
        if (!customerIds.isEmpty()) {
            for (User u : userRepository.findAllById(customerIds)) {
                if (u.getId() != null) customersById.put(u.getId(), u);
            }
        }

        Map<String, Facility> facilitiesById = new HashMap<>();
        if (!facilityIds.isEmpty()) {
            for (Facility f : facilityRepository.findAllById(facilityIds)) {
                if (f.getId() != null) facilitiesById.put(f.getId(), f);
            }
        }

        Map<String, Court> courtsById = new HashMap<>();
        if (!courtIds.isEmpty()) {
            for (Court c : courtRepository.findAllById(courtIds)) {
                if (c.getId() != null) courtsById.put(c.getId(), c);
            }
        }

        String normalizedKeyword = keyword != null ? keyword.trim().toLowerCase(Locale.ROOT) : "";
        if (!normalizedKeyword.isEmpty()) {
            reviews = reviews.stream()
                    .filter(r -> matchesKeyword(
                            r,
                            customersById.get(r.getCustomerId()),
                            facilitiesById.get(r.getFacilityId()),
                            courtsById.get(r.getCourtId()),
                            normalizedKeyword
                    ))
                    .collect(Collectors.toList());
        }

        long total = reviews.size();
        int fromIndex = Math.min(safePage * safeSize, reviews.size());
        int toIndex = Math.min(fromIndex + safeSize, reviews.size());

        List<OwnerReviewDto> items = new ArrayList<>();
        if (fromIndex < toIndex) {
            for (Review r : reviews.subList(fromIndex, toIndex)) {
                items.add(toDto(
                        r,
                        customersById.get(r.getCustomerId()),
                        facilitiesById.get(r.getFacilityId()),
                        courtsById.get(r.getCourtId())
                ));
            }
        }

        return new PagedAdminReviews(items, PageMeta.of(safePage, safeSize, total));
    }

    public OwnerReviewDto updateReviewStatus(
            String authorizationHeader,
            String reviewId,
            String status
    ) {
        authHelper.authenticateAdmin(authorizationHeader);
        if (reviewId == null || reviewId.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_REVIEW_ID", "Mã đánh giá không hợp lệ");
        }

        String normalizedStatus = status != null ? status.trim().toUpperCase(Locale.ROOT) : "";
        if (!VALID_STATUSES.contains(normalizedStatus)) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_STATUS",
                    "Trạng thái đánh giá phải là VISIBLE hoặc HIDDEN",
                    Collections.singletonList(new FieldErrorDetail("status", "INVALID_VALUE", "Trạng thái không hợp lệ"))
            );
        }

        Review review = reviewRepository.findById(reviewId.trim())
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "REVIEW_NOT_FOUND",
                        "Không tìm thấy đánh giá"
                ));

        review.setStatus(normalizedStatus);
        review.setUpdatedAt(Instant.now());
        Review saved = reviewRepository.save(review);

        // Tự động tính lại avgRating và reviewCount của cơ sở tương ứng
        if (saved.getFacilityId() != null) {
            recalculateFacilityRating(saved.getFacilityId());
        }

        User customer = saved.getCustomerId() != null ? userRepository.findById(saved.getCustomerId()).orElse(null) : null;
        Facility facility = saved.getFacilityId() != null ? facilityRepository.findById(saved.getFacilityId()).orElse(null) : null;
        Court court = saved.getCourtId() != null ? courtRepository.findById(saved.getCourtId()).orElse(null) : null;

        return toDto(saved, customer, facility, court);
    }

    public void recalculateFacilityRating(String facilityId) {
        Facility facility = facilityRepository.findById(facilityId).orElse(null);
        if (facility == null) {
            return;
        }
        List<Review> visibleReviews = reviewRepository.findByFacilityIdAndStatus(facilityId, "VISIBLE");
        int count = visibleReviews.size();
        double avg = 0.0;
        if (count > 0) {
            double sum = visibleReviews.stream()
                    .filter(r -> r.getRating() != null)
                    .mapToInt(Review::getRating)
                    .sum();
            avg = Math.round((sum / count) * 10.0) / 10.0;
        }
        facility.setAvgRating(avg);
        facility.setReviewCount(count);
        facility.setUpdatedAt(Instant.now());
        facilityRepository.save(facility);
    }

    private boolean matchesKeyword(Review r, User customer, Facility facility, Court court, String keyword) {
        if (r.getContent() != null && r.getContent().toLowerCase(Locale.ROOT).contains(keyword)) return true;
        if (customer != null && customer.getFullName() != null && customer.getFullName().toLowerCase(Locale.ROOT).contains(keyword)) return true;
        if (facility != null && facility.getName() != null && facility.getName().toLowerCase(Locale.ROOT).contains(keyword)) return true;
        if (court != null && court.getName() != null && court.getName().toLowerCase(Locale.ROOT).contains(keyword)) return true;
        return false;
    }

    private OwnerReviewDto toDto(Review review, User customer, Facility facility, Court court) {
        CustomerSummary customerSummary = customer != null
                ? CustomerSummary.builder()
                        .id(customer.getId())
                        .mongoId(customer.getId())
                        .fullName(customer.getFullName())
                        .email(customer.getEmail())
                        .phone(customer.getPhone())
                        .avatar(customer.getAvatar())
                        .build()
                : null;

        FacilitySummary facilitySummary = facility != null
                ? FacilitySummary.builder()
                        .id(facility.getId())
                        .mongoId(facility.getId())
                        .name(facility.getName())
                        .build()
                : null;

        CourtSummary courtSummary = court != null
                ? CourtSummary.builder()
                        .id(court.getId())
                        .mongoId(court.getId())
                        .name(court.getName())
                        .build()
                : null;

        return OwnerReviewDto.builder()
                .id(review.getId())
                .mongoId(review.getId())
                .bookingId(review.getBookingId())
                .customerId(review.getCustomerId())
                .customer(customerSummary)
                .facilityId(review.getFacilityId())
                .facility(facilitySummary)
                .courtId(review.getCourtId())
                .court(courtSummary)
                .rating(review.getRating())
                .content(review.getContent())
                .images(review.getImages() != null ? review.getImages() : Collections.emptyList())
                .ownerReply(review.getOwnerReply())
                .status(review.getStatus())
                .createdAt(review.getCreatedAt())
                .updatedAt(review.getUpdatedAt())
                .build();
    }
}

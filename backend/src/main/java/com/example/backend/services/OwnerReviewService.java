package com.example.backend.services;

import com.example.backend.dtos.booking.OwnerBookingDto.CourtSummary;
import com.example.backend.dtos.booking.OwnerBookingDto.CustomerSummary;
import com.example.backend.dtos.booking.OwnerBookingDto.FacilitySummary;
import com.example.backend.dtos.response.ApiErrorResponse.FieldErrorDetail;
import com.example.backend.dtos.review.OwnerReviewDto;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Court;
import com.example.backend.models.Facility;
import com.example.backend.models.Review;
import com.example.backend.models.User;
import com.example.backend.models.embedded.OwnerReply;
import com.example.backend.repositories.CourtRepository;
import com.example.backend.repositories.FacilityRepository;
import com.example.backend.repositories.ReviewRepository;
import com.example.backend.repositories.UserRepository;
import com.example.backend.security.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OwnerReviewService {

    private final ReviewRepository reviewRepository;
    private final FacilityRepository facilityRepository;
    private final CourtRepository courtRepository;
    private final UserRepository userRepository;
    private final JwtUtil jwtUtil;

    public List<OwnerReviewDto> getOwnerReviews(
            String authorizationHeader,
            String facilityId,
            Integer rating
    ) {
        User owner = authenticateOwner(authorizationHeader);

        List<Facility> ownedFacilities = facilityRepository.findByOwnerIdOrderByCreatedAtDesc(owner.getId());
        if (ownedFacilities.isEmpty()) {
            return Collections.emptyList();
        }

        Map<String, Facility> facilitiesById = new HashMap<>();
        for (Facility facility : ownedFacilities) {
            if (facility.getId() != null) {
                facilitiesById.put(facility.getId(), facility);
            }
        }

        String normalizedFacilityId = facilityId != null ? facilityId.trim() : "";
        Set<String> targetFacilityIds;
        if (!normalizedFacilityId.isEmpty()) {
            if (!facilitiesById.containsKey(normalizedFacilityId)) {
                throw new AppException(
                        HttpStatus.NOT_FOUND,
                        "FACILITY_NOT_FOUND",
                        "Không tìm thấy cơ sở thể thao thuộc quyền sở hữu của bạn"
                );
            }
            targetFacilityIds = Collections.singleton(normalizedFacilityId);
        } else {
            targetFacilityIds = facilitiesById.keySet();
        }

        List<Review> reviews = reviewRepository.findByFacilityIdInOrderByCreatedAtDesc(targetFacilityIds);
        if (reviews.isEmpty()) {
            return Collections.emptyList();
        }

        if (rating != null) {
            reviews = reviews.stream()
                    .filter(r -> rating.equals(r.getRating()))
                    .collect(Collectors.toList());
        }

        if (reviews.isEmpty()) {
            return Collections.emptyList();
        }

        Set<String> customerIds = new LinkedHashSet<>();
        Set<String> courtIds = new LinkedHashSet<>();
        for (Review review : reviews) {
            if (review.getCustomerId() != null) {
                customerIds.add(review.getCustomerId());
            }
            if (review.getCourtId() != null) {
                courtIds.add(review.getCourtId());
            }
        }

        Map<String, User> customersById = new HashMap<>();
        if (!customerIds.isEmpty()) {
            for (User customer : userRepository.findAllById(customerIds)) {
                if (customer.getId() != null) {
                    customersById.put(customer.getId(), customer);
                }
            }
        }

        Map<String, Court> courtsById = new HashMap<>();
        if (!courtIds.isEmpty()) {
            for (Court court : courtRepository.findAllById(courtIds)) {
                if (court.getId() != null) {
                    courtsById.put(court.getId(), court);
                }
            }
        }

        List<OwnerReviewDto> result = new ArrayList<>(reviews.size());
        for (Review review : reviews) {
            User customer = customersById.get(review.getCustomerId());
            Facility facility = facilitiesById.get(review.getFacilityId());
            Court court = courtsById.get(review.getCourtId());
            result.add(toDto(review, customer, facility, court));
        }
        return result;
    }

    public OwnerReviewDto replyToReview(
            String authorizationHeader,
            String reviewId,
            String content
    ) {
        User owner = authenticateOwner(authorizationHeader);

        if (reviewId == null || reviewId.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_REVIEW_ID", "Mã đánh giá không hợp lệ");
        }

        String trimmedContent = content != null ? content.trim().replaceAll("\\s+", " ") : "";
        if (trimmedContent.isEmpty()) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Nội dung phản hồi đánh giá không được để trống",
                    Collections.singletonList(new FieldErrorDetail("content", "REQUIRED", "Vui lòng nhập nội dung phản hồi"))
            );
        }
        if (trimmedContent.length() > 1000) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Nội dung phản hồi không được vượt quá 1000 ký tự",
                    Collections.singletonList(new FieldErrorDetail("content", "INVALID_LENGTH", "Nội dung phản hồi tối đa 1000 ký tự"))
            );
        }

        Review review = reviewRepository.findById(reviewId.trim())
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "REVIEW_NOT_FOUND",
                        "Không tìm thấy đánh giá"
                ));

        Facility facility = review.getFacilityId() != null
                ? facilityRepository.findById(review.getFacilityId()).orElse(null)
                : null;

        if (facility == null || !owner.getId().equals(facility.getOwnerId())) {
            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "REVIEW_NOT_FOUND",
                    "Không tìm thấy đánh giá thuộc cơ sở của bạn"
            );
        }

        Instant now = Instant.now();
        review.setOwnerReply(OwnerReply.builder()
                .content(trimmedContent)
                .repliedAt(now)
                .build());
        review.setUpdatedAt(now);

        Review saved = reviewRepository.save(review);

        User customer = saved.getCustomerId() != null
                ? userRepository.findById(saved.getCustomerId()).orElse(null)
                : null;
        Court court = saved.getCourtId() != null
                ? courtRepository.findById(saved.getCourtId()).orElse(null)
                : null;

        return toDto(saved, customer, facility, court);
    }

    private OwnerReviewDto toDto(
            Review review,
            User customer,
            Facility facility,
            Court court
    ) {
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

    private User authenticateOwner(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "UNAUTHORIZED",
                    "Vui lòng đăng nhập để tiếp tục"
            );
        }

        String accessToken = authorizationHeader.substring(7).trim();
        String userId = jwtUtil.extractUserId(accessToken);
        if (userId == null || userId.isBlank()) {
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_ACCESS_TOKEN",
                    "Access token không hợp lệ hoặc đã hết hạn"
            );
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AppException(
                        HttpStatus.UNAUTHORIZED,
                        "USER_NOT_FOUND",
                        "Không tìm thấy thông tin tài khoản"
                ));

        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_NOT_ACTIVE",
                    "Tài khoản của bạn đã bị khóa hoặc ngừng hoạt động"
            );
        }

        List<String> roles = user.getRoles() != null ? user.getRoles() : Collections.emptyList();
        if (!roles.contains("OWNER")) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN_OWNER_ONLY",
                    "Bạn không có quyền Chủ sân (OWNER) để truy cập tài nguyên này"
            );
        }

        return user;
    }
}

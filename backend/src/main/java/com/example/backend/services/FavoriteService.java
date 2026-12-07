package com.example.backend.services;

import com.example.backend.dtos.favorite.CreateFavoriteRequest;
import com.example.backend.dtos.favorite.FavoriteDto;
import com.example.backend.dtos.favorite.FavoriteDto.TargetDetail;
import com.example.backend.dtos.response.ApiErrorResponse.FieldErrorDetail;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Court;
import com.example.backend.models.Facility;
import com.example.backend.models.Favorite;
import com.example.backend.models.SportsCategory;
import com.example.backend.models.User;
import com.example.backend.repositories.CourtRepository;
import com.example.backend.repositories.FacilityRepository;
import com.example.backend.repositories.FavoriteRepository;
import com.example.backend.repositories.SportsCategoryRepository;
import com.example.backend.security.AuthHelper;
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
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class FavoriteService {

    private static final Set<String> VALID_TARGET_TYPES = Set.of("FACILITY", "COURT");

    private final FavoriteRepository favoriteRepository;
    private final FacilityRepository facilityRepository;
    private final CourtRepository courtRepository;
    private final SportsCategoryRepository sportsCategoryRepository;
    private final AuthHelper authHelper;

    public List<FavoriteDto> getMyFavorites(String authorizationHeader, String targetType) {
        User user = authHelper.authenticateUser(authorizationHeader);

        String normalizedType = targetType != null ? targetType.trim().toUpperCase(Locale.ROOT) : "";
        List<Favorite> favorites;
        if (!normalizedType.isEmpty() && !"ALL".equals(normalizedType)) {
            if (!VALID_TARGET_TYPES.contains(normalizedType)) {
                throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_TARGET_TYPE", "Loại mục yêu thích phải là FACILITY hoặc COURT");
            }
            favorites = favoriteRepository.findByUserIdAndTargetTypeOrderByCreatedAtDesc(user.getId(), normalizedType);
        } else {
            favorites = favoriteRepository.findByUserIdOrderByCreatedAtDesc(user.getId());
        }

        if (favorites.isEmpty()) {
            return Collections.emptyList();
        }

        Set<String> facilityIds = new LinkedHashSet<>();
        Set<String> courtIds = new LinkedHashSet<>();
        for (Favorite fav : favorites) {
            if ("FACILITY".equalsIgnoreCase(fav.getTargetType()) && fav.getTargetId() != null) {
                facilityIds.add(fav.getTargetId());
            } else if ("COURT".equalsIgnoreCase(fav.getTargetType()) && fav.getTargetId() != null) {
                courtIds.add(fav.getTargetId());
            }
        }

        Map<String, Court> courtsById = new HashMap<>();
        Set<String> categoryIds = new LinkedHashSet<>();
        if (!courtIds.isEmpty()) {
            for (Court court : courtRepository.findAllById(courtIds)) {
                if (court.getId() != null) {
                    courtsById.put(court.getId(), court);
                    if (court.getFacilityId() != null) facilityIds.add(court.getFacilityId());
                    if (court.getCategoryId() != null) categoryIds.add(court.getCategoryId());
                }
            }
        }

        Map<String, Facility> facilitiesById = new HashMap<>();
        if (!facilityIds.isEmpty()) {
            for (Facility facility : facilityRepository.findAllById(facilityIds)) {
                if (facility.getId() != null) {
                    facilitiesById.put(facility.getId(), facility);
                }
            }
        }

        Map<String, SportsCategory> categoriesById = new HashMap<>();
        if (!categoryIds.isEmpty()) {
            for (SportsCategory cat : sportsCategoryRepository.findAllById(categoryIds)) {
                if (cat.getId() != null) {
                    categoriesById.put(cat.getId(), cat);
                }
            }
        }

        List<FavoriteDto> result = new ArrayList<>(favorites.size());
        for (Favorite fav : favorites) {
            TargetDetail target = null;
            if ("FACILITY".equalsIgnoreCase(fav.getTargetType())) {
                Facility f = facilitiesById.get(fav.getTargetId());
                if (f != null) {
                    target = buildFacilityTarget(f);
                }
            } else if ("COURT".equalsIgnoreCase(fav.getTargetType())) {
                Court c = courtsById.get(fav.getTargetId());
                if (c != null) {
                    target = buildCourtTarget(
                            c,
                            facilitiesById.get(c.getFacilityId()),
                            categoriesById.get(c.getCategoryId())
                    );
                }
            }

            result.add(FavoriteDto.builder()
                    .id(fav.getId())
                    .mongoId(fav.getId())
                    .userId(fav.getUserId())
                    .targetType(fav.getTargetType())
                    .targetId(fav.getTargetId())
                    .target(target)
                    .createdAt(fav.getCreatedAt())
                    .build());
        }

        return result;
    }

    public Map<String, Object> checkFavorite(String authorizationHeader, String targetType, String targetId) {
        User user = authHelper.authenticateUser(authorizationHeader);
        String normalizedType = validateTargetType(targetType);
        String cleanTargetId = targetId != null ? targetId.trim() : "";
        if (cleanTargetId.isEmpty() || !cleanTargetId.matches("^[0-9a-fA-F]{24}$")) {
            return Map.of("favorited", false);
        }

        Optional<Favorite> existing = favoriteRepository.findByUserIdAndTargetTypeAndTargetId(
                user.getId(), normalizedType, cleanTargetId
        );
        if (existing.isPresent()) {
            return Map.of("favorited", true, "favoriteId", existing.get().getId());
        }
        return Map.of("favorited", false);
    }

    public FavoriteDto addFavorite(String authorizationHeader, CreateFavoriteRequest request) {
        User user = authHelper.authenticateUser(authorizationHeader);
        if (request == null) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu yêu thích không được để trống");
        }

        String targetType = validateTargetType(request.getTargetType());
        String targetId = request.getTargetId() != null ? request.getTargetId().trim() : "";
        if (targetId.isEmpty() || !targetId.matches("^[0-9a-fA-F]{24}$")) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_TARGET_ID",
                    "Mã cơ sở / sân không hợp lệ",
                    Collections.singletonList(new FieldErrorDetail("targetId", "INVALID_FORMAT", "targetId phải là MongoDB ObjectId hợp lệ"))
            );
        }

        TargetDetail targetDetail;
        if ("FACILITY".equals(targetType)) {
            Facility facility = facilityRepository.findById(targetId)
                    .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "FACILITY_NOT_FOUND", "Không tìm thấy cơ sở thể thao"));
            targetDetail = buildFacilityTarget(facility);
        } else {
            Court court = courtRepository.findById(targetId)
                    .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "COURT_NOT_FOUND", "Không tìm thấy sân thể thao"));
            Facility facility = court.getFacilityId() != null ? facilityRepository.findById(court.getFacilityId()).orElse(null) : null;
            SportsCategory category = court.getCategoryId() != null ? sportsCategoryRepository.findById(court.getCategoryId()).orElse(null) : null;
            targetDetail = buildCourtTarget(court, facility, category);
        }

        if (favoriteRepository.existsByUserIdAndTargetTypeAndTargetId(user.getId(), targetType, targetId)) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "FAVORITE_ALREADY_EXISTS",
                    "Mục này đã có trong danh sách yêu thích của bạn"
            );
        }

        Favorite favorite = Favorite.builder()
                .userId(user.getId())
                .targetType(targetType)
                .targetId(targetId)
                .createdAt(Instant.now())
                .build();

        Favorite saved = favoriteRepository.save(favorite);
        return FavoriteDto.builder()
                .id(saved.getId())
                .mongoId(saved.getId())
                .userId(saved.getUserId())
                .targetType(saved.getTargetType())
                .targetId(saved.getTargetId())
                .target(targetDetail)
                .createdAt(saved.getCreatedAt())
                .build();
    }

    public void deleteFavorite(String authorizationHeader, String favoriteId) {
        User user = authHelper.authenticateUser(authorizationHeader);
        if (favoriteId == null || favoriteId.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_FAVORITE_ID", "Mã mục yêu thích không hợp lệ");
        }

        Favorite favorite = favoriteRepository.findById(favoriteId.trim())
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "FAVORITE_NOT_FOUND",
                        "Không tìm thấy mục yêu thích"
                ));

        if (!user.getId().equals(favorite.getUserId())) {
            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "FAVORITE_NOT_FOUND",
                    "Không tìm thấy mục yêu thích của bạn"
            );
        }

        favoriteRepository.delete(favorite);
    }

    public void deleteFavoriteByTarget(String authorizationHeader, String targetType, String targetId) {
        User user = authHelper.authenticateUser(authorizationHeader);
        String normalizedType = validateTargetType(targetType);
        String cleanTargetId = targetId != null ? targetId.trim() : "";
        if (cleanTargetId.isEmpty() || !cleanTargetId.matches("^[0-9a-fA-F]{24}$")) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_TARGET_ID", "Mã cơ sở / sân không hợp lệ");
        }

        Favorite favorite = favoriteRepository
                .findByUserIdAndTargetTypeAndTargetId(user.getId(), normalizedType, cleanTargetId)
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "FAVORITE_NOT_FOUND",
                        "Mục này không có trong danh sách yêu thích"
                ));

        favoriteRepository.delete(favorite);
    }

    private String validateTargetType(String targetType) {
        String normalized = targetType != null ? targetType.trim().toUpperCase(Locale.ROOT) : "";
        if (!VALID_TARGET_TYPES.contains(normalized)) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_TARGET_TYPE",
                    "targetType phải là FACILITY hoặc COURT",
                    Collections.singletonList(new FieldErrorDetail("targetType", "INVALID_VALUE", "Chỉ chấp nhận FACILITY hoặc COURT"))
            );
        }
        return normalized;
    }

    private TargetDetail buildFacilityTarget(Facility f) {
        return TargetDetail.builder()
                .id(f.getId())
                .mongoId(f.getId())
                .name(f.getName())
                .description(f.getDescription())
                .status(f.getStatus())
                .images(f.getImages() != null ? f.getImages() : Collections.emptyList())
                .address(f.getAddress())
                .avgRating(f.getAvgRating() != null ? f.getAvgRating() : 0.0)
                .reviewCount(f.getReviewCount() != null ? f.getReviewCount() : 0)
                .build();
    }

    private TargetDetail buildCourtTarget(Court c, Facility facility, SportsCategory category) {
        return TargetDetail.builder()
                .id(c.getId())
                .mongoId(c.getId())
                .name(c.getName())
                .description(c.getDescription())
                .status(c.getStatus())
                .images(c.getImages() != null ? c.getImages() : Collections.emptyList())
                .address(facility != null ? facility.getAddress() : null)
                .facilityId(c.getFacilityId())
                .facilityName(facility != null ? facility.getName() : null)
                .categoryId(c.getCategoryId())
                .categoryName(category != null ? category.getName() : null)
                .capacity(c.getCapacity())
                .avgRating(facility != null && facility.getAvgRating() != null ? facility.getAvgRating() : 0.0)
                .reviewCount(facility != null && facility.getReviewCount() != null ? facility.getReviewCount() : 0)
                .build();
    }
}

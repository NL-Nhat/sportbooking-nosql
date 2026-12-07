package com.example.backend.services;

import com.example.backend.dtos.admin.AdminFacilityDto;
import com.example.backend.dtos.booking.OwnerBookingDto.CustomerSummary;
import com.example.backend.dtos.ownerapp.RejectReasonRequest;
import com.example.backend.dtos.response.PageMeta;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Court;
import com.example.backend.models.Facility;
import com.example.backend.models.User;
import com.example.backend.models.embedded.Address;
import com.example.backend.repositories.CourtRepository;
import com.example.backend.repositories.FacilityRepository;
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
public class AdminFacilityService {

    private final FacilityRepository facilityRepository;
    private final CourtRepository courtRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final AuthHelper authHelper;

    @Data
    @AllArgsConstructor
    public static class PagedAdminFacilities {
        private List<AdminFacilityDto> items;
        private PageMeta meta;
    }

    public PagedAdminFacilities getFacilities(
            String authorizationHeader,
            String status,
            String keyword,
            int page,
            int size
    ) {
        authHelper.authenticateAdmin(authorizationHeader);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        String normalizedStatus = status != null ? status.trim().toUpperCase(Locale.ROOT) : "";
        List<Facility> facilities = (!normalizedStatus.isEmpty() && !"ALL".equals(normalizedStatus))
                ? facilityRepository.findByStatusOrderByCreatedAtDesc(normalizedStatus)
                : facilityRepository.findAllByOrderByCreatedAtDesc();

        if (facilities.isEmpty()) {
            return new PagedAdminFacilities(Collections.emptyList(), PageMeta.of(safePage, safeSize, 0));
        }

        Set<String> ownerIds = new LinkedHashSet<>();
        Set<String> facilityIds = new LinkedHashSet<>();
        for (Facility f : facilities) {
            if (f.getOwnerId() != null) {
                ownerIds.add(f.getOwnerId());
            }
            if (f.getId() != null) {
                facilityIds.add(f.getId());
            }
        }

        Map<String, User> ownersById = new HashMap<>();
        if (!ownerIds.isEmpty()) {
            for (User u : userRepository.findAllById(ownerIds)) {
                if (u.getId() != null) {
                    ownersById.put(u.getId(), u);
                }
            }
        }

        Map<String, Long> courtCountByFacilityId = new HashMap<>();
        if (!facilityIds.isEmpty()) {
            for (Court court : courtRepository.findByFacilityIdIn(facilityIds)) {
                if (court.getFacilityId() != null) {
                    courtCountByFacilityId.merge(court.getFacilityId(), 1L, Long::sum);
                }
            }
        }

        String normalizedKeyword = keyword != null ? keyword.trim().toLowerCase(Locale.ROOT) : "";
        if (!normalizedKeyword.isEmpty()) {
            facilities = facilities.stream()
                    .filter(f -> matchesKeyword(f, ownersById.get(f.getOwnerId()), normalizedKeyword))
                    .collect(Collectors.toList());
        }

        long total = facilities.size();
        int fromIndex = Math.min(safePage * safeSize, facilities.size());
        int toIndex = Math.min(fromIndex + safeSize, facilities.size());

        List<AdminFacilityDto> items = new ArrayList<>();
        if (fromIndex < toIndex) {
            for (Facility f : facilities.subList(fromIndex, toIndex)) {
                items.add(toDto(
                        f,
                        ownersById.get(f.getOwnerId()),
                        courtCountByFacilityId.getOrDefault(f.getId(), 0L)
                ));
            }
        }

        return new PagedAdminFacilities(items, PageMeta.of(safePage, safeSize, total));
    }

    public AdminFacilityDto getFacilityDetail(String authorizationHeader, String facilityId) {
        authHelper.authenticateAdmin(authorizationHeader);
        Facility facility = findFacilityOrThrow(facilityId);
        User owner = facility.getOwnerId() != null ? userRepository.findById(facility.getOwnerId()).orElse(null) : null;
        long courtCount = courtRepository.findByFacilityIdOrderByCreatedAtAsc(facility.getId()).size();
        return toDto(facility, owner, courtCount);
    }

    public AdminFacilityDto approveFacility(String authorizationHeader, String facilityId) {
        authHelper.authenticateAdmin(authorizationHeader);
        Facility facility = findFacilityOrThrow(facilityId);

        if ("APPROVED".equalsIgnoreCase(facility.getStatus())) {
            throw new AppException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "FACILITY_ALREADY_APPROVED",
                    "Cơ sở thể thao này đã được phê duyệt hoạt động trước đó"
            );
        }

        if (!"PENDING".equalsIgnoreCase(facility.getStatus())) {
            throw new AppException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "INVALID_FACILITY_STATUS",
                    "Chỉ có thể phê duyệt cơ sở thể thao đang ở trạng thái chờ duyệt (PENDING)"
            );
        }

        facility.setStatus("APPROVED");
        facility.setUpdatedAt(Instant.now());
        Facility saved = facilityRepository.save(facility);

        if (saved.getOwnerId() != null) {
            notificationService.createNotification(
                    saved.getOwnerId(),
                    "OWNER",
                    "Cơ sở thể thao đã được phê duyệt",
                    "Cơ sở thể thao \"" + saved.getName() + "\" của bạn đã được Quản trị viên phê duyệt và bắt đầu hiển thị công khai.",
                    "FACILITY",
                    saved.getId()
            );
        }

        User owner = saved.getOwnerId() != null ? userRepository.findById(saved.getOwnerId()).orElse(null) : null;
        long courtCount = courtRepository.findByFacilityIdOrderByCreatedAtAsc(saved.getId()).size();
        return toDto(saved, owner, courtCount);
    }

    public AdminFacilityDto rejectFacility(
            String authorizationHeader,
            String facilityId,
            RejectReasonRequest request
    ) {
        authHelper.authenticateAdmin(authorizationHeader);
        Facility facility = findFacilityOrThrow(facilityId);

        if (!"PENDING".equalsIgnoreCase(facility.getStatus())) {
            throw new AppException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "INVALID_FACILITY_STATUS",
                    "Chỉ có thể từ chối cơ sở thể thao đang ở trạng thái chờ duyệt (PENDING)"
            );
        }

        String reason = request != null ? request.resolveReason() : "";
        facility.setStatus("REJECTED");
        facility.setUpdatedAt(Instant.now());
        Facility saved = facilityRepository.save(facility);

        if (saved.getOwnerId() != null) {
            String message = reason.isEmpty()
                    ? "Cơ sở thể thao \"" + saved.getName() + "\" của bạn chưa được Quản trị viên phê duyệt. Vui lòng cập nhật lại thông tin và gửi duyệt lại."
                    : "Cơ sở thể thao \"" + saved.getName() + "\" của bạn đã bị từ chối. Lý do: " + reason;
            notificationService.createNotification(
                    saved.getOwnerId(),
                    "OWNER",
                    "Cơ sở thể thao bị từ chối xét duyệt",
                    message,
                    "FACILITY",
                    saved.getId()
            );
        }

        User owner = saved.getOwnerId() != null ? userRepository.findById(saved.getOwnerId()).orElse(null) : null;
        long courtCount = courtRepository.findByFacilityIdOrderByCreatedAtAsc(saved.getId()).size();
        return toDto(saved, owner, courtCount);
    }

    private Facility findFacilityOrThrow(String facilityId) {
        if (facilityId == null || facilityId.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_FACILITY_ID", "Mã cơ sở thể thao không hợp lệ");
        }
        return facilityRepository.findById(facilityId.trim())
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "FACILITY_NOT_FOUND",
                        "Không tìm thấy cơ sở thể thao"
                ));
    }

    private boolean matchesKeyword(Facility f, User owner, String keyword) {
        if (f.getName() != null && f.getName().toLowerCase(Locale.ROOT).contains(keyword)) {
            return true;
        }
        Address addr = f.getAddress();
        if (addr != null) {
            if (addr.getDetail() != null && addr.getDetail().toLowerCase(Locale.ROOT).contains(keyword)) {
                return true;
            }
            if (addr.getDistrict() != null && addr.getDistrict().toLowerCase(Locale.ROOT).contains(keyword)) {
                return true;
            }
            if (addr.getWard() != null && addr.getWard().toLowerCase(Locale.ROOT).contains(keyword)) {
                return true;
            }
        }
        if (owner != null) {
            if (owner.getFullName() != null && owner.getFullName().toLowerCase(Locale.ROOT).contains(keyword)) {
                return true;
            }
            if (owner.getEmail() != null && owner.getEmail().toLowerCase(Locale.ROOT).contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private AdminFacilityDto toDto(Facility facility, User owner, long courtCount) {
        CustomerSummary ownerSummary = owner != null
                ? CustomerSummary.builder()
                        .id(owner.getId())
                        .mongoId(owner.getId())
                        .fullName(owner.getFullName())
                        .email(owner.getEmail())
                        .phone(owner.getPhone())
                        .avatar(owner.getAvatar())
                        .build()
                : null;

        return AdminFacilityDto.builder()
                .id(facility.getId())
                .mongoId(facility.getId())
                .ownerId(facility.getOwnerId())
                .owner(ownerSummary)
                .name(facility.getName())
                .description(facility.getDescription())
                .address(facility.getAddress())
                .location(facility.getLocation())
                .images(facility.getImages() != null ? facility.getImages() : Collections.emptyList())
                .amenities(facility.getAmenities() != null ? facility.getAmenities() : Collections.emptyList())
                .status(facility.getStatus())
                .courtCount(courtCount)
                .avgRating(facility.getAvgRating() != null ? facility.getAvgRating() : 0.0)
                .reviewCount(facility.getReviewCount() != null ? facility.getReviewCount() : 0)
                .createdAt(facility.getCreatedAt())
                .updatedAt(facility.getUpdatedAt())
                .build();
    }
}

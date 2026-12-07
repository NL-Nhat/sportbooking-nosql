package com.example.backend.services;

import com.example.backend.dtos.booking.OwnerBookingDto.CustomerSummary;
import com.example.backend.dtos.ownerapp.CreateOwnerApplicationRequest;
import com.example.backend.dtos.ownerapp.OwnerApplicationDto;
import com.example.backend.dtos.ownerapp.RejectReasonRequest;
import com.example.backend.dtos.response.ApiErrorResponse.FieldErrorDetail;
import com.example.backend.dtos.response.PageMeta;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.OwnerApplication;
import com.example.backend.models.User;
import com.example.backend.models.embedded.Address;
import com.example.backend.models.embedded.ApplicationDocument;
import com.example.backend.repositories.OwnerApplicationRepository;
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
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OwnerApplicationService {

    private static final Pattern PHONE_PATTERN = Pattern.compile("^(0|\\+84)[0-9]{9,10}$");

    private final OwnerApplicationRepository ownerApplicationRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final AuthHelper authHelper;

    @Data
    @AllArgsConstructor
    public static class PagedOwnerApplications {
        private List<OwnerApplicationDto> items;
        private PageMeta meta;
    }

    public OwnerApplicationDto getMyApplication(String authorizationHeader) {
        User user = authHelper.authenticateUser(authorizationHeader);
        Optional<OwnerApplication> appOpt = ownerApplicationRepository.findFirstByUserIdOrderByCreatedAtDesc(user.getId());
        if (appOpt.isEmpty()) {
            return null;
        }
        OwnerApplication app = appOpt.get();
        User reviewer = app.getReviewedBy() != null
                ? userRepository.findById(app.getReviewedBy()).orElse(null)
                : null;
        return toDto(app, user, reviewer);
    }

    public OwnerApplicationDto submitApplication(
            String authorizationHeader,
            CreateOwnerApplicationRequest request
    ) {
        User user = authHelper.authenticateUser(authorizationHeader);

        List<String> roles = user.getRoles() != null ? user.getRoles() : Collections.emptyList();
        if (roles.contains("OWNER")) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "ALREADY_OWNER",
                    "Tài khoản của bạn đã có quyền Chủ sân (OWNER)"
            );
        }

        if (ownerApplicationRepository.existsByUserIdAndStatus(user.getId(), "PENDING")) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "APPLICATION_ALREADY_PENDING",
                    "Bạn đang có một hồ sơ đăng ký Chủ sân chờ xét duyệt"
            );
        }

        if (request == null) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu hồ sơ không được để trống");
        }

        String businessName = request.getBusinessName() != null
                ? request.getBusinessName().trim().replaceAll("\\s+", " ")
                : "";
        String contactPhone = request.getContactPhone() != null
                ? request.getContactPhone().trim().replaceAll("[\\s.-]", "")
                : "";

        Address rawAddr = request.getBusinessAddress();
        String province = rawAddr != null && rawAddr.getProvince() != null && !rawAddr.getProvince().trim().isEmpty()
                ? rawAddr.getProvince().trim()
                : "Đà Nẵng";
        String district = rawAddr != null && rawAddr.getDistrict() != null ? rawAddr.getDistrict().trim() : "";
        String ward = rawAddr != null && rawAddr.getWard() != null ? rawAddr.getWard().trim() : "";
        String detail = rawAddr != null && rawAddr.getDetail() != null ? rawAddr.getDetail().trim() : "";

        List<FieldErrorDetail> errors = new ArrayList<>();
        if (businessName.isEmpty()) {
            errors.add(new FieldErrorDetail("businessName", "REQUIRED", "Tên doanh nghiệp / hộ kinh doanh không được để trống"));
        } else if (businessName.length() < 3 || businessName.length() > 150) {
            errors.add(new FieldErrorDetail("businessName", "INVALID_LENGTH", "Tên doanh nghiệp phải từ 3 đến 150 ký tự"));
        }

        if (contactPhone.isEmpty()) {
            errors.add(new FieldErrorDetail("contactPhone", "REQUIRED", "Số điện thoại liên hệ không được để trống"));
        } else if (!PHONE_PATTERN.matcher(contactPhone).matches()) {
            errors.add(new FieldErrorDetail("contactPhone", "INVALID_FORMAT", "Số điện thoại liên hệ không đúng định dạng"));
        }

        if (district.isEmpty()) {
            errors.add(new FieldErrorDetail("businessAddress.district", "REQUIRED", "Quận / Huyện không được để trống"));
        }
        if (detail.isEmpty()) {
            errors.add(new FieldErrorDetail("businessAddress.detail", "REQUIRED", "Địa chỉ chi tiết không được để trống"));
        }

        if (!errors.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu hồ sơ đăng ký Chủ sân không hợp lệ", errors);
        }

        Instant now = Instant.now();
        List<ApplicationDocument> sanitizedDocs = new ArrayList<>();
        if (request.getDocuments() != null) {
            for (ApplicationDocument doc : request.getDocuments()) {
                if (doc == null || doc.getFileUrl() == null || doc.getFileUrl().isBlank()) {
                    continue;
                }
                String fileUrl = doc.getFileUrl().trim();
                String fileName = (doc.getFileName() != null && !doc.getFileName().isBlank())
                        ? doc.getFileName().trim()
                        : fileUrl.substring(fileUrl.lastIndexOf('/') + 1);
                String docType = (doc.getDocumentType() != null && !doc.getDocumentType().isBlank())
                        ? doc.getDocumentType().trim().toUpperCase(Locale.ROOT)
                        : "OTHER";
                sanitizedDocs.add(ApplicationDocument.builder()
                        .fileUrl(fileUrl)
                        .fileName(fileName)
                        .documentType(docType)
                        .uploadedAt(doc.getUploadedAt() != null ? doc.getUploadedAt() : now)
                        .build());
            }
        }

        OwnerApplication application = OwnerApplication.builder()
                .userId(user.getId())
                .businessName(businessName)
                .businessAddress(Address.builder()
                        .province(province)
                        .district(district)
                        .ward(ward)
                        .detail(detail)
                        .build())
                .contactPhone(contactPhone)
                .documents(sanitizedDocs)
                .status("PENDING")
                .createdAt(now)
                .updatedAt(now)
                .build();

        OwnerApplication saved = ownerApplicationRepository.save(application);

        user.setOwnerStatus("PENDING");
        user.setUpdatedAt(now);
        userRepository.save(user);

        // Gửi thông báo cho các Admin về hồ sơ mới
        List<User> admins = userRepository.findByRolesContaining("ADMIN");
        for (User admin : admins) {
            notificationService.createNotification(
                    admin.getId(),
                    "OWNER",
                    "Hồ sơ đăng ký Chủ sân mới",
                    user.getFullName() + " vừa nộp hồ sơ đăng ký Chủ sân cho \"" + businessName + "\".",
                    "OWNER_APPLICATION",
                    saved.getId()
            );
        }

        return toDto(saved, user, null);
    }

    public PagedOwnerApplications getAdminApplications(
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
        List<OwnerApplication> apps = (!normalizedStatus.isEmpty() && !"ALL".equals(normalizedStatus))
                ? ownerApplicationRepository.findByStatusOrderByCreatedAtDesc(normalizedStatus)
                : ownerApplicationRepository.findAllByOrderByCreatedAtDesc();

        if (apps.isEmpty()) {
            return new PagedOwnerApplications(Collections.emptyList(), PageMeta.of(safePage, safeSize, 0));
        }

        Set<String> userIds = new LinkedHashSet<>();
        for (OwnerApplication app : apps) {
            if (app.getUserId() != null) {
                userIds.add(app.getUserId());
            }
            if (app.getReviewedBy() != null) {
                userIds.add(app.getReviewedBy());
            }
        }

        Map<String, User> usersById = new HashMap<>();
        if (!userIds.isEmpty()) {
            for (User u : userRepository.findAllById(userIds)) {
                if (u.getId() != null) {
                    usersById.put(u.getId(), u);
                }
            }
        }

        String normalizedKeyword = keyword != null ? keyword.trim().toLowerCase(Locale.ROOT) : "";
        if (!normalizedKeyword.isEmpty()) {
            apps = apps.stream()
                    .filter(a -> matchesKeyword(a, usersById.get(a.getUserId()), normalizedKeyword))
                    .collect(Collectors.toList());
        }

        long total = apps.size();
        int fromIndex = Math.min(safePage * safeSize, apps.size());
        int toIndex = Math.min(fromIndex + safeSize, apps.size());
        List<OwnerApplicationDto> pageItems = new ArrayList<>();
        if (fromIndex < toIndex) {
            for (OwnerApplication app : apps.subList(fromIndex, toIndex)) {
                pageItems.add(toDto(app, usersById.get(app.getUserId()), usersById.get(app.getReviewedBy())));
            }
        }

        return new PagedOwnerApplications(pageItems, PageMeta.of(safePage, safeSize, total));
    }

    public OwnerApplicationDto getAdminApplicationDetail(String authorizationHeader, String applicationId) {
        authHelper.authenticateAdmin(authorizationHeader);
        if (applicationId == null || applicationId.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_APPLICATION_ID", "Mã hồ sơ không hợp lệ");
        }

        OwnerApplication app = ownerApplicationRepository.findById(applicationId.trim())
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "APPLICATION_NOT_FOUND",
                        "Không tìm thấy hồ sơ đăng ký Chủ sân"
                ));

        User applicant = app.getUserId() != null ? userRepository.findById(app.getUserId()).orElse(null) : null;
        User reviewer = app.getReviewedBy() != null ? userRepository.findById(app.getReviewedBy()).orElse(null) : null;
        return toDto(app, applicant, reviewer);
    }

    public OwnerApplicationDto approveApplication(String authorizationHeader, String applicationId) {
        User admin = authHelper.authenticateAdmin(authorizationHeader);
        if (applicationId == null || applicationId.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_APPLICATION_ID", "Mã hồ sơ không hợp lệ");
        }

        OwnerApplication app = ownerApplicationRepository.findById(applicationId.trim())
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "APPLICATION_NOT_FOUND",
                        "Không tìm thấy hồ sơ đăng ký Chủ sân"
                ));

        if (!"PENDING".equalsIgnoreCase(app.getStatus())) {
            throw new AppException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "INVALID_APPLICATION_STATUS",
                    "Chỉ có thể phê duyệt hồ sơ đang ở trạng thái chờ duyệt (PENDING)"
            );
        }

        User applicant = userRepository.findById(app.getUserId())
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "USER_NOT_FOUND",
                        "Không tìm thấy người nộp hồ sơ"
                ));

        Instant now = Instant.now();
        app.setStatus("APPROVED");
        app.setReviewedBy(admin.getId());
        app.setReviewedAt(now);
        app.setRejectionReason(null);
        app.setUpdatedAt(now);
        OwnerApplication savedApp = ownerApplicationRepository.save(app);

        List<String> updatedRoles = new ArrayList<>(
                applicant.getRoles() != null ? applicant.getRoles() : Collections.singletonList("CUSTOMER")
        );
        if (!updatedRoles.contains("CUSTOMER")) {
            updatedRoles.add("CUSTOMER");
        }
        if (!updatedRoles.contains("OWNER")) {
            updatedRoles.add("OWNER");
        }
        applicant.setRoles(updatedRoles);
        applicant.setOwnerStatus("APPROVED");
        applicant.setUpdatedAt(now);
        User savedUser = userRepository.save(applicant);

        notificationService.createNotification(
                savedUser.getId(),
                "OWNER",
                "Hồ sơ đăng ký Chủ sân đã được phê duyệt",
                "Chúc mừng! Hồ sơ đăng ký Chủ sân \"" + savedApp.getBusinessName() + "\" đã được Quản trị viên phê duyệt. Bạn đã có thể vào Cổng Chủ Sân để tạo cơ sở và quản lý sân.",
                "OWNER_APPLICATION",
                savedApp.getId()
        );

        return toDto(savedApp, savedUser, admin);
    }

    public OwnerApplicationDto rejectApplication(
            String authorizationHeader,
            String applicationId,
            RejectReasonRequest request
    ) {
        User admin = authHelper.authenticateAdmin(authorizationHeader);
        if (applicationId == null || applicationId.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_APPLICATION_ID", "Mã hồ sơ không hợp lệ");
        }

        String reason = request != null ? request.resolveReason() : "";
        if (reason.isEmpty()) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Vui lòng nhập lý do từ chối hồ sơ",
                    Collections.singletonList(new FieldErrorDetail("rejectionReason", "REQUIRED", "Lý do từ chối không được để trống"))
            );
        }

        OwnerApplication app = ownerApplicationRepository.findById(applicationId.trim())
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "APPLICATION_NOT_FOUND",
                        "Không tìm thấy hồ sơ đăng ký Chủ sân"
                ));

        if (!"PENDING".equalsIgnoreCase(app.getStatus())) {
            throw new AppException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "INVALID_APPLICATION_STATUS",
                    "Chỉ có thể từ chối hồ sơ đang ở trạng thái chờ duyệt (PENDING)"
            );
        }

        Instant now = Instant.now();
        app.setStatus("REJECTED");
        app.setReviewedBy(admin.getId());
        app.setReviewedAt(now);
        app.setRejectionReason(reason);
        app.setUpdatedAt(now);
        OwnerApplication savedApp = ownerApplicationRepository.save(app);

        User applicant = userRepository.findById(app.getUserId()).orElse(null);
        if (applicant != null) {
            applicant.setOwnerStatus("REJECTED");
            applicant.setUpdatedAt(now);
            applicant = userRepository.save(applicant);

            notificationService.createNotification(
                    applicant.getId(),
                    "OWNER",
                    "Hồ sơ đăng ký Chủ sân bị từ chối",
                    "Hồ sơ đăng ký Chủ sân \"" + savedApp.getBusinessName() + "\" chưa được phê duyệt. Lý do: " + reason,
                    "OWNER_APPLICATION",
                    savedApp.getId()
            );
        }

        return toDto(savedApp, applicant, admin);
    }

    private boolean matchesKeyword(OwnerApplication app, User applicant, String keyword) {
        if (app.getBusinessName() != null && app.getBusinessName().toLowerCase(Locale.ROOT).contains(keyword)) {
            return true;
        }
        if (app.getContactPhone() != null && app.getContactPhone().toLowerCase(Locale.ROOT).contains(keyword)) {
            return true;
        }
        if (applicant != null) {
            if (applicant.getFullName() != null && applicant.getFullName().toLowerCase(Locale.ROOT).contains(keyword)) {
                return true;
            }
            if (applicant.getEmail() != null && applicant.getEmail().toLowerCase(Locale.ROOT).contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private OwnerApplicationDto toDto(OwnerApplication app, User applicant, User reviewer) {
        return OwnerApplicationDto.builder()
                .id(app.getId())
                .mongoId(app.getId())
                .userId(app.getUserId())
                .user(toUserSummary(applicant))
                .businessName(app.getBusinessName())
                .businessAddress(app.getBusinessAddress())
                .contactPhone(app.getContactPhone())
                .documents(app.getDocuments() != null ? app.getDocuments() : Collections.emptyList())
                .status(app.getStatus())
                .reviewedBy(app.getReviewedBy())
                .reviewer(toUserSummary(reviewer))
                .reviewedAt(app.getReviewedAt())
                .rejectionReason(app.getRejectionReason())
                .createdAt(app.getCreatedAt())
                .updatedAt(app.getUpdatedAt())
                .build();
    }

    private CustomerSummary toUserSummary(User user) {
        if (user == null) {
            return null;
        }
        return CustomerSummary.builder()
                .id(user.getId())
                .mongoId(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .avatar(user.getAvatar())
                .build();
    }
}

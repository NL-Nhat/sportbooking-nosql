package com.example.backend.services;

import com.example.backend.dtos.response.ApiErrorResponse.FieldErrorDetail;
import com.example.backend.dtos.upload.FileUploadResponse;
import com.example.backend.dtos.user.AuthSessionDto;
import com.example.backend.dtos.user.UpdateProfileRequest;
import com.example.backend.dtos.user.UserProfileDto;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.AuthSession;
import com.example.backend.models.User;
import com.example.backend.models.embedded.Address;
import com.example.backend.repositories.AuthSessionRepository;
import com.example.backend.repositories.UserRepository;
import com.example.backend.security.AuthHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class UserService {

    private static final Pattern PHONE_PATTERN = Pattern.compile("^(0|\\+84)[0-9]{9,10}$");

    private final UserRepository userRepository;
    private final AuthSessionRepository authSessionRepository;
    private final FileUploadService fileUploadService;
    private final AuthHelper authHelper;

    public UserProfileDto getCurrentProfile(String authorizationHeader) {
        User user = authHelper.authenticateUser(authorizationHeader);
        return UserProfileDto.fromEntity(user);
    }

    public UserProfileDto updateCurrentProfile(String authorizationHeader, UpdateProfileRequest request) {
        User user = authHelper.authenticateUser(authorizationHeader);

        if (request == null) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu cập nhật hồ sơ không được để trống");
        }

        List<FieldErrorDetail> errors = new ArrayList<>();

        if (request.getFullName() != null) {
            String fullName = request.getFullName().trim().replaceAll("\\s+", " ");
            if (fullName.isEmpty()) {
                errors.add(new FieldErrorDetail("fullName", "REQUIRED", "Họ và tên không được để trống"));
            } else if (fullName.length() < 2 || fullName.length() > 100) {
                errors.add(new FieldErrorDetail("fullName", "INVALID_LENGTH", "Họ và tên phải từ 2 đến 100 ký tự"));
            } else {
                user.setFullName(fullName);
            }
        }

        if (request.getPhone() != null) {
            String phone = request.getPhone().trim().replaceAll("[\\s.-]", "");
            if (!phone.isEmpty()) {
                if (!PHONE_PATTERN.matcher(phone).matches()) {
                    errors.add(new FieldErrorDetail("phone", "INVALID_FORMAT", "Số điện thoại không đúng định dạng"));
                } else if (!phone.equals(user.getPhone()) && userRepository.existsByPhoneAndIdNot(phone, user.getId())) {
                    throw new AppException(
                            HttpStatus.CONFLICT,
                            "PHONE_ALREADY_EXISTS",
                            "Số điện thoại này đã được đăng ký bởi tài khoản khác",
                            Collections.singletonList(new FieldErrorDetail("phone", "ALREADY_EXISTS", "Số điện thoại này đã được sử dụng"))
                    );
                } else {
                    user.setPhone(phone);
                }
            }
        }

        if (request.getAvatar() != null) {
            String trimmedAvatar = request.getAvatar().trim();
            if (trimmedAvatar.isEmpty()) {
                user.setAvatar(null);
            } else if (trimmedAvatar.startsWith("/uploads/") || trimmedAvatar.startsWith("http://") || trimmedAvatar.startsWith("https://")) {
                user.setAvatar(trimmedAvatar);
            } else {
                errors.add(new FieldErrorDetail("avatar", "INVALID_FORMAT", "Đường dẫn ảnh đại diện không hợp lệ"));
            }
        }

        if (request.getAddress() != null) {
            Address raw = request.getAddress();
            Address existing = user.getAddress();
            String province = raw.getProvince() != null && !raw.getProvince().trim().isEmpty()
                    ? raw.getProvince().trim()
                    : (existing != null && existing.getProvince() != null ? existing.getProvince() : "Đà Nẵng");
            String district = raw.getDistrict() != null ? raw.getDistrict().trim()
                    : (existing != null ? existing.getDistrict() : null);
            String ward = raw.getWard() != null ? raw.getWard().trim()
                    : (existing != null ? existing.getWard() : null);
            String detail = raw.getDetail() != null ? raw.getDetail().trim()
                    : (existing != null ? existing.getDetail() : null);

            user.setAddress(Address.builder()
                    .province(province)
                    .district(district)
                    .ward(ward)
                    .detail(detail)
                    .build());
        }

        if (!errors.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu hồ sơ không hợp lệ", errors);
        }

        user.setUpdatedAt(Instant.now());
        User saved = userRepository.save(user);
        return UserProfileDto.fromEntity(saved);
    }

    public UserProfileDto uploadAvatar(String authorizationHeader, MultipartFile file) {
        User user = authHelper.authenticateUser(authorizationHeader);
        FileUploadResponse uploaded = fileUploadService.storeImage(file);
        user.setAvatar(uploaded.getDbPath());
        user.setUpdatedAt(Instant.now());
        User saved = userRepository.save(user);
        return UserProfileDto.fromEntity(saved);
    }

    public UserProfileDto updateAvatarUrl(String authorizationHeader, String avatarUrl) {
        User user = authHelper.authenticateUser(authorizationHeader);
        String trimmed = avatarUrl != null ? avatarUrl.trim() : "";
        if (trimmed.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Đường dẫn ảnh đại diện không được để trống");
        }
        if (!trimmed.startsWith("/uploads/") && !trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_AVATAR_URL", "Đường dẫn ảnh đại diện phải bắt đầu bằng /uploads/ hoặc http(s)://");
        }
        user.setAvatar(trimmed);
        user.setUpdatedAt(Instant.now());
        User saved = userRepository.save(user);
        return UserProfileDto.fromEntity(saved);
    }

    public UserProfileDto removeAvatar(String authorizationHeader) {
        User user = authHelper.authenticateUser(authorizationHeader);
        user.setAvatar(null);
        user.setUpdatedAt(Instant.now());
        User saved = userRepository.save(user);
        return UserProfileDto.fromEntity(saved);
    }

    public List<AuthSessionDto> getMySessions(String authorizationHeader) {
        User user = authHelper.authenticateUser(authorizationHeader);
        String currentSid = authHelper.extractSessionId(authorizationHeader);
        Instant now = Instant.now();

        List<AuthSession> sessions = authSessionRepository.findByUserIdOrderByLastUsedAtDesc(user.getId());
        List<AuthSessionDto> result = new ArrayList<>();
        for (AuthSession session : sessions) {
            if (session.getRevokedAt() != null) {
                continue;
            }
            if (session.getExpiresAt() != null && session.getExpiresAt().isBefore(now)) {
                continue;
            }
            String device = session.getDeviceName();
            if (device == null || device.isBlank()) {
                device = inferDeviceName(session.getUserAgent());
            }
            boolean isCurrent = currentSid != null && currentSid.equals(session.getSessionId());
            result.add(AuthSessionDto.builder()
                    .id(session.getId())
                    .mongoId(session.getId())
                    .sessionId(session.getSessionId())
                    .deviceName(device)
                    .userAgent(session.getUserAgent())
                    .ipAddress(session.getIpAddress())
                    .lastUsedAt(session.getLastUsedAt())
                    .expiresAt(session.getExpiresAt())
                    .createdAt(session.getCreatedAt())
                    .isCurrent(isCurrent)
                    .build());
        }
        return result;
    }

    public void revokeMySession(String authorizationHeader, String sessionId) {
        User user = authHelper.authenticateUser(authorizationHeader);
        if (sessionId == null || sessionId.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_SESSION_ID", "Mã phiên đăng nhập không hợp lệ");
        }

        AuthSession session = authSessionRepository.findBySessionId(sessionId.trim())
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "SESSION_NOT_FOUND",
                        "Không tìm thấy phiên đăng nhập"
                ));

        if (!user.getId().equals(session.getUserId())) {
            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "SESSION_NOT_FOUND",
                    "Không tìm thấy phiên đăng nhập thuộc tài khoản của bạn"
            );
        }

        if (session.getRevokedAt() == null) {
            session.setRevokedAt(Instant.now());
            authSessionRepository.save(session);
        }
    }

    private String inferDeviceName(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return "Trình duyệt Web";
        }
        String ua = userAgent.toLowerCase();
        String browser = ua.contains("edg") ? "Microsoft Edge"
                : ua.contains("chrome") ? "Google Chrome"
                : ua.contains("firefox") ? "Firefox"
                : ua.contains("safari") ? "Safari"
                : "Trình duyệt";
        String os = ua.contains("windows") ? "Windows"
                : ua.contains("iphone") ? "iPhone"
                : ua.contains("android") ? "Android"
                : ua.contains("mac") ? "macOS"
                : ua.contains("linux") ? "Linux"
                : "Thiết bị";
        return browser + " trên " + os;
    }
}

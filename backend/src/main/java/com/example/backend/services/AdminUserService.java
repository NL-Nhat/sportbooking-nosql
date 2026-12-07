package com.example.backend.services;

import com.example.backend.dtos.admin.AdminUserDto;
import com.example.backend.dtos.admin.UpdateUserStatusRequest;
import com.example.backend.dtos.response.ApiErrorResponse.FieldErrorDetail;
import com.example.backend.dtos.response.PageMeta;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.AuthSession;
import com.example.backend.models.User;
import com.example.backend.repositories.AuthSessionRepository;
import com.example.backend.repositories.UserRepository;
import com.example.backend.security.AuthHelper;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminUserService {

    private static final Set<String> VALID_STATUSES = Set.of("ACTIVE", "INACTIVE", "BANNED");

    private final UserRepository userRepository;
    private final AuthSessionRepository authSessionRepository;
    private final NotificationService notificationService;
    private final AuthHelper authHelper;

    @Data
    @AllArgsConstructor
    public static class PagedAdminUsers {
        private List<AdminUserDto> items;
        private PageMeta meta;
    }

    public PagedAdminUsers getUsers(
            String authorizationHeader,
            String keyword,
            String role,
            String status,
            int page,
            int size
    ) {
        authHelper.authenticateAdmin(authorizationHeader);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        List<User> users = userRepository.findAllByOrderByCreatedAtDesc();

        String normalizedRole = role != null ? role.trim().toUpperCase(Locale.ROOT) : "";
        if (!normalizedRole.isEmpty() && !"ALL".equals(normalizedRole)) {
            users = users.stream()
                    .filter(u -> u.getRoles() != null && u.getRoles().contains(normalizedRole))
                    .collect(Collectors.toList());
        }

        String normalizedStatus = status != null ? status.trim().toUpperCase(Locale.ROOT) : "";
        if (!normalizedStatus.isEmpty() && !"ALL".equals(normalizedStatus)) {
            users = users.stream()
                    .filter(u -> normalizedStatus.equalsIgnoreCase(u.getStatus()))
                    .collect(Collectors.toList());
        }

        String normalizedKeyword = keyword != null ? keyword.trim().toLowerCase(Locale.ROOT) : "";
        if (!normalizedKeyword.isEmpty()) {
            users = users.stream()
                    .filter(u -> matchesKeyword(u, normalizedKeyword))
                    .collect(Collectors.toList());
        }

        long total = users.size();
        int fromIndex = Math.min(safePage * safeSize, users.size());
        int toIndex = Math.min(fromIndex + safeSize, users.size());

        List<AdminUserDto> items = fromIndex >= toIndex
                ? Collections.emptyList()
                : users.subList(fromIndex, toIndex).stream()
                        .map(u -> AdminUserDto.fromEntity(u, null))
                        .collect(Collectors.toList());

        return new PagedAdminUsers(items, PageMeta.of(safePage, safeSize, total));
    }

    public AdminUserDto getUserDetail(String authorizationHeader, String userId) {
        authHelper.authenticateAdmin(authorizationHeader);
        User target = findUserOrThrow(userId);
        Instant now = Instant.now();
        long activeSessions = authSessionRepository.findByUserIdAndRevokedAtIsNull(target.getId())
                .stream()
                .filter(s -> s.getExpiresAt() == null || s.getExpiresAt().isAfter(now))
                .count();
        return AdminUserDto.fromEntity(target, activeSessions);
    }

    public AdminUserDto updateUserStatus(
            String authorizationHeader,
            String userId,
            UpdateUserStatusRequest request
    ) {
        User admin = authHelper.authenticateAdmin(authorizationHeader);
        User target = findUserOrThrow(userId);

        String targetStatus = request != null && request.getStatus() != null
                ? request.getStatus().trim().toUpperCase(Locale.ROOT)
                : "";

        if (!VALID_STATUSES.contains(targetStatus)) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_STATUS",
                    "Trạng thái tài khoản phải là ACTIVE, INACTIVE hoặc BANNED",
                    Collections.singletonList(new FieldErrorDetail("status", "INVALID_VALUE", "Trạng thái không hợp lệ"))
            );
        }

        boolean isLocking = "BANNED".equals(targetStatus) || "INACTIVE".equals(targetStatus);
        if (isLocking && admin.getId().equals(target.getId())) {
            throw new AppException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "CANNOT_LOCK_SELF",
                    "Quản trị viên không thể tự khóa tài khoản của chính mình"
            );
        }

        if (isLocking && target.getRoles() != null && target.getRoles().contains("ADMIN")) {
            long activeAdminCount = userRepository.findByRolesContaining("ADMIN")
                    .stream()
                    .filter(u -> "ACTIVE".equalsIgnoreCase(u.getStatus()))
                    .count();
            if (activeAdminCount <= 1) {
                throw new AppException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "CANNOT_LOCK_LAST_ADMIN",
                        "Không thể khóa tài khoản Quản trị viên hoạt động cuối cùng trên hệ thống"
                );
            }
        }

        Instant now = Instant.now();
        target.setStatus(targetStatus);
        target.setUpdatedAt(now);
        User saved = userRepository.save(target);

        // Khi khóa (BANNED) hoặc vô hiệu hóa (INACTIVE), tự động thu hồi toàn bộ phiên đăng nhập
        if (isLocking) {
            revokeAllUserSessions(saved.getId(), now);
            String reason = request.getReason() != null ? request.getReason().trim() : "";
            String msg = reason.isEmpty()
                    ? "Tài khoản của bạn đã được chuyển sang trạng thái " + targetStatus + " bởi Quản trị viên."
                    : "Tài khoản của bạn đã được chuyển sang trạng thái " + targetStatus + ". Lý do: " + reason;
            notificationService.createNotification(
                    saved.getId(),
                    "SYSTEM",
                    "Cập nhật trạng thái tài khoản",
                    msg,
                    "USER",
                    saved.getId()
            );
        } else {
            notificationService.createNotification(
                    saved.getId(),
                    "SYSTEM",
                    "Tài khoản đã được mở khóa",
                    "Tài khoản của bạn đã được kích hoạt lại trạng thái ACTIVE và có thể tiếp tục sử dụng SportBooking.",
                    "USER",
                    saved.getId()
            );
        }

        long activeSessions = isLocking ? 0L : authSessionRepository.findByUserIdAndRevokedAtIsNull(saved.getId()).size();
        return AdminUserDto.fromEntity(saved, activeSessions);
    }

    public int forceLogoutUser(String authorizationHeader, String userId) {
        authHelper.authenticateAdmin(authorizationHeader);
        User target = findUserOrThrow(userId);
        return revokeAllUserSessions(target.getId(), Instant.now());
    }

    private int revokeAllUserSessions(String userId, Instant now) {
        List<AuthSession> activeSessions = authSessionRepository.findByUserIdAndRevokedAtIsNull(userId);
        if (activeSessions.isEmpty()) {
            return 0;
        }
        for (AuthSession s : activeSessions) {
            s.setRevokedAt(now);
        }
        authSessionRepository.saveAll(activeSessions);
        return activeSessions.size();
    }

    private User findUserOrThrow(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_USER_ID", "Mã người dùng không hợp lệ");
        }
        return userRepository.findById(userId.trim())
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "USER_NOT_FOUND",
                        "Không tìm thấy người dùng"
                ));
    }

    private boolean matchesKeyword(User user, String keyword) {
        if (user.getFullName() != null && user.getFullName().toLowerCase(Locale.ROOT).contains(keyword)) {
            return true;
        }
        if (user.getEmail() != null && user.getEmail().toLowerCase(Locale.ROOT).contains(keyword)) {
            return true;
        }
        if (user.getPhone() != null && user.getPhone().toLowerCase(Locale.ROOT).contains(keyword)) {
            return true;
        }
        return false;
    }
}

package com.example.backend.security;

import com.example.backend.exceptions.AppException;
import com.example.backend.models.User;
import com.example.backend.repositories.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

@Component
@RequiredArgsConstructor
public class AuthHelper {

    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;

    public String extractAccessToken(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "UNAUTHORIZED",
                    "Vui lòng đăng nhập để tiếp tục"
            );
        }
        return authorizationHeader.substring(7).trim();
    }

    public String extractSessionId(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            return null;
        }
        return jwtUtil.extractSessionId(authorizationHeader.substring(7).trim());
    }

    public User authenticateUser(String authorizationHeader) {
        String accessToken = extractAccessToken(authorizationHeader);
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

        return user;
    }

    public User authenticateAdmin(String authorizationHeader) {
        User user = authenticateUser(authorizationHeader);
        List<String> roles = user.getRoles() != null ? user.getRoles() : Collections.emptyList();
        if (!roles.contains("ADMIN")) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN_ADMIN_ONLY",
                    "Bạn không có quyền Quản trị viên (ADMIN) để truy cập tài nguyên này"
            );
        }
        return user;
    }

    public User authenticateCustomer(String authorizationHeader) {
        User user = authenticateUser(authorizationHeader);
        List<String> roles = user.getRoles() != null ? user.getRoles() : Collections.emptyList();
        if (!roles.contains("CUSTOMER") && !roles.contains("OWNER")) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN_CUSTOMER_ONLY",
                    "Chức năng này chỉ dành cho tài khoản khách hàng"
            );
        }
        return user;
    }
}

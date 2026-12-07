package com.example.backend.services;

import com.example.backend.dtos.auth.AuthUserDto;
import com.example.backend.dtos.auth.ChangePasswordRequest;
import com.example.backend.dtos.auth.ForgotPasswordRequest;
import com.example.backend.dtos.auth.LoginRequest;
import com.example.backend.dtos.auth.LoginResponse;
import com.example.backend.dtos.auth.RefreshTokenResponse;
import com.example.backend.dtos.auth.RegisterRequest;
import com.example.backend.dtos.auth.RegisterResponse;
import com.example.backend.dtos.auth.ResetPasswordRequest;
import com.example.backend.dtos.response.ApiErrorResponse.FieldErrorDetail;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.AuthSession;
import com.example.backend.models.PasswordResetToken;
import com.example.backend.models.User;
import com.example.backend.repositories.AuthSessionRepository;
import com.example.backend.repositories.PasswordResetTokenRepository;
import com.example.backend.repositories.UserRepository;
import com.example.backend.security.AuthHelper;
import com.example.backend.security.JwtUtil;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("^(0|\\+84)[0-9]{9,10}$");

    private final UserRepository userRepository;
    private final AuthSessionRepository authSessionRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final AuthHelper authHelper;

    @Getter
    @RequiredArgsConstructor
    public static class LoginResult {
        private final LoginResponse response;
        private final String rawRefreshToken;
    }

    @Getter
    @RequiredArgsConstructor
    public static class RefreshResult {
        private final RefreshTokenResponse response;
        private final String rawRefreshToken;
    }

    public RegisterResponse register(RegisterRequest request) {
        if (request == null) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu đăng ký không được để trống");
        }

        String fullName = request.getFullName() != null ? request.getFullName().trim().replaceAll("\\s+", " ") : "";
        String email = request.getEmail() != null ? request.getEmail().trim().toLowerCase(Locale.ROOT) : "";
        String phone = request.getPhone() != null ? request.getPhone().trim().replaceAll("[\\s.-]", "") : "";
        String password = request.getPassword() != null ? request.getPassword() : "";

        List<FieldErrorDetail> errors = new ArrayList<>();

        if (fullName.isEmpty()) {
            errors.add(new FieldErrorDetail("fullName", "REQUIRED", "Họ và tên không được để trống"));
        } else if (fullName.length() < 2 || fullName.length() > 100) {
            errors.add(new FieldErrorDetail("fullName", "INVALID_LENGTH", "Họ và tên phải từ 2 đến 100 ký tự"));
        }

        if (email.isEmpty()) {
            errors.add(new FieldErrorDetail("email", "REQUIRED", "Email không được để trống"));
        } else if (!EMAIL_PATTERN.matcher(email).matches()) {
            errors.add(new FieldErrorDetail("email", "INVALID_FORMAT", "Địa chỉ email không đúng định dạng"));
        }

        if (phone.isEmpty()) {
            errors.add(new FieldErrorDetail("phone", "REQUIRED", "Số điện thoại không được để trống"));
        } else if (!PHONE_PATTERN.matcher(phone).matches()) {
            errors.add(new FieldErrorDetail("phone", "INVALID_FORMAT", "Số điện thoại không đúng định dạng"));
        }

        if (password.isEmpty()) {
            errors.add(new FieldErrorDetail("password", "REQUIRED", "Mật khẩu không được để trống"));
        } else if (password.length() < 6 || password.length() > 72) {
            errors.add(new FieldErrorDetail("password", "INVALID_LENGTH", "Mật khẩu phải có từ 6 đến 72 ký tự"));
        }

        if (!errors.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu không hợp lệ", errors);
        }

        if (userRepository.existsByEmail(email)) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "EMAIL_ALREADY_EXISTS",
                    "Email này đã được đăng ký sử dụng",
                    Collections.singletonList(new FieldErrorDetail("email", "ALREADY_EXISTS", "Email này đã được đăng ký sử dụng"))
            );
        }

        if (userRepository.existsByPhone(phone)) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "PHONE_ALREADY_EXISTS",
                    "Số điện thoại này đã được đăng ký sử dụng",
                    Collections.singletonList(new FieldErrorDetail("phone", "ALREADY_EXISTS", "Số điện thoại này đã được đăng ký sử dụng"))
            );
        }

        Instant now = Instant.now();
        User newUser = User.builder()
                .fullName(fullName)
                .email(email)
                .phone(phone)
                .password(passwordEncoder.encode(password))
                .roles(List.of("CUSTOMER"))
                .ownerStatus("NOT_REGISTERED")
                .status("ACTIVE")
                .isEmailVerified(false)
                .createdAt(now)
                .updatedAt(now)
                .build();

        User savedUser = userRepository.save(newUser);

        return RegisterResponse.builder()
                .userId(savedUser.getId())
                .fullName(savedUser.getFullName())
                .email(savedUser.getEmail())
                .roles(savedUser.getRoles())
                .ownerStatus(savedUser.getOwnerStatus())
                .isEmailVerified(Boolean.TRUE.equals(savedUser.getIsEmailVerified()))
                .build();
    }

    public LoginResult login(LoginRequest request, String clientIp, String userAgent) {
        if (request == null) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Thông tin đăng nhập không được để trống");
        }

        String email = request.getEmail() != null ? request.getEmail().trim().toLowerCase(Locale.ROOT) : "";
        String password = request.getPassword() != null ? request.getPassword() : "";

        List<FieldErrorDetail> errors = new ArrayList<>();
        if (email.isEmpty()) {
            errors.add(new FieldErrorDetail("email", "REQUIRED", "Email không được để trống"));
        } else if (!EMAIL_PATTERN.matcher(email).matches()) {
            errors.add(new FieldErrorDetail("email", "INVALID_FORMAT", "Địa chỉ email không đúng định dạng"));
        }

        if (password.isEmpty()) {
            errors.add(new FieldErrorDetail("password", "REQUIRED", "Mật khẩu không được để trống"));
        }

        if (!errors.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu đăng nhập không hợp lệ", errors);
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new AppException(
                        HttpStatus.UNAUTHORIZED,
                        "INVALID_CREDENTIALS",
                        "Email hoặc mật khẩu không chính xác"
                ));

        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_CREDENTIALS",
                    "Email hoặc mật khẩu không chính xác"
            );
        }

        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_NOT_ACTIVE",
                    "Tài khoản của bạn đã bị khóa hoặc chưa được kích hoạt"
            );
        }

        Instant now = Instant.now();
        String sessionId = "sess_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String familyId = "fam_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String rawRefreshToken = jwtUtil.generateOpaqueRefreshToken();

        AuthSession session = AuthSession.builder()
                .userId(user.getId())
                .sessionId(sessionId)
                .familyId(familyId)
                .refreshTokenHash(jwtUtil.sha256Hex(rawRefreshToken))
                .userAgent(userAgent != null ? userAgent : "Unknown")
                .ipAddress(clientIp != null ? clientIp : "127.0.0.1")
                .expiresAt(now.plusSeconds(jwtUtil.getRefreshTokenExpirationSeconds()))
                .lastUsedAt(now)
                .createdAt(now)
                .build();

        authSessionRepository.save(session);

        LoginResponse loginResponse = LoginResponse.builder()
                .accessToken(jwtUtil.generateAccessToken(user, sessionId))
                .tokenType("Bearer")
                .expiresIn(jwtUtil.getAccessTokenExpirationSeconds())
                .user(AuthUserDto.fromEntity(user))
                .build();

        return new LoginResult(loginResponse, rawRefreshToken);
    }

    public RefreshResult refreshAccessToken(String rawRefreshToken, String clientIp, String userAgent) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "MISSING_REFRESH_TOKEN",
                    "Phiên đăng nhập không tồn tại hoặc đã hết hạn"
            );
        }

        String tokenHash = jwtUtil.sha256Hex(rawRefreshToken);
        Instant now = Instant.now();

        Optional<AuthSession> sessionOpt = authSessionRepository.findByRefreshTokenHash(tokenHash);
        if (sessionOpt.isEmpty()) {
            authSessionRepository.findByPreviousTokenHash(tokenHash)
                    .ifPresent(reused -> revokeFamily(reused.getFamilyId(), now));
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_REFRESH_TOKEN",
                    "Refresh token không hợp lệ hoặc đã bị thu hồi"
            );
        }

        AuthSession session = sessionOpt.get();
        if (session.getRevokedAt() != null || (session.getExpiresAt() != null && session.getExpiresAt().isBefore(now))) {
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "SESSION_EXPIRED",
                    "Refresh token đã hết hạn. Vui lòng đăng nhập lại"
            );
        }

        User user = userRepository.findById(session.getUserId())
                .orElseThrow(() -> new AppException(
                        HttpStatus.UNAUTHORIZED,
                        "USER_NOT_FOUND",
                        "Không tìm thấy người dùng"
                ));

        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            session.setRevokedAt(now);
            authSessionRepository.save(session);
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_NOT_ACTIVE",
                    "Tài khoản không ở trạng thái hoạt động"
            );
        }

        String newRawRefreshToken = jwtUtil.generateOpaqueRefreshToken();
        session.setPreviousTokenHash(tokenHash);
        session.setRefreshTokenHash(jwtUtil.sha256Hex(newRawRefreshToken));
        session.setLastUsedAt(now);
        if (clientIp != null && !clientIp.isBlank()) {
            session.setIpAddress(clientIp);
        }
        if (userAgent != null && !userAgent.isBlank()) {
            session.setUserAgent(userAgent);
        }
        authSessionRepository.save(session);

        RefreshTokenResponse response = RefreshTokenResponse.builder()
                .accessToken(jwtUtil.generateAccessToken(user, session.getSessionId()))
                .tokenType("Bearer")
                .expiresIn(jwtUtil.getAccessTokenExpirationSeconds())
                .build();

        return new RefreshResult(response, newRawRefreshToken);
    }

    public void logout(String authorizationHeader, String rawRefreshToken) {
        Instant now = Instant.now();

        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            String tokenHash = jwtUtil.sha256Hex(rawRefreshToken);
            authSessionRepository.findByRefreshTokenHash(tokenHash).ifPresent(session -> {
                if (session.getRevokedAt() == null) {
                    session.setRevokedAt(now);
                    authSessionRepository.save(session);
                }
            });
        }

        if (authorizationHeader != null && authorizationHeader.startsWith("Bearer ")) {
            String accessToken = authorizationHeader.substring(7).trim();
            String sessionId = jwtUtil.extractSessionId(accessToken);
            if (sessionId != null) {
                authSessionRepository.findBySessionId(sessionId).ifPresent(session -> {
                    if (session.getRevokedAt() == null) {
                        session.setRevokedAt(now);
                        authSessionRepository.save(session);
                    }
                });
            }
        }
    }

    public void changePassword(String authorizationHeader, ChangePasswordRequest request) {
        User user = authHelper.authenticateUser(authorizationHeader);
        String currentSid = authHelper.extractSessionId(authorizationHeader);

        if (request == null) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu đổi mật khẩu không được để trống");
        }

        String currentPassword = request.getCurrentPassword() != null ? request.getCurrentPassword() : "";
        String newPassword = request.getNewPassword() != null ? request.getNewPassword() : "";

        List<FieldErrorDetail> errors = new ArrayList<>();
        if (currentPassword.isEmpty()) {
            errors.add(new FieldErrorDetail("currentPassword", "REQUIRED", "Mật khẩu hiện tại không được để trống"));
        }
        if (newPassword.isEmpty()) {
            errors.add(new FieldErrorDetail("newPassword", "REQUIRED", "Mật khẩu mới không được để trống"));
        } else if (newPassword.length() < 6 || newPassword.length() > 72) {
            errors.add(new FieldErrorDetail("newPassword", "INVALID_LENGTH", "Mật khẩu mới phải có từ 6 đến 72 ký tự"));
        }
        if (!errors.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu đổi mật khẩu không hợp lệ", errors);
        }

        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_CURRENT_PASSWORD",
                    "Mật khẩu hiện tại không chính xác",
                    Collections.singletonList(new FieldErrorDetail("currentPassword", "INVALID", "Mật khẩu hiện tại không chính xác"))
            );
        }

        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "PASSWORD_UNCHANGED",
                    "Mật khẩu mới không được trùng với mật khẩu hiện tại",
                    Collections.singletonList(new FieldErrorDetail("newPassword", "SAME_AS_OLD", "Mật khẩu mới phải khác mật khẩu hiện tại"))
            );
        }

        Instant now = Instant.now();
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setUpdatedAt(now);
        userRepository.save(user);

        // Thu hồi các phiên đăng nhập cũ trong auth_sessions (giữ lại phiên hiện tại nếu có)
        List<AuthSession> activeSessions = authSessionRepository.findByUserIdAndRevokedAtIsNull(user.getId());
        List<AuthSession> toRevoke = new ArrayList<>();
        for (AuthSession s : activeSessions) {
            if (currentSid == null || !currentSid.equals(s.getSessionId())) {
                s.setRevokedAt(now);
                toRevoke.add(s);
            }
        }
        if (!toRevoke.isEmpty()) {
            authSessionRepository.saveAll(toRevoke);
        }
    }

    public int logoutAll(String authorizationHeader, boolean keepCurrentSession) {
        User user = authHelper.authenticateUser(authorizationHeader);
        String currentSid = keepCurrentSession ? authHelper.extractSessionId(authorizationHeader) : null;
        Instant now = Instant.now();

        List<AuthSession> activeSessions = authSessionRepository.findByUserIdAndRevokedAtIsNull(user.getId());
        List<AuthSession> toRevoke = new ArrayList<>();
        for (AuthSession s : activeSessions) {
            if (currentSid == null || !currentSid.equals(s.getSessionId())) {
                s.setRevokedAt(now);
                toRevoke.add(s);
            }
        }
        if (!toRevoke.isEmpty()) {
            authSessionRepository.saveAll(toRevoke);
        }
        return toRevoke.size();
    }

    public String requestPasswordReset(ForgotPasswordRequest request) {
        if (request == null || request.getEmail() == null || request.getEmail().trim().isEmpty()) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Email không được để trống",
                    Collections.singletonList(new FieldErrorDetail("email", "REQUIRED", "Vui lòng nhập địa chỉ email"))
            );
        }

        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Địa chỉ email không đúng định dạng",
                    Collections.singletonList(new FieldErrorDetail("email", "INVALID_FORMAT", "Địa chỉ email không đúng định dạng"))
            );
        }

        Optional<User> userOpt = userRepository.findByEmail(email);
        if (userOpt.isEmpty()) {
            // Không tiết lộ email có tồn tại hay không (chống enumeration)
            return null;
        }

        User user = userOpt.get();
        Instant now = Instant.now();

        // Vô hiệu hóa các reset token cũ chưa dùng của user này
        List<PasswordResetToken> oldTokens = passwordResetTokenRepository.findByUserIdAndUsedAtIsNull(user.getId());
        if (!oldTokens.isEmpty()) {
            for (PasswordResetToken t : oldTokens) {
                t.setUsedAt(now);
            }
            passwordResetTokenRepository.saveAll(oldTokens);
        }

        String rawToken = jwtUtil.generateOpaqueRefreshToken().substring(0, 32);
        PasswordResetToken resetToken = PasswordResetToken.builder()
                .userId(user.getId())
                .tokenHash(jwtUtil.sha256Hex(rawToken))
                .expiresAt(now.plusSeconds(900)) // 15 phút
                .createdAt(now)
                .build();
        passwordResetTokenRepository.save(resetToken);
        return rawToken;
    }

    public void resetPassword(ResetPasswordRequest request) {
        if (request == null) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu đặt lại mật khẩu không được để trống");
        }

        String rawToken = request.getToken() != null ? request.getToken().trim() : "";
        String newPassword = request.getNewPassword() != null ? request.getNewPassword() : "";

        List<FieldErrorDetail> errors = new ArrayList<>();
        if (rawToken.isEmpty()) {
            errors.add(new FieldErrorDetail("token", "REQUIRED", "Mã khôi phục mật khẩu không được để trống"));
        }
        if (newPassword.isEmpty()) {
            errors.add(new FieldErrorDetail("newPassword", "REQUIRED", "Mật khẩu mới không được để trống"));
        } else if (newPassword.length() < 6 || newPassword.length() > 72) {
            errors.add(new FieldErrorDetail("newPassword", "INVALID_LENGTH", "Mật khẩu mới phải có từ 6 đến 72 ký tự"));
        }
        if (!errors.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu đặt lại mật khẩu không hợp lệ", errors);
        }

        String tokenHash = jwtUtil.sha256Hex(rawToken);
        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new AppException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_RESET_TOKEN",
                        "Mã đặt lại mật khẩu không hợp lệ hoặc đã hết hạn"
                ));

        Instant now = Instant.now();
        if (resetToken.getUsedAt() != null || (resetToken.getExpiresAt() != null && resetToken.getExpiresAt().isBefore(now))) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "EXPIRED_RESET_TOKEN",
                    "Mã đặt lại mật khẩu đã hết hạn hoặc đã được sử dụng"
            );
        }

        User user = userRepository.findById(resetToken.getUserId())
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "USER_NOT_FOUND",
                        "Không tìm thấy tài khoản người dùng"
                ));

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setUpdatedAt(now);
        userRepository.save(user);

        resetToken.setUsedAt(now);
        passwordResetTokenRepository.save(resetToken);

        // Thu hồi toàn bộ phiên đăng nhập đang hoạt động của user
        List<AuthSession> activeSessions = authSessionRepository.findByUserIdAndRevokedAtIsNull(user.getId());
        if (!activeSessions.isEmpty()) {
            for (AuthSession s : activeSessions) {
                s.setRevokedAt(now);
            }
            authSessionRepository.saveAll(activeSessions);
        }
    }

    private void revokeFamily(String familyId, Instant now) {
        if (familyId == null || familyId.isBlank()) {
            return;
        }
        List<AuthSession> sessions = authSessionRepository.findByFamilyId(familyId);
        for (AuthSession s : sessions) {
            if (s.getRevokedAt() == null) {
                s.setRevokedAt(now);
            }
        }
        if (!sessions.isEmpty()) {
            authSessionRepository.saveAll(sessions);
        }
    }
}

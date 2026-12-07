package com.example.backend.controllers;

import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.dtos.user.AuthSessionDto;
import com.example.backend.dtos.user.UpdateProfileRequest;
import com.example.backend.dtos.user.UserProfileDto;
import com.example.backend.services.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
@Tag(name = "12. User Profile & Sessions", description = "Các API quản lý hồ sơ cá nhân, ảnh đại diện và phiên đăng nhập")
public class UserController {

    private final UserService userService;

    @GetMapping("/me")
    @Operation(summary = "Lấy thông tin hồ sơ cá nhân hiện tại")
    public ResponseEntity<ApiSuccessResponse<UserProfileDto>> getMyProfile(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader
    ) {
        UserProfileDto profile = userService.getCurrentProfile(authorizationHeader);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy thông tin hồ sơ cá nhân thành công", profile)
        );
    }

    @PatchMapping("/me")
    @Operation(summary = "Cập nhật thông tin hồ sơ cá nhân (fullName, phone, address, avatar)")
    public ResponseEntity<ApiSuccessResponse<UserProfileDto>> updateMyProfile(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestBody UpdateProfileRequest request
    ) {
        UserProfileDto updated = userService.updateCurrentProfile(authorizationHeader, request);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Cập nhật hồ sơ cá nhân thành công", updated)
        );
    }

    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Tải lên và cập nhật ảnh đại diện cá nhân (lưu file vào frontend/public/uploads/)")
    public ResponseEntity<ApiSuccessResponse<UserProfileDto>> uploadMyAvatar(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestParam("file") MultipartFile file
    ) {
        UserProfileDto updated = userService.uploadAvatar(authorizationHeader, file);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Cập nhật ảnh đại diện thành công", updated)
        );
    }

    @PatchMapping("/me/avatar")
    @Operation(summary = "Cập nhật đường dẫn ảnh đại diện đã upload")
    public ResponseEntity<ApiSuccessResponse<UserProfileDto>> updateMyAvatarUrl(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestBody Map<String, String> body
    ) {
        String avatarUrl = body != null ? body.get("avatar") : null;
        UserProfileDto updated = userService.updateAvatarUrl(authorizationHeader, avatarUrl);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Cập nhật ảnh đại diện thành công", updated)
        );
    }

    @DeleteMapping("/me/avatar")
    @Operation(summary = "Gỡ ảnh đại diện cá nhân")
    public ResponseEntity<ApiSuccessResponse<UserProfileDto>> deleteMyAvatar(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader
    ) {
        UserProfileDto updated = userService.removeAvatar(authorizationHeader);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Đã gỡ ảnh đại diện thành công", updated)
        );
    }

    @GetMapping("/me/sessions")
    @Operation(summary = "Lấy danh sách phiên đăng nhập đang hoạt động của tài khoản hiện tại")
    public ResponseEntity<ApiSuccessResponse<List<AuthSessionDto>>> getMySessions(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader
    ) {
        List<AuthSessionDto> sessions = userService.getMySessions(authorizationHeader);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy danh sách phiên đăng nhập thành công", sessions)
        );
    }

    @DeleteMapping("/me/sessions/{sessionId}")
    @Operation(summary = "Thu hồi một phiên đăng nhập cụ thể")
    public ResponseEntity<ApiSuccessResponse<Void>> revokeMySession(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("sessionId") String sessionId
    ) {
        userService.revokeMySession(authorizationHeader, sessionId);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Đã thu hồi phiên đăng nhập thành công", null)
        );
    }
}

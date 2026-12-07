package com.example.backend.controllers;

import com.example.backend.dtos.admin.AdminUserDto;
import com.example.backend.dtos.admin.UpdateUserStatusRequest;
import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.AdminUserService;
import com.example.backend.services.AdminUserService.PagedAdminUsers;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@Tag(name = "18. Admin Users Management", description = "Các API Admin quản lý người dùng và khóa/mở khóa tài khoản")
public class AdminUserController {

    private final AdminUserService adminUserService;

    @GetMapping
    @Operation(summary = "Admin lấy danh sách người dùng (tìm kiếm, lọc role/status, phân trang)")
    public ResponseEntity<ApiSuccessResponse<List<AdminUserDto>>> getUsers(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "role", required = false) String role,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size
    ) {
        PagedAdminUsers result = adminUserService.getUsers(authorizationHeader, keyword, role, status, page, size);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy danh sách người dùng thành công", result.getItems(), result.getMeta())
        );
    }

    @GetMapping("/{id}")
    @Operation(summary = "Admin xem chi tiết người dùng")
    public ResponseEntity<ApiSuccessResponse<AdminUserDto>> getUserDetail(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id
    ) {
        AdminUserDto user = adminUserService.getUserDetail(authorizationHeader, id);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy chi tiết người dùng thành công", user)
        );
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Admin khóa hoặc mở khóa tài khoản (ACTIVE / INACTIVE / BANNED), tự động thu hồi phiên khi khóa")
    public ResponseEntity<ApiSuccessResponse<AdminUserDto>> updateUserStatus(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id,
            @RequestBody UpdateUserStatusRequest request
    ) {
        AdminUserDto updated = adminUserService.updateUserStatus(authorizationHeader, id, request);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Cập nhật trạng thái tài khoản thành công", updated)
        );
    }

    @PostMapping("/{id}/force-logout")
    @Operation(summary = "Admin thu hồi toàn bộ phiên đăng nhập của người dùng")
    public ResponseEntity<ApiSuccessResponse<Map<String, Integer>>> forceLogout(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id
    ) {
        int revokedCount = adminUserService.forceLogoutUser(authorizationHeader, id);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Đã thu hồi toàn bộ phiên đăng nhập của người dùng", Map.of("revokedCount", revokedCount))
        );
    }
}

package com.example.backend.controllers;

import com.example.backend.dtos.ownerapp.OwnerApplicationDto;
import com.example.backend.dtos.ownerapp.RejectReasonRequest;
import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.OwnerApplicationService;
import com.example.backend.services.OwnerApplicationService.PagedOwnerApplications;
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

@RestController
@RequestMapping("/api/v1/admin/owner-applications")
@RequiredArgsConstructor
@Tag(name = "15. Admin Owner Applications", description = "Các API Admin xét duyệt / từ chối hồ sơ đăng ký Chủ sân")
public class AdminOwnerApplicationController {

    private final OwnerApplicationService ownerApplicationService;

    @GetMapping
    @Operation(summary = "Admin lấy danh sách hồ sơ đăng ký Chủ sân (lọc theo trạng thái, tìm kiếm, phân trang)")
    public ResponseEntity<ApiSuccessResponse<List<OwnerApplicationDto>>> getApplications(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size
    ) {
        PagedOwnerApplications result = ownerApplicationService.getAdminApplications(
                authorizationHeader, status, keyword, page, size
        );
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy danh sách hồ sơ đăng ký Chủ sân thành công", result.getItems(), result.getMeta())
        );
    }

    @GetMapping("/{id}")
    @Operation(summary = "Admin xem chi tiết hồ sơ đăng ký Chủ sân")
    public ResponseEntity<ApiSuccessResponse<OwnerApplicationDto>> getApplicationDetail(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id
    ) {
        OwnerApplicationDto detail = ownerApplicationService.getAdminApplicationDetail(authorizationHeader, id);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy chi tiết hồ sơ đăng ký Chủ sân thành công", detail)
        );
    }

    @PostMapping("/{id}/approve")
    @Operation(summary = "Admin phê duyệt hồ sơ Chủ sân (POST)")
    public ResponseEntity<ApiSuccessResponse<OwnerApplicationDto>> approvePost(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id
    ) {
        OwnerApplicationDto approved = ownerApplicationService.approveApplication(authorizationHeader, id);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Phê duyệt hồ sơ Chủ sân thành công", approved)
        );
    }

    @PatchMapping("/{id}/approve")
    @Operation(summary = "Admin phê duyệt hồ sơ Chủ sân (PATCH)")
    public ResponseEntity<ApiSuccessResponse<OwnerApplicationDto>> approvePatch(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id
    ) {
        OwnerApplicationDto approved = ownerApplicationService.approveApplication(authorizationHeader, id);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Phê duyệt hồ sơ Chủ sân thành công", approved)
        );
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Admin từ chối hồ sơ Chủ sân (POST)")
    public ResponseEntity<ApiSuccessResponse<OwnerApplicationDto>> rejectPost(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id,
            @RequestBody RejectReasonRequest request
    ) {
        OwnerApplicationDto rejected = ownerApplicationService.rejectApplication(authorizationHeader, id, request);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Đã từ chối hồ sơ đăng ký Chủ sân", rejected)
        );
    }

    @PatchMapping("/{id}/reject")
    @Operation(summary = "Admin từ chối hồ sơ Chủ sân (PATCH)")
    public ResponseEntity<ApiSuccessResponse<OwnerApplicationDto>> rejectPatch(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id,
            @RequestBody RejectReasonRequest request
    ) {
        OwnerApplicationDto rejected = ownerApplicationService.rejectApplication(authorizationHeader, id, request);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Đã từ chối hồ sơ đăng ký Chủ sân", rejected)
        );
    }
}

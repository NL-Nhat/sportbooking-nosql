package com.example.backend.controllers;

import com.example.backend.dtos.admin.AdminComplaintDto;
import com.example.backend.dtos.admin.ResolveComplaintRequest;
import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.AdminComplaintService;
import com.example.backend.services.AdminComplaintService.PagedAdminComplaints;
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
@RequestMapping("/api/v1/admin/complaints")
@RequiredArgsConstructor
@Tag(name = "20. Admin Complaints Resolution", description = "Các API Admin phân xử và giải quyết khiếu nại giữa Khách hàng và Chủ sân")
public class AdminComplaintController {

    private final AdminComplaintService adminComplaintService;

    @GetMapping
    @Operation(summary = "Admin lấy danh sách toàn bộ khiếu nại trên hệ thống (lọc theo status, tìm kiếm, phân trang)")
    public ResponseEntity<ApiSuccessResponse<List<AdminComplaintDto>>> getComplaints(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size
    ) {
        PagedAdminComplaints result = adminComplaintService.getComplaints(
                authorizationHeader, status, keyword, page, size
        );
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy danh sách khiếu nại thành công", result.getItems(), result.getMeta())
        );
    }

    @GetMapping("/{id}")
    @Operation(summary = "Admin xem chi tiết một khiếu nại")
    public ResponseEntity<ApiSuccessResponse<AdminComplaintDto>> getComplaintDetail(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id
    ) {
        AdminComplaintDto detail = adminComplaintService.getComplaintDetail(authorizationHeader, id);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy chi tiết khiếu nại thành công", detail)
        );
    }

    @PostMapping("/{id}/resolve")
    @Operation(summary = "Admin cập nhật quyết định xử lý khiếu nại (POST)")
    public ResponseEntity<ApiSuccessResponse<AdminComplaintDto>> resolvePost(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id,
            @RequestBody ResolveComplaintRequest request
    ) {
        AdminComplaintDto resolved = adminComplaintService.resolveComplaint(authorizationHeader, id, request);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Cập nhật kết quả xử lý khiếu nại thành công", resolved)
        );
    }

    @PatchMapping("/{id}/resolve")
    @Operation(summary = "Admin cập nhật quyết định xử lý khiếu nại (PATCH)")
    public ResponseEntity<ApiSuccessResponse<AdminComplaintDto>> resolvePatch(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id,
            @RequestBody ResolveComplaintRequest request
    ) {
        AdminComplaintDto resolved = adminComplaintService.resolveComplaint(authorizationHeader, id, request);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Cập nhật kết quả xử lý khiếu nại thành công", resolved)
        );
    }
}

package com.example.backend.controllers;

import com.example.backend.dtos.admin.AdminFacilityDto;
import com.example.backend.dtos.ownerapp.RejectReasonRequest;
import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.AdminFacilityService;
import com.example.backend.services.AdminFacilityService.PagedAdminFacilities;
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
@RequestMapping("/api/v1/admin/facilities")
@RequiredArgsConstructor
@Tag(name = "17. Admin Facilities Approval", description = "Các API Admin xét duyệt / từ chối cơ sở thể thao mới của Chủ sân")
public class AdminFacilityController {

    private final AdminFacilityService adminFacilityService;

    @GetMapping
    @Operation(summary = "Admin lấy danh sách toàn bộ cơ sở thể thao để xét duyệt")
    public ResponseEntity<ApiSuccessResponse<List<AdminFacilityDto>>> getFacilities(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "50") int size
    ) {
        PagedAdminFacilities result = adminFacilityService.getFacilities(
                authorizationHeader, status, keyword, page, size
        );
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy danh sách cơ sở thể thao thành công", result.getItems(), result.getMeta())
        );
    }

    @GetMapping("/{id}")
    @Operation(summary = "Admin xem chi tiết cơ sở thể thao")
    public ResponseEntity<ApiSuccessResponse<AdminFacilityDto>> getFacilityDetail(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id
    ) {
        AdminFacilityDto detail = adminFacilityService.getFacilityDetail(authorizationHeader, id);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy chi tiết cơ sở thể thao thành công", detail)
        );
    }

    @PatchMapping("/{id}/approve")
    @Operation(summary = "Admin phê duyệt cơ sở thể thao (PENDING -> APPROVED)")
    public ResponseEntity<ApiSuccessResponse<AdminFacilityDto>> approveFacilityPatch(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id
    ) {
        AdminFacilityDto approved = adminFacilityService.approveFacility(authorizationHeader, id);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Phê duyệt cơ sở thể thao thành công", approved)
        );
    }

    @PostMapping("/{id}/approve")
    @Operation(summary = "Admin phê duyệt cơ sở thể thao (POST alias)")
    public ResponseEntity<ApiSuccessResponse<AdminFacilityDto>> approveFacilityPost(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id
    ) {
        AdminFacilityDto approved = adminFacilityService.approveFacility(authorizationHeader, id);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Phê duyệt cơ sở thể thao thành công", approved)
        );
    }

    @PatchMapping("/{id}/reject")
    @Operation(summary = "Admin từ chối cơ sở thể thao (PENDING -> REJECTED)")
    public ResponseEntity<ApiSuccessResponse<AdminFacilityDto>> rejectFacilityPatch(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id,
            @RequestBody(required = false) RejectReasonRequest request
    ) {
        AdminFacilityDto rejected = adminFacilityService.rejectFacility(authorizationHeader, id, request);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Đã từ chối cơ sở thể thao", rejected)
        );
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Admin từ chối cơ sở thể thao (POST alias)")
    public ResponseEntity<ApiSuccessResponse<AdminFacilityDto>> rejectFacilityPost(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id,
            @RequestBody(required = false) RejectReasonRequest request
    ) {
        AdminFacilityDto rejected = adminFacilityService.rejectFacility(authorizationHeader, id, request);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Đã từ chối cơ sở thể thao", rejected)
        );
    }
}

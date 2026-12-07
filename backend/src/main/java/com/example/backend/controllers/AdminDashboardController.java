package com.example.backend.controllers;

import com.example.backend.dtos.admin.AdminDashboardSummaryDto;
import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.AdminDashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/dashboard")
@RequiredArgsConstructor
@Tag(name = "22. Admin Dashboard", description = "Các API thống kê tổng quan cho Bảng điều khiển Quản trị viên (Admin)")
public class AdminDashboardController {

    private final AdminDashboardService adminDashboardService;

    @GetMapping("/summary")
    @Operation(summary = "Lấy số liệu thống kê tổng quan cho Dashboard Admin")
    public ResponseEntity<ApiSuccessResponse<AdminDashboardSummaryDto>> getDashboardSummary(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader
    ) {
        AdminDashboardSummaryDto summary = adminDashboardService.getSummary(authorizationHeader);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy thống kê tổng quan Admin thành công", summary)
        );
    }
}

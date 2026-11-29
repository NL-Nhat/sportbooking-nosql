package com.example.backend.controllers;

import com.example.backend.dtos.dashboard.OwnerDashboardSummaryDto;
import com.example.backend.dtos.dashboard.OwnerRevenueResponseDto;
import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.OwnerDashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/owner")
@RequiredArgsConstructor
@Tag(name = "09. Owner Revenue & Dashboard", description = "Các API thống kê doanh thu, báo cáo tài chính và tổng quan Dashboard của Chủ sân (OWNER)")
public class OwnerDashboardController {

    private final OwnerDashboardService ownerDashboardService;

    @GetMapping("/dashboard/summary")
    @Operation(summary = "Lấy số liệu tổng quan cho Dashboard Chủ sân")
    public ResponseEntity<ApiSuccessResponse<OwnerDashboardSummaryDto>> getOwnerDashboardSummary(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader
    ) {
        OwnerDashboardSummaryDto summary = ownerDashboardService.getOwnerDashboardSummary(authorizationHeader);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy số liệu tổng quan Dashboard Chủ sân thành công", summary)
        );
    }

    @GetMapping({ "/revenue", "/dashboard/revenue" })
    @Operation(summary = "Thống kê doanh thu và báo cáo tài chính của Chủ sân")
    public ResponseEntity<ApiSuccessResponse<OwnerRevenueResponseDto>> getOwnerRevenue(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @Parameter(description = "Từ ngày (yyyy-MM-dd)")
            @RequestParam(value = "from", required = false) String from,
            @Parameter(description = "Đến ngày (yyyy-MM-dd)")
            @RequestParam(value = "to", required = false) String to,
            @Parameter(description = "Lọc theo ID cơ sở thể thao (facilityId)")
            @RequestParam(value = "facilityId", required = false) String facilityId
    ) {
        OwnerRevenueResponseDto data = ownerDashboardService.getOwnerRevenue(
                authorizationHeader,
                from,
                to,
                facilityId
        );
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy báo cáo doanh thu thành công", data)
        );
    }
}

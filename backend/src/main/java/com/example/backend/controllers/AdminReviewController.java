package com.example.backend.controllers;

import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.dtos.review.OwnerReviewDto;
import com.example.backend.services.AdminReviewService;
import com.example.backend.services.AdminReviewService.PagedAdminReviews;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/reviews")
@RequiredArgsConstructor
@Tag(name = "19. Admin Reviews Moderation", description = "Các API Admin kiểm duyệt và ẩn/hiện đánh giá vi phạm")
public class AdminReviewController {

    private final AdminReviewService adminReviewService;

    @GetMapping
    @Operation(summary = "Admin lấy danh sách toàn bộ đánh giá trên hệ thống (lọc theo số sao, trạng thái, cơ sở, phân trang)")
    public ResponseEntity<ApiSuccessResponse<List<OwnerReviewDto>>> getReviews(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestParam(value = "rating", required = false) Integer rating,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "facilityId", required = false) String facilityId,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size
    ) {
        PagedAdminReviews result = adminReviewService.getAdminReviews(
                authorizationHeader, rating, status, facilityId, keyword, page, size
        );
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy danh sách đánh giá thành công", result.getItems(), result.getMeta())
        );
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Admin đổi trạng thái Ẩn/Hiện đánh giá (VISIBLE / HIDDEN) và tự động tính lại avgRating của cơ sở")
    public ResponseEntity<ApiSuccessResponse<OwnerReviewDto>> updateReviewStatus(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id,
            @RequestBody Map<String, String> body
    ) {
        String status = body != null ? body.get("status") : null;
        OwnerReviewDto updated = adminReviewService.updateReviewStatus(authorizationHeader, id, status);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Cập nhật trạng thái đánh giá thành công", updated)
        );
    }

    @PatchMapping("/{id}/hide")
    @Operation(summary = "Admin ẩn đánh giá vi phạm (HIDDEN)")
    public ResponseEntity<ApiSuccessResponse<OwnerReviewDto>> hideReview(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id
    ) {
        OwnerReviewDto updated = adminReviewService.updateReviewStatus(authorizationHeader, id, "HIDDEN");
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Đã ẩn đánh giá vi phạm", updated)
        );
    }

    @PatchMapping("/{id}/restore")
    @Operation(summary = "Admin khôi phục hiển thị đánh giá (VISIBLE)")
    public ResponseEntity<ApiSuccessResponse<OwnerReviewDto>> restoreReview(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id
    ) {
        OwnerReviewDto updated = adminReviewService.updateReviewStatus(authorizationHeader, id, "VISIBLE");
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Đã khôi phục hiển thị đánh giá", updated)
        );
    }
}

package com.example.backend.controllers;

import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.dtos.review.OwnerReviewDto;
import com.example.backend.services.OwnerReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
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
@RequestMapping("/api/v1/owner/reviews")
@RequiredArgsConstructor
@Tag(name = "10. Owner Reviews", description = "Các API Chủ sân xem và phản hồi đánh giá của khách hàng (OWNER)")
public class OwnerReviewController {

    private final OwnerReviewService ownerReviewService;

    @GetMapping
    @Operation(summary = "Lấy danh sách đánh giá tại các cơ sở thuộc quyền sở hữu của Chủ sân")
    public ResponseEntity<ApiSuccessResponse<List<OwnerReviewDto>>> getOwnerReviews(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @Parameter(description = "Lọc theo ID cơ sở thể thao (facilityId)")
            @RequestParam(value = "facilityId", required = false) String facilityId,
            @Parameter(description = "Lọc theo số sao đánh giá (1..5)")
            @RequestParam(value = "rating", required = false) Integer rating
    ) {
        List<OwnerReviewDto> reviews = ownerReviewService.getOwnerReviews(
                authorizationHeader,
                facilityId,
                rating
        );
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy danh sách đánh giá thành công", reviews)
        );
    }

    @PostMapping("/{id}/reply")
    @Operation(summary = "Chủ sân gửi phản hồi cho đánh giá của khách hàng")
    public ResponseEntity<ApiSuccessResponse<OwnerReviewDto>> replyToReview(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @Parameter(description = "ID của đánh giá")
            @PathVariable("id") String id,
            @RequestBody Map<String, String> body
    ) {
        String content = body != null ? body.get("content") : null;
        OwnerReviewDto updated = ownerReviewService.replyToReview(authorizationHeader, id, content);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Gửi phản hồi đánh giá thành công", updated)
        );
    }
}

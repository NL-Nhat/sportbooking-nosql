
package com.example.backend.controllers;

import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.CustomerReviewQueryService;
import com.example.backend.services.CustomerReviewQueryService.ReviewView;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@Tag(
        name = "Customer Reviews",
        description = "API đánh giá sân của khách hàng"
)
public class CustomerReviewQueryController {

    private final CustomerReviewQueryService
            customerReviewQueryService;

    // Danh gia cong khai theo co so hoac san
    @GetMapping("/api/v1/reviews")
    @Operation(summary = "Lấy danh sách đánh giá công khai")
    public ResponseEntity<ApiSuccessResponse<List<ReviewView>>>
            getPublicReviews(

            @RequestParam(required = false)
            String facilityId,

            @RequestParam(required = false)
            String courtId,

            @RequestParam(defaultValue = "0")
            int page,

            @RequestParam(defaultValue = "10")
            int size
    ) {

        return ResponseEntity.ok(
                customerReviewQueryService.getPublicReviews(
                        facilityId,
                        courtId,
                        page,
                        size
                )
        );
    }

    // Danh gia cua khach hang dang nhap
    @GetMapping("/api/v1/reviews/me")
    @Operation(summary = "Lấy danh sách đánh giá của tôi")
    public ResponseEntity<ApiSuccessResponse<List<ReviewView>>>
            getMyReviews(

            @Parameter(hidden = true)
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false
            )
            String authorizationHeader,

            @RequestParam(defaultValue = "0")
            int page,

            @RequestParam(defaultValue = "10")
            int size
    ) {

        return ResponseEntity.ok(
                customerReviewQueryService.getMyReviews(
                        authorizationHeader,
                        page,
                        size
                )
        );
    }

    // API tuong thich tai lieu Security Guidelines
    @GetMapping("/api/v1/facilities/{id}/reviews")
    @Operation(summary = "Lấy đánh giá của cơ sở thể thao")
    public ResponseEntity<ApiSuccessResponse<List<ReviewView>>>
            getFacilityReviews(

            @PathVariable("id")
            String id,

            @RequestParam(defaultValue = "0")
            int page,

            @RequestParam(defaultValue = "10")
            int size
    ) {

        return ResponseEntity.ok(
                customerReviewQueryService.getPublicReviews(
                        id,
                        null,
                        page,
                        size
                )
        );
    }
}

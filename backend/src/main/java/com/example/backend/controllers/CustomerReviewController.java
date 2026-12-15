
package com.example.backend.controllers;

import com.example.backend.dtos.review.CreateCustomerReviewRequest;
import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.models.Review;
import com.example.backend.services.CustomerReviewService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/reviews")
@RequiredArgsConstructor
@Tag(
        name = "Customer Reviews",
        description = "API đánh giá sân của khách hàng"
)
public class CustomerReviewController {

    private final CustomerReviewService
            customerReviewService;

    @PostMapping
    @Operation(
            summary = "Tạo đánh giá sau khi hoàn thành buổi chơi"
    )
    public ResponseEntity<ApiSuccessResponse<Review>>
            createReview(

            @Parameter(hidden = true)
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false
            )
            String authorizationHeader,

            @RequestBody
            CreateCustomerReviewRequest request
    ) {

        Review review = customerReviewService.createReview(
                authorizationHeader,
                request
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(
                        ApiSuccessResponse.success(
                                "Gửi đánh giá thành công",
                                review
                        )
                );
    }
}

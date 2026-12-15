
package com.example.backend.controllers;

import com.example.backend.dtos.response.ApiSuccessResponse;

import com.example.backend.services.PublicCourtAvailabilityService;

import com.example.backend.services.PublicCourtAvailabilityService.AvailabilityView;

import io.swagger.v3.oas.annotations.Operation;

import io.swagger.v3.oas.annotations.tags.Tag;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.*;

@RestController

@RequestMapping("/api/v1/courts")

@RequiredArgsConstructor

@Tag(
        name = "Public Court Availability",
        description = "API kiểm tra lịch trống của sân thể thao"
)

public class PublicCourtAvailabilityController {

    private final PublicCourtAvailabilityService availabilityService;

    // API kiem tra lich san theo ngay
    @GetMapping("/{courtId}/availability")

    @Operation(
            summary = "Lấy danh sách khung giờ và trạng thái sân theo ngày"
    )

    public ResponseEntity<ApiSuccessResponse<AvailabilityView>>
    getAvailability(

            @PathVariable("courtId")
            String courtId,

            @RequestParam("date")
            String date

    ) {

        AvailabilityView result =

                availabilityService.getAvailability(
                        courtId,
                        date
                );

        return ResponseEntity.ok(

                ApiSuccessResponse.success(

                        "Lấy lịch trống thành công",

                        result

                )
        );
    }
}

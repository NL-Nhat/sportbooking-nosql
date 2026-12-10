
package com.example.backend.controllers;

import com.example.backend.dtos.response.ApiSuccessResponse;

import com.example.backend.services.PublicCourtService;
import com.example.backend.services.PublicCourtService.CourtView;

import com.example.backend.services.PublicCourtDetailService;
import com.example.backend.services.PublicCourtDetailService.CourtDetailView;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/courts")
@RequiredArgsConstructor
@Tag(
        name = "Public Courts",
        description = "API tìm kiếm và xem sân thể thao công khai"
)
public class PublicCourtController {

    private final PublicCourtService courtService;

    private final PublicCourtDetailService courtDetailService;

    // API tìm kiếm và lọc danh sách sân thể thao
    @GetMapping
    @Operation(
            summary = "Tìm kiếm và lọc danh sách sân thể thao"
    )
    public ResponseEntity<ApiSuccessResponse<List<CourtView>>> getCourts(

            @RequestParam(
                    value = "keyword",
                    required = false
            )
            String keyword,

            @RequestParam(
                    value = "categoryId",
                    required = false
            )
            String categoryId,

            @RequestParam(
                    value = "sportCode",
                    required = false
            )
            String sportCode,

            @RequestParam(
                    value = "facilityId",
                    required = false
            )
            String facilityId,

            @RequestParam(
                    value = "district",
                    required = false
            )
            String district,

            @RequestParam(
                    value = "minPrice",
                    required = false
            )
            BigDecimal minPrice,

            @RequestParam(
                    value = "maxPrice",
                    required = false
            )
            BigDecimal maxPrice,

            @RequestParam(
                    value = "indoor",
                    required = false
            )
            Boolean indoor,

            @RequestParam(
                    value = "sort",
                    defaultValue = "createdAt,desc"
            )
            String sort,

            @RequestParam(
                    value = "page",
                    defaultValue = "0"
            )
            int page,

            @RequestParam(
                    value = "size",
                    defaultValue = "10"
            )
            int size
    ) {

        return ResponseEntity.ok(
                courtService.getCourts(
                        keyword,
                        categoryId,
                        sportCode,
                        facilityId,
                        district,
                        minPrice,
                        maxPrice,
                        indoor,
                        sort,
                        page,
                        size
                )
        );
    }

    // API lấy thông tin chi tiết sân thể thao
    @GetMapping("/{id}")
    @Operation(
            summary = "Lấy thông tin chi tiết sân thể thao"
    )
    public ResponseEntity<ApiSuccessResponse<CourtDetailView>> getCourtDetail(
            @PathVariable("id") String id
    ) {

        CourtDetailView court =
                courtDetailService.getCourtDetail(id);

        return ResponseEntity.ok(
                ApiSuccessResponse.success(
                        "Lấy chi tiết sân thành công",
                        court
                )
        );
    }
}

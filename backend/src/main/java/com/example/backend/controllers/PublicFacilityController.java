
package com.example.backend.controllers;

import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.PublicFacilityService;
import com.example.backend.services.PublicFacilityService.FacilityView;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/facilities")
@RequiredArgsConstructor
@Tag(
    name = "Public Facilities",
    description = "API cơ sở thể thao công khai"
)
public class PublicFacilityController {

    private final PublicFacilityService facilityService;

    // Lay danh sach co so the thao
    @GetMapping
    @Operation(summary = "Lấy danh sách cơ sở thể thao")
    public ResponseEntity<ApiSuccessResponse<List<FacilityView>>> getFacilities(

            @RequestParam(value = "keyword", required = false)
            String keyword,

            @RequestParam(value = "district", required = false)
            String district,

            @RequestParam(value = "categoryId", required = false)
            String categoryId,

            @RequestParam(value = "amenity", required = false)
            String amenity,

            @RequestParam(value = "sort", defaultValue = "createdAt,desc")
            String sort,

            @RequestParam(value = "page", defaultValue = "0")
            int page,

            @RequestParam(value = "size", defaultValue = "10")
            int size
    ) {
        return ResponseEntity.ok(
                facilityService.getFacilities(
                        keyword,
                        district,
                        categoryId,
                        amenity,
                        sort,
                        page,
                        size
                )
        );
    }

    // Lay chi tiet co so
    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết cơ sở thể thao")
    public ResponseEntity<ApiSuccessResponse<FacilityView>> getFacilityDetail(
            @PathVariable("id") String id
    ) {
        FacilityView facility = facilityService.getFacilityDetail(id);

        return ResponseEntity.ok(
                ApiSuccessResponse.success(
                        "Lấy chi tiết cơ sở thành công",
                        facility
                )
        );
    }
}

package com.example.backend.controllers;

import com.example.backend.dtos.category.SportsCategoryDto;
import com.example.backend.dtos.category.UpsertCategoryRequest;
import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.AdminCategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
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
import java.util.Map;

@RestController
@RequestMapping({"/api/v1/admin/categories", "/api/v1/admin/sports-categories"})
@RequiredArgsConstructor
@Tag(name = "13. Admin Sports Categories", description = "Các API Admin quản lý danh mục môn thể thao")
public class AdminCategoryController {

    private final AdminCategoryService adminCategoryService;

    @GetMapping
    @Operation(summary = "Admin lấy toàn bộ danh mục môn thể thao (hỗ trợ tìm kiếm & lọc trạng thái)")
    public ResponseEntity<ApiSuccessResponse<List<SportsCategoryDto>>> getAllCategories(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) String status
    ) {
        List<SportsCategoryDto> categories = adminCategoryService.getCategories(authorizationHeader, keyword, status);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy danh sách danh mục môn thể thao thành công", categories)
        );
    }

    @PostMapping
    @Operation(summary = "Admin thêm môn thể thao mới")
    public ResponseEntity<ApiSuccessResponse<SportsCategoryDto>> createCategory(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestBody UpsertCategoryRequest request
    ) {
        SportsCategoryDto created = adminCategoryService.createCategory(authorizationHeader, request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiSuccessResponse.success("Thêm danh mục môn thể thao thành công", created));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Admin cập nhật thông tin môn thể thao & trạng thái ACTIVE/INACTIVE")
    public ResponseEntity<ApiSuccessResponse<SportsCategoryDto>> updateCategory(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id,
            @RequestBody UpsertCategoryRequest request
    ) {
        SportsCategoryDto updated = adminCategoryService.updateCategory(authorizationHeader, id, request);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Cập nhật danh mục môn thể thao thành công", updated)
        );
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Admin đổi trạng thái Ẩn/Hiện danh mục môn thể thao")
    public ResponseEntity<ApiSuccessResponse<SportsCategoryDto>> updateCategoryStatus(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id,
            @RequestBody Map<String, String> body
    ) {
        String status = body != null ? body.get("status") : null;
        SportsCategoryDto updated = adminCategoryService.updateCategoryStatus(authorizationHeader, id, status);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Cập nhật trạng thái danh mục thành công", updated)
        );
    }
}

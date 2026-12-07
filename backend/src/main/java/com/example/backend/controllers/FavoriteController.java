package com.example.backend.controllers;

import com.example.backend.dtos.favorite.CreateFavoriteRequest;
import com.example.backend.dtos.favorite.FavoriteDto;
import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.FavoriteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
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
@RequestMapping("/api/v1/favorites")
@RequiredArgsConstructor
@Tag(name = "21. Favorites", description = "Các API quản lý danh sách Cơ sở & Sân yêu thích của người dùng")
public class FavoriteController {

    private final FavoriteService favoriteService;

    @GetMapping
    @Operation(summary = "Lấy danh sách Cơ sở & Sân yêu thích của người dùng hiện tại")
    public ResponseEntity<ApiSuccessResponse<List<FavoriteDto>>> getMyFavorites(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestParam(value = "targetType", required = false) String targetType
    ) {
        List<FavoriteDto> favorites = favoriteService.getMyFavorites(authorizationHeader, targetType);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy danh sách yêu thích thành công", favorites)
        );
    }

    @GetMapping("/check")
    @Operation(summary = "Kiểm tra một cơ sở hoặc sân có nằm trong danh sách yêu thích hay chưa")
    public ResponseEntity<ApiSuccessResponse<Map<String, Object>>> checkFavorite(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestParam("targetType") String targetType,
            @RequestParam("targetId") String targetId
    ) {
        Map<String, Object> result = favoriteService.checkFavorite(authorizationHeader, targetType, targetId);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Kiểm tra trạng thái yêu thích thành công", result)
        );
    }

    @PostMapping
    @Operation(summary = "Thêm cơ sở hoặc sân vào danh sách yêu thích")
    public ResponseEntity<ApiSuccessResponse<FavoriteDto>> addFavorite(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestBody CreateFavoriteRequest request
    ) {
        FavoriteDto created = favoriteService.addFavorite(authorizationHeader, request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiSuccessResponse.success("Đã thêm vào danh sách yêu thích", created));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Xóa một mục khỏi danh sách yêu thích theo favoriteId")
    public ResponseEntity<ApiSuccessResponse<Void>> deleteFavorite(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id
    ) {
        favoriteService.deleteFavorite(authorizationHeader, id);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Đã xóa khỏi danh sách yêu thích", null)
        );
    }

    @DeleteMapping("/target")
    @Operation(summary = "Bỏ yêu thích theo targetType và targetId")
    public ResponseEntity<ApiSuccessResponse<Void>> deleteFavoriteByTarget(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestParam("targetType") String targetType,
            @RequestParam("targetId") String targetId
    ) {
        favoriteService.deleteFavoriteByTarget(authorizationHeader, targetType, targetId);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Đã bỏ yêu thích thành công", null)
        );
    }
}

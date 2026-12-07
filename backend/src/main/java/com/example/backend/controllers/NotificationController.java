package com.example.backend.controllers;

import com.example.backend.dtos.notification.NotificationDto;
import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.NotificationService;
import com.example.backend.services.NotificationService.PagedNotifications;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Tag(name = "16. Notifications", description = "Các API quản lý thông báo người dùng")
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    @Operation(summary = "Lấy danh sách thông báo của người dùng hiện tại")
    public ResponseEntity<ApiSuccessResponse<List<NotificationDto>>> getMyNotifications(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestParam(value = "isRead", required = false) Boolean isRead,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size
    ) {
        PagedNotifications result = notificationService.getMyNotifications(authorizationHeader, isRead, page, size);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy danh sách thông báo thành công", result.getItems(), result.getMeta())
        );
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Đếm số thông báo chưa đọc của người dùng hiện tại")
    public ResponseEntity<ApiSuccessResponse<Map<String, Long>>> getUnreadCount(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader
    ) {
        long count = notificationService.getUnreadCount(authorizationHeader);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy số thông báo chưa đọc thành công", Map.of("unreadCount", count))
        );
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Đánh dấu đã đọc 1 thông báo")
    public ResponseEntity<ApiSuccessResponse<NotificationDto>> markAsRead(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id
    ) {
        NotificationDto updated = notificationService.markAsRead(authorizationHeader, id);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Đã đánh dấu thông báo là đã đọc", updated)
        );
    }

    @PostMapping("/read-all")
    @Operation(summary = "Đánh dấu đã đọc tất cả thông báo (POST)")
    public ResponseEntity<ApiSuccessResponse<Map<String, Integer>>> markAllAsReadPost(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader
    ) {
        int updatedCount = notificationService.markAllAsRead(authorizationHeader);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Đã đánh dấu tất cả thông báo là đã đọc", Map.of("updatedCount", updatedCount))
        );
    }

    @PatchMapping("/read-all")
    @Operation(summary = "Đánh dấu đã đọc tất cả thông báo (PATCH)")
    public ResponseEntity<ApiSuccessResponse<Map<String, Integer>>> markAllAsReadPatch(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader
    ) {
        int updatedCount = notificationService.markAllAsRead(authorizationHeader);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Đã đánh dấu tất cả thông báo là đã đọc", Map.of("updatedCount", updatedCount))
        );
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Xóa một thông báo của người dùng hiện tại")
    public ResponseEntity<ApiSuccessResponse<Void>> deleteNotification(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @PathVariable("id") String id
    ) {
        notificationService.deleteNotification(authorizationHeader, id);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Đã xóa thông báo thành công", null)
        );
    }
}

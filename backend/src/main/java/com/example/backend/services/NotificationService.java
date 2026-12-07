package com.example.backend.services;

import com.example.backend.dtos.notification.NotificationDto;
import com.example.backend.dtos.response.PageMeta;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Notification;
import com.example.backend.models.User;
import com.example.backend.repositories.NotificationRepository;
import com.example.backend.security.AuthHelper;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final AuthHelper authHelper;

    @Data
    @AllArgsConstructor
    public static class PagedNotifications {
        private List<NotificationDto> items;
        private PageMeta meta;
    }

    /**
     * Hàm dùng chung toàn hệ thống để tạo thông báo cho người dùng khi:
     * Đặt sân, Thanh toán, Duyệt hồ sơ Chủ sân, Duyệt cơ sở thể thao, Giải quyết khiếu nại...
     */
    public Notification createNotification(
            String userId,
            String type,
            String title,
            String body,
            String referenceType,
            String referenceId
    ) {
        if (userId == null || userId.isBlank()) {
            return null;
        }
        String normalizedType = (type != null && !type.isBlank())
                ? type.trim().toUpperCase(Locale.ROOT)
                : "SYSTEM";
        String normalizedRefType = (referenceType != null && !referenceType.isBlank())
                ? referenceType.trim().toUpperCase(Locale.ROOT)
                : null;
        String safeRefId = (referenceId != null && referenceId.matches("^[0-9a-fA-F]{24}$"))
                ? referenceId.trim()
                : null;

        Notification notification = Notification.builder()
                .userId(userId.trim())
                .type(normalizedType)
                .title(title != null ? title.trim() : "Thông báo từ SportBooking")
                .message(body != null ? body.trim() : "")
                .referenceType(normalizedRefType)
                .referenceId(safeRefId)
                .isRead(false)
                .createdAt(Instant.now())
                .build();

        return notificationRepository.save(notification);
    }

    public Notification createNotification(
            String userId,
            String type,
            String title,
            String body,
            String referenceId
    ) {
        return createNotification(userId, type, title, body, null, referenceId);
    }

    public PagedNotifications getMyNotifications(
            String authorizationHeader,
            Boolean isRead,
            int page,
            int size
    ) {
        User user = authHelper.authenticateUser(authorizationHeader);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        List<Notification> all = isRead != null
                ? notificationRepository.findByUserIdAndIsReadOrderByCreatedAtDesc(user.getId(), isRead)
                : notificationRepository.findByUserIdOrderByCreatedAtDesc(user.getId());

        long total = all.size();
        int fromIndex = Math.min(safePage * safeSize, all.size());
        int toIndex = Math.min(fromIndex + safeSize, all.size());

        List<NotificationDto> items = fromIndex >= toIndex
                ? Collections.emptyList()
                : all.subList(fromIndex, toIndex).stream()
                        .map(NotificationDto::fromEntity)
                        .collect(Collectors.toList());

        return new PagedNotifications(items, PageMeta.of(safePage, safeSize, total));
    }

    public long getUnreadCount(String authorizationHeader) {
        User user = authHelper.authenticateUser(authorizationHeader);
        return notificationRepository.countByUserIdAndIsReadFalse(user.getId());
    }

    public NotificationDto markAsRead(String authorizationHeader, String notificationId) {
        User user = authHelper.authenticateUser(authorizationHeader);
        if (notificationId == null || notificationId.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_NOTIFICATION_ID", "Mã thông báo không hợp lệ");
        }

        Notification notification = notificationRepository.findById(notificationId.trim())
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "NOTIFICATION_NOT_FOUND",
                        "Không tìm thấy thông báo"
                ));

        if (!user.getId().equals(notification.getUserId())) {
            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "NOTIFICATION_NOT_FOUND",
                    "Không tìm thấy thông báo của bạn"
            );
        }

        if (!Boolean.TRUE.equals(notification.getIsRead())) {
            notification.setIsRead(true);
            notification = notificationRepository.save(notification);
        }
        return NotificationDto.fromEntity(notification);
    }

    public int markAllAsRead(String authorizationHeader) {
        User user = authHelper.authenticateUser(authorizationHeader);
        List<Notification> unread = notificationRepository.findByUserIdAndIsReadFalse(user.getId());
        if (unread.isEmpty()) {
            return 0;
        }
        for (Notification n : unread) {
            n.setIsRead(true);
        }
        notificationRepository.saveAll(unread);
        return unread.size();
    }

    public void deleteNotification(String authorizationHeader, String notificationId) {
        User user = authHelper.authenticateUser(authorizationHeader);
        if (notificationId == null || notificationId.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_NOTIFICATION_ID", "Mã thông báo không hợp lệ");
        }

        Notification notification = notificationRepository.findById(notificationId.trim())
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "NOTIFICATION_NOT_FOUND",
                        "Không tìm thấy thông báo"
                ));

        if (!user.getId().equals(notification.getUserId())) {
            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "NOTIFICATION_NOT_FOUND",
                    "Không tìm thấy thông báo của bạn"
            );
        }

        notificationRepository.delete(notification);
    }
}

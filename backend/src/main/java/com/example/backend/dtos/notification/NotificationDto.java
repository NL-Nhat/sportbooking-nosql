package com.example.backend.dtos.notification;

import com.example.backend.models.Notification;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationDto {

    private String id;

    @JsonProperty("_id")
    private String mongoId;

    private String userId;

    private String title;

    private String message;

    private String type;

    private String referenceType;

    private String referenceId;

    private Boolean isRead;

    private Instant createdAt;

    public static NotificationDto fromEntity(Notification n) {
        if (n == null) {
            return null;
        }
        return NotificationDto.builder()
                .id(n.getId())
                .mongoId(n.getId())
                .userId(n.getUserId())
                .title(n.getTitle())
                .message(n.getMessage())
                .type(n.getType())
                .referenceType(n.getReferenceType())
                .referenceId(n.getReferenceId())
                .isRead(Boolean.TRUE.equals(n.getIsRead()))
                .createdAt(n.getCreatedAt())
                .build();
    }
}

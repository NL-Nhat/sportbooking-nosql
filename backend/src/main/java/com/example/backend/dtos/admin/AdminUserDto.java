package com.example.backend.dtos.admin;

import com.example.backend.models.User;
import com.example.backend.models.embedded.Address;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminUserDto {

    private String id;

    @JsonProperty("_id")
    private String mongoId;

    private String fullName;

    private String email;

    private String phone;

    private String avatar;

    private Address address;

    private List<String> roles;

    private String ownerStatus;

    private String status;

    private Boolean isEmailVerified;

    private Long activeSessionCount;

    private Instant createdAt;

    private Instant updatedAt;

    public static AdminUserDto fromEntity(User user, Long activeSessionCount) {
        if (user == null) {
            return null;
        }
        return AdminUserDto.builder()
                .id(user.getId())
                .mongoId(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .avatar(user.getAvatar())
                .address(user.getAddress())
                .roles(user.getRoles() != null ? user.getRoles() : Collections.emptyList())
                .ownerStatus(user.getOwnerStatus() != null ? user.getOwnerStatus() : "NOT_REGISTERED")
                .status(user.getStatus() != null ? user.getStatus() : "ACTIVE")
                .isEmailVerified(Boolean.TRUE.equals(user.getIsEmailVerified()))
                .activeSessionCount(activeSessionCount)
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}

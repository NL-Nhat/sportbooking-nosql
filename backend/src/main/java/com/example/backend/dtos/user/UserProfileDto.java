package com.example.backend.dtos.user;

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
public class UserProfileDto {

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

    private Instant createdAt;

    private Instant updatedAt;

    public static UserProfileDto fromEntity(User user) {
        if (user == null) {
            return null;
        }
        return UserProfileDto.builder()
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
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}

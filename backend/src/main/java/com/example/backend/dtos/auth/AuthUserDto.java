package com.example.backend.dtos.auth;

import com.example.backend.models.User;
import com.example.backend.models.embedded.Address;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthUserDto {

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

    public static AuthUserDto fromEntity(User user) {
        if (user == null) {
            return null;
        }
        return AuthUserDto.builder()
                .id(user.getId())
                .mongoId(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .avatar(user.getAvatar())
                .address(user.getAddress())
                .roles(user.getRoles())
                .ownerStatus(user.getOwnerStatus() != null ? user.getOwnerStatus() : "NOT_REGISTERED")
                .status(user.getStatus() != null ? user.getStatus() : "ACTIVE")
                .isEmailVerified(Boolean.TRUE.equals(user.getIsEmailVerified()))
                .build();
    }
}

package com.example.backend.dtos.user;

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
public class AuthSessionDto {

    private String id;

    @JsonProperty("_id")
    private String mongoId;

    private String sessionId;

    private String deviceName;

    private String userAgent;

    private String ipAddress;

    private Instant lastUsedAt;

    private Instant expiresAt;

    private Instant createdAt;

    private boolean isCurrent;
}

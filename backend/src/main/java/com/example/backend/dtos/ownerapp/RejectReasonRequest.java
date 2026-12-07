package com.example.backend.dtos.ownerapp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RejectReasonRequest {

    private String rejectionReason;

    private String reason;

    public String resolveReason() {
        if (rejectionReason != null && !rejectionReason.isBlank()) {
            return rejectionReason.trim();
        }
        if (reason != null && !reason.isBlank()) {
            return reason.trim();
        }
        return "";
    }
}

package com.example.backend.dtos.admin;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResolveComplaintRequest {

    private String status; // IN_PROGRESS, RESOLVED, REJECTED, CLOSED

    private String decision;

    private String note;

    private String content;

    public String resolveNote() {
        if (note != null && !note.isBlank()) {
            return note.trim();
        }
        if (content != null && !content.isBlank()) {
            return content.trim();
        }
        return "";
    }
}

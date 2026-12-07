package com.example.backend.dtos.category;

import com.example.backend.models.SportsCategory;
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
public class SportsCategoryDto {

    private String id;

    @JsonProperty("_id")
    private String mongoId;

    private String name;

    private String code;

    private String description;

    private String icon;

    private String status;

    private Instant createdAt;

    private Instant updatedAt;

    public static SportsCategoryDto fromEntity(SportsCategory c) {
        if (c == null) {
            return null;
        }
        return SportsCategoryDto.builder()
                .id(c.getId())
                .mongoId(c.getId())
                .name(c.getName())
                .code(c.getCode())
                .description(c.getDescription())
                .icon(c.getIcon())
                .status(c.getStatus() != null ? c.getStatus() : "ACTIVE")
                .createdAt(c.getCreatedAt())
                .updatedAt(c.getUpdatedAt())
                .build();
    }
}

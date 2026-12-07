package com.example.backend.dtos.favorite;

import com.example.backend.models.embedded.Address;
import com.example.backend.models.embedded.ImageItem;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FavoriteDto {

    private String id;

    @JsonProperty("_id")
    private String mongoId;

    private String userId;

    private String targetType; // FACILITY, COURT

    private String targetId;

    private TargetDetail target;

    private Instant createdAt;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TargetDetail {
        private String id;

        @JsonProperty("_id")
        private String mongoId;

        private String name;

        private String description;

        private String status;

        private List<ImageItem> images;

        private Address address;

        private String facilityId;

        private String facilityName;

        private String categoryId;

        private String categoryName;

        private Integer capacity;

        private Double avgRating;

        private Integer reviewCount;
    }
}

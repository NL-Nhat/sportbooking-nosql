package com.example.backend.dtos.admin;

import com.example.backend.dtos.booking.OwnerBookingDto.CustomerSummary;
import com.example.backend.models.embedded.Address;
import com.example.backend.models.embedded.GeoJsonLocation;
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
public class AdminFacilityDto {

    private String id;

    @JsonProperty("_id")
    private String mongoId;

    private String ownerId;

    private CustomerSummary owner;

    private String name;

    private String description;

    private Address address;

    private GeoJsonLocation location;

    private List<ImageItem> images;

    private List<String> amenities;

    private String status;

    private long courtCount;

    private Double avgRating;

    private Integer reviewCount;

    private Instant createdAt;

    private Instant updatedAt;
}

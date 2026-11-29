package com.example.backend.dtos.review;

import com.example.backend.dtos.booking.OwnerBookingDto.CourtSummary;
import com.example.backend.dtos.booking.OwnerBookingDto.CustomerSummary;
import com.example.backend.dtos.booking.OwnerBookingDto.FacilitySummary;
import com.example.backend.models.embedded.OwnerReply;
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
public class OwnerReviewDto {

    private String id;

    @JsonProperty("_id")
    private String mongoId;

    private String bookingId;

    private String customerId;

    private CustomerSummary customer;

    private String facilityId;

    private FacilitySummary facility;

    private String courtId;

    private CourtSummary court;

    private Integer rating;

    private String content;

    private List<String> images;

    private OwnerReply ownerReply;

    private String status;

    private Instant createdAt;

    private Instant updatedAt;
}

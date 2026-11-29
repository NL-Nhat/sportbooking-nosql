package com.example.backend.dtos.complaint;

import com.example.backend.dtos.booking.OwnerBookingDto.CustomerSummary;
import com.example.backend.dtos.booking.OwnerBookingDto.FacilitySummary;
import com.example.backend.models.embedded.ComplaintResponse;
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
public class OwnerComplaintDto {

    private String id;

    @JsonProperty("_id")
    private String mongoId;

    private String userId;

    private CustomerSummary user;

    private String bookingId;

    private String bookingCode;

    private String facilityId;

    private FacilitySummary facility;

    private String subject;

    private String content;

    private List<String> images;

    private ComplaintResponse response;

    private ComplaintResponse ownerResponse;

    private String status;

    private Instant createdAt;

    private Instant updatedAt;
}

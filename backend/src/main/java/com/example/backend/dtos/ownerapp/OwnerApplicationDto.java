package com.example.backend.dtos.ownerapp;

import com.example.backend.dtos.booking.OwnerBookingDto.CustomerSummary;
import com.example.backend.models.embedded.Address;
import com.example.backend.models.embedded.ApplicationDocument;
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
public class OwnerApplicationDto {

    private String id;

    @JsonProperty("_id")
    private String mongoId;

    private String userId;

    private CustomerSummary user;

    private String businessName;

    private Address businessAddress;

    private String contactPhone;

    private List<ApplicationDocument> documents;

    private String status;

    private String reviewedBy;

    private CustomerSummary reviewer;

    private Instant reviewedAt;

    private String rejectionReason;

    private Instant createdAt;

    private Instant updatedAt;
}

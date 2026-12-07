package com.example.backend.dtos.ownerapp;

import com.example.backend.models.embedded.Address;
import com.example.backend.models.embedded.ApplicationDocument;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateOwnerApplicationRequest {

    private String businessName;

    private Address businessAddress;

    private String contactPhone;

    private List<ApplicationDocument> documents;
}


package com.example.backend.controllers;

import com.example.backend.dtos.complaint.CreateCustomerComplaintRequest;
import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.models.Complaint;
import com.example.backend.services.CustomerComplaintService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/complaints")
@RequiredArgsConstructor
@Tag(
        name = "Customer Complaints",
        description = "API khiếu nại của khách hàng"
)
public class CustomerComplaintController {

    private final CustomerComplaintService
            customerComplaintService;

    // Gui khieu nai moi
    @PostMapping
    @Operation(summary = "Khách hàng gửi khiếu nại")

    public ResponseEntity<ApiSuccessResponse<Complaint>>
            createComplaint(

            @Parameter(hidden = true)
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false
            )
            String authorizationHeader,

            @RequestBody
            CreateCustomerComplaintRequest request
    ) {

        Complaint complaint =
                customerComplaintService.createComplaint(
                        authorizationHeader,
                        request
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(
                        ApiSuccessResponse.success(
                                "Gửi khiếu nại thành công",
                                complaint
                        )
                );
    }
}

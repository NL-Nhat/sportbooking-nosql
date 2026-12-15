
package com.example.backend.controllers;

import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.CustomerComplaintQueryService;
import com.example.backend.services.CustomerComplaintQueryService.ComplaintView;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/complaints")
@RequiredArgsConstructor
@Tag(
        name = "Customer Complaints",
        description = "API khiếu nại của khách hàng"
)
public class CustomerComplaintQueryController {

    private final CustomerComplaintQueryService
            customerComplaintQueryService;

    // Xem danh sach khieu nai cua toi
    @GetMapping("/me")
    @Operation(summary = "Lấy danh sách khiếu nại của tôi")

    public ResponseEntity<ApiSuccessResponse<List<ComplaintView>>>
            getMyComplaints(

            @Parameter(hidden = true)
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false
            )
            String authorizationHeader,

            @RequestParam(
                    value = "status",
                    required = false
            )
            String status,

            @RequestParam(
                    value = "page",
                    defaultValue = "0"
            )
            int page,

            @RequestParam(
                    value = "size",
                    defaultValue = "10"
            )
            int size
    ) {

        return ResponseEntity.ok(
                customerComplaintQueryService
                        .getMyComplaints(
                                authorizationHeader,
                                status,
                                page,
                                size
                        )
        );
    }

    // Xem chi tiet khieu nai
    @GetMapping("/{id}")
    @Operation(summary = "Xem chi tiết khiếu nại của tôi")

    public ResponseEntity<ApiSuccessResponse<ComplaintView>>
            getMyComplaintDetail(

            @Parameter(hidden = true)
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false
            )
            String authorizationHeader,

            @PathVariable("id")
            String id
    ) {

        ComplaintView complaint =
                customerComplaintQueryService
                        .getMyComplaintDetail(
                                authorizationHeader,
                                id
                        );

        return ResponseEntity.ok(
                ApiSuccessResponse.success(
                        "Lấy chi tiết khiếu nại thành công",
                        complaint
                )
        );
    }
}

package com.example.backend.controllers;

import com.example.backend.dtos.complaint.OwnerComplaintDto;
import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.OwnerComplaintService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/owner/complaints")
@RequiredArgsConstructor
@Tag(name = "11. Owner Complaints", description = "Các API Chủ sân xem và giải trình khiếu nại của khách hàng tại cơ sở (OWNER)")
public class OwnerComplaintController {

    private final OwnerComplaintService ownerComplaintService;

    @GetMapping
    @Operation(summary = "Lấy danh sách khiếu nại tại các cơ sở thuộc quyền sở hữu của Chủ sân")
    public ResponseEntity<ApiSuccessResponse<List<OwnerComplaintDto>>> getOwnerComplaints(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @Parameter(description = "Lọc theo ID cơ sở thể thao (facilityId)")
            @RequestParam(value = "facilityId", required = false) String facilityId,
            @Parameter(description = "Lọc theo trạng thái khiếu nại (OPEN, IN_PROGRESS, RESOLVED, REJECTED, CLOSED)")
            @RequestParam(value = "status", required = false) String status
    ) {
        List<OwnerComplaintDto> complaints = ownerComplaintService.getOwnerComplaints(
                authorizationHeader,
                facilityId,
                status
        );
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy danh sách khiếu nại thành công", complaints)
        );
    }

    @PostMapping({ "/{id}/respond", "/{id}/response" })
    @Operation(summary = "Chủ sân gửi phản hồi giải trình khiếu nại và chuyển trạng thái sang IN_PROGRESS")
    public ResponseEntity<ApiSuccessResponse<OwnerComplaintDto>> respondToComplaint(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @Parameter(description = "ID của khiếu nại")
            @PathVariable("id") String id,
            @RequestBody Map<String, String> body
    ) {
        String content = body != null
                ? (body.get("content") != null ? body.get("content") : body.get("ownerResponse"))
                : null;
        OwnerComplaintDto updated = ownerComplaintService.respondToComplaint(authorizationHeader, id, content);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Gửi phản hồi giải trình khiếu nại thành công", updated)
        );
    }
}

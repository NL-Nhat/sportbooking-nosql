package com.example.backend.controllers;

import com.example.backend.dtos.ownerapp.CreateOwnerApplicationRequest;
import com.example.backend.dtos.ownerapp.OwnerApplicationDto;
import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.OwnerApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/owner-applications")
@RequiredArgsConstructor
@Tag(name = "14. Owner Applications (Customer)", description = "Các API khách hàng gửi và theo dõi hồ sơ đăng ký trở thành Chủ sân")
public class OwnerApplicationController {

    private final OwnerApplicationService ownerApplicationService;

    @GetMapping("/me")
    @Operation(summary = "Khách hàng xem trạng thái hồ sơ đăng ký Chủ sân gần nhất của mình")
    public ResponseEntity<ApiSuccessResponse<OwnerApplicationDto>> getMyApplication(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader
    ) {
        OwnerApplicationDto application = ownerApplicationService.getMyApplication(authorizationHeader);
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy thông tin hồ sơ đăng ký Chủ sân thành công", application)
        );
    }

    @PostMapping
    @Operation(summary = "Khách hàng nộp hồ sơ đăng ký trở thành Chủ sân")
    public ResponseEntity<ApiSuccessResponse<OwnerApplicationDto>> submitApplication(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestBody CreateOwnerApplicationRequest request
    ) {
        OwnerApplicationDto created = ownerApplicationService.submitApplication(authorizationHeader, request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiSuccessResponse.success("Gửi hồ sơ đăng ký Chủ sân thành công. Vui lòng chờ Quản trị viên xét duyệt.", created));
    }
}

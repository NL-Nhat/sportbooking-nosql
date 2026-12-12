package com.example.backend.controllers;

import com.example.backend.dtos.payment.CreateCustomerPaymentRequest;
import com.example.backend.dtos.payment.CustomerPaymentResponse;
import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.CustomerPaymentTransactionService;
import com.example.backend.services.CustomerPaymentTransactionService.CreationResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(
        name = "Customer Payments",
        description = "API tạo yêu cầu thanh toán và tra cứu giao dịch thanh toán của khách hàng"
)
public class CustomerPaymentController {

    private final CustomerPaymentTransactionService paymentTransactionService;

    @PostMapping("/bookings/{bookingId}/payments")
    @Operation(summary = "Tạo yêu cầu thanh toán (cọc 20% hoặc 100%) cho đơn đặt sân đang giữ chỗ")
    public ResponseEntity<ApiSuccessResponse<CustomerPaymentResponse>> createBookingPayment(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,

            @PathVariable("bookingId")
            String bookingId,

            @Parameter(description = "Mã duy nhất chống gửi lặp yêu cầu thanh toán")
            @RequestHeader(value = "Idempotency-Key", required = false)
            String idempotencyKey,

            @RequestBody(required = false)
            CreateCustomerPaymentRequest request
    ) {
        CreationResult result = paymentTransactionService.createPayment(
                authorizationHeader,
                bookingId,
                idempotencyKey,
                request
        );

        HttpStatus status = result.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        String message = result.replayed()
                ? "Yêu cầu thanh toán đã được xử lý trước đó"
                : "Tạo yêu cầu thanh toán thành công. Giao dịch đang chờ xử lý và chưa ghi nhận thanh toán thực tế.";

        return ResponseEntity.status(status)
                .body(ApiSuccessResponse.success(message, result.payment()));
    }

    @GetMapping("/payments/{paymentId}")
    @Operation(summary = "Xem chi tiết một giao dịch thanh toán của khách hàng")
    public ResponseEntity<ApiSuccessResponse<CustomerPaymentResponse>> getMyPayment(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,

            @PathVariable("paymentId")
            String paymentId
    ) {
        CustomerPaymentResponse response = paymentTransactionService.getMyPayment(
                authorizationHeader,
                paymentId
        );
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy thông tin giao dịch thanh toán thành công", response)
        );
    }

    @GetMapping("/bookings/{bookingId}/payments")
    @Operation(summary = "Xem danh sách giao dịch thanh toán của một đơn đặt sân")
    public ResponseEntity<ApiSuccessResponse<List<CustomerPaymentResponse>>> getMyBookingPayments(
            @Parameter(hidden = true)
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,

            @PathVariable("bookingId")
            String bookingId
    ) {
        List<CustomerPaymentResponse> responses = paymentTransactionService.getMyBookingPayments(
                authorizationHeader,
                bookingId
        );
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Lấy danh sách giao dịch thanh toán thành công", responses)
        );
    }
}


package com.example.backend.controllers;

import com.example.backend.dtos.payment.CustomerPaymentResponse;
import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.CustomerPaymentTransactionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

import lombok.RequiredArgsConstructor;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/bookings")
@RequiredArgsConstructor
@Profile("demo & !prod & !production")
@ConditionalOnProperty(
        name = "sportbooking.payment.demo-enabled",
        havingValue = "true"
)
@Tag(
        name = "Customer Remaining Payment",
        description = "Thanh toán mô phỏng phần tiền còn lại"
)
public class CustomerRemainingPaymentController {

    private final CustomerPaymentTransactionService
            paymentTransactionService;

    @PostMapping("/{bookingId}/pay-remaining")
    @Operation(
            summary = "Thanh toán mô phỏng phần tiền còn lại"
    )
    public ResponseEntity<ApiSuccessResponse<CustomerPaymentResponse>>
            payRemaining(

            @Parameter(hidden = true)
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false
            )
            String authorizationHeader,

            @PathVariable("bookingId")
            String bookingId
    ) {
        CustomerPaymentResponse payment =
                paymentTransactionService.payRemaining(
                        authorizationHeader,
                        bookingId
                );

        return ResponseEntity.ok(
                ApiSuccessResponse.success(
                        "Thanh toán mô phỏng phần còn lại thành công",
                        payment
                )
        );
    }
}

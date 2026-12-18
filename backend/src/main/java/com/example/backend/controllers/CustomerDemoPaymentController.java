
package com.example.backend.controllers;

import com.example.backend.dtos.payment.CustomerPaymentResponse;
import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.CustomerPaymentTransactionService;

import lombok.RequiredArgsConstructor;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
@ConditionalOnProperty(
        name = "sportbooking.payment.demo-enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class CustomerDemoPaymentController {

    private final CustomerPaymentTransactionService
            paymentTransactionService;

    @PostMapping("/{paymentId}/simulate")
    public ResponseEntity<ApiSuccessResponse<CustomerPaymentResponse>>
            simulatePayment(

            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false
            )
            String authorizationHeader,

            @PathVariable("paymentId")
            String paymentId
    ) {

        CustomerPaymentResponse payment =
                paymentTransactionService.simulatePayment(
                        authorizationHeader,
                        paymentId
                );

        return ResponseEntity.ok(
                ApiSuccessResponse.success(
                        "Thanh toán mô phỏng thành công",
                        payment
                )
        );
    }
}

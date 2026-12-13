
package com.example.backend.controllers;

import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.CustomerPaymentTransactionService;
import com.example.backend.services.CustomerPaymentTransactionService.CancellationResult;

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
        name = "Customer Booking Cancellation",
        description = "Hủy đơn và hoàn tiền mô phỏng"
)
public class CustomerBookingCancellationController {

    private final CustomerPaymentTransactionService
            paymentTransactionService;

    public record CancelBookingRequest(
            String reason
    ) {}

    @RequestMapping(
            value = "/{bookingId}/cancel",
            method = {
                    RequestMethod.POST,
                    RequestMethod.PATCH
            }
    )
    @Operation(
            summary = "Hủy đơn đặt sân và hoàn tiền mô phỏng"
    )
    public ResponseEntity<ApiSuccessResponse<CancellationResult>>
            cancelBooking(

            @Parameter(hidden = true)
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false
            )
            String authorizationHeader,

            @PathVariable("bookingId")
            String bookingId,

            @RequestBody
            CancelBookingRequest request
    ) {

        CancellationResult result =
                paymentTransactionService.cancelBooking(
                        authorizationHeader,
                        bookingId,
                        request == null ? null : request.reason()
                );

        return ResponseEntity.ok(
                ApiSuccessResponse.success(
                        "Hủy đơn và hoàn tiền mô phỏng thành công",
                        result
                )
        );
    }
}

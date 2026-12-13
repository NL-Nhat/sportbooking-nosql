
package com.example.backend.controllers;

import com.example.backend.dtos.booking.CreateCustomerBookingRequest;
import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.services.CustomerBookingReservationService;
import com.example.backend.services.CustomerBookingReservationService.BookingView;
import java.util.List;
import com.example.backend.services.CustomerBookingReservationService.BookingHistoryItem;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/bookings")
@RequiredArgsConstructor
@Tag(
        name = "Customer Bookings",
        description = "API đặt sân dành cho khách hàng"
)
public class CustomerBookingController {

    private final CustomerBookingReservationService
            reservationService;

        @GetMapping("/me")
        @Operation(summary = "Xem lịch sử đặt sân của khách hàng")
        public ResponseEntity<ApiSuccessResponse<List<BookingHistoryItem>>>
        getMyBookings(

                @Parameter(hidden = true)
                @RequestHeader(
                        value = HttpHeaders.AUTHORIZATION,
                        required = false
                )
                String authorizationHeader,

                @RequestParam(value = "status", required = false)
                String status,

                @RequestParam(value = "keyword", required = false)
                String keyword,

                @RequestParam(value = "page", defaultValue = "0")
                int page,

                @RequestParam(value = "size", defaultValue = "10")
                int size,

                @RequestParam(
                        value = "sort",
                        defaultValue = "createdAt,desc"
                )
                String sort
        ) {
        var result = reservationService.getMyBookings(
                authorizationHeader,
                status,
                keyword,
                page,
                size,
                sort
        );

        return ResponseEntity.ok(
                ApiSuccessResponse.success(
                        "Lấy lịch sử đặt sân thành công",
                        result.data(),
                        result.meta()
                )
        );
        }

    @GetMapping("/{bookingId}")
    @Operation(summary = "Xem chi tiết đơn đặt sân của khách hàng")
    public ResponseEntity<ApiSuccessResponse<BookingView>>
    getMyBooking(

            @Parameter(hidden = true)
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false
            )
            String authorizationHeader,

            @PathVariable("bookingId")
            String bookingId
    ) {
        BookingView booking = reservationService.getMyBooking(
                authorizationHeader,
                bookingId
        );

        return ResponseEntity.ok(
                ApiSuccessResponse.success(
                        "Lấy chi tiết đơn đặt sân thành công",
                        booking
                )
        );
    }

    @PostMapping
    @Operation(
            summary = "Tạo đơn đặt sân và giữ chỗ trong 1 giờ"
    )
    public ResponseEntity<ApiSuccessResponse<BookingView>>
    createBooking(

            @Parameter(hidden = true)
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false
            )
            String authorizationHeader,

            @Parameter(
                    description = "Mã duy nhất của yêu cầu đặt sân"
            )
            @RequestHeader(
                    value = "Idempotency-Key",
                    required = false
            )
            String idempotencyKey,

            @RequestBody
            CreateCustomerBookingRequest request
    ) {

        var result = reservationService.createBooking(
                authorizationHeader,
                idempotencyKey,
                request
        );

        HttpStatus status = result.replayed()
                ? HttpStatus.OK
                : HttpStatus.CREATED;

        String message = result.replayed()
                ? "Yêu cầu đặt sân đã được xử lý trước đó"
                : "Tạo đơn đặt sân và giữ chỗ thành công";

        return ResponseEntity.status(status)
                .body(
                        ApiSuccessResponse.success(
                                message,
                                result.booking()
                        )
                );
    }
}

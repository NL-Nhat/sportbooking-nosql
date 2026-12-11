package com.example.backend.dtos.booking;

import java.util.List;

public record CreateCustomerBookingRequest(

        String courtId,

        List<BookingItemRequest> items,

        String paymentOption,

        String note

) {

    public record BookingItemRequest(

            String bookingDate,

            String startAt,

            String endAt

    ) {}
}
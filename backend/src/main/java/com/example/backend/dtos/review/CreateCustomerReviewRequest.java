package com.example.backend.dtos.review;

import java.util.List;

public record CreateCustomerReviewRequest(
        String bookingId,
        Integer rating,
        String content,
        List<String> images
) {}
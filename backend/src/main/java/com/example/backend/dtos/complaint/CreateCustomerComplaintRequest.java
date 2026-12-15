
package com.example.backend.dtos.complaint;

import java.util.List;

public record CreateCustomerComplaintRequest(
        String bookingId,
        String subject,
        String content,
        List<String> images
) {
}

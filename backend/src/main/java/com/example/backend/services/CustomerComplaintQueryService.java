
package com.example.backend.services;

import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.dtos.response.PageMeta;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Booking;
import com.example.backend.models.Complaint;
import com.example.backend.models.Facility;
import com.example.backend.models.User;
import com.example.backend.security.AuthHelper;

import com.fasterxml.jackson.annotation.JsonInclude;

import lombok.RequiredArgsConstructor;

import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CustomerComplaintQueryService {

    private final MongoTemplate mongoTemplate;

    private final AuthHelper authHelper;

    private static final Set<String> VALID_STATUSES = Set.of(
            "OPEN",
            "IN_PROGRESS",
            "RESOLVED",
            "REJECTED",
            "CLOSED"
    );

    // Du lieu phan hoi tra ve Frontend
    public record ResponseView(
            String content,
            Instant respondedAt
    ) {}

    // Ket qua xu ly cua Admin
    public record ResolutionView(
            String decision,
            String note,
            Instant resolvedAt
    ) {}

    // Du lieu khieu nai tra ve Frontend
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ComplaintView(
            String id,
            String bookingId,
            String bookingCode,
            String facilityId,
            String facilityName,
            String subject,
            String content,
            List<String> images,
            String status,
            ResponseView response,
            ResolutionView adminResolution,
            Instant createdAt,
            Instant updatedAt
    ) {}

    // Lay danh sach khieu nai cua toi
    public ApiSuccessResponse<List<ComplaintView>>
            getMyComplaints(
                    String authorizationHeader,
                    String status,
                    int page,
                    int size
            ) {

        User customer = authenticateCustomer(
                authorizationHeader
        );

        validatePagination(page, size);

        Criteria criteria = Criteria
                .where("userId")
                .is(customer.getId());

        // Loc theo trang thai
        String normalizedStatus = status == null
                ? "ALL"
                : status.trim().toUpperCase(Locale.ROOT);

        if (!normalizedStatus.isEmpty()
                && !"ALL".equals(normalizedStatus)) {

            if (!VALID_STATUSES.contains(normalizedStatus)) {

                throw new AppException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_STATUS",
                        "Trạng thái khiếu nại không hợp lệ"
                );
            }

            criteria.and("status").is(normalizedStatus);
        }

        Query query = Query.query(criteria);

        // Dem tong so khieu nai
        long total = mongoTemplate.count(
                query,
                Complaint.class
        );

        // Sap xep moi nhat va phan trang
        query.with(
                Sort.by(
                        Sort.Order.desc("createdAt"),
                        Sort.Order.desc("_id")
                )
        );

        query.skip((long) page * size);
        query.limit(size);

        List<Complaint> complaints = mongoTemplate.find(
                query,
                Complaint.class
        );

        List<ComplaintView> data = toViews(
                complaints,
                customer.getId()
        );

        return ApiSuccessResponse.success(
                "Lấy danh sách khiếu nại thành công",
                data,
                PageMeta.of(page, size, total)
        );
    }

    // Xem chi tiet khieu nai cua toi
    public ComplaintView getMyComplaintDetail(
            String authorizationHeader,
            String complaintId
    ) {

        User customer = authenticateCustomer(
                authorizationHeader
        );

        if (complaintId == null
                || !ObjectId.isValid(complaintId)) {

            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_COMPLAINT_ID",
                    "Mã khiếu nại không hợp lệ"
            );
        }

        String normalizedId = new ObjectId(
                complaintId
        ).toHexString();

        // Chi truy van khieu nai thuoc khach hang
        Query query = Query.query(
                Criteria.where("_id")
                        .is(normalizedId)
                        .and("userId")
                        .is(customer.getId())
        );

        Complaint complaint = mongoTemplate.findOne(
                query,
                Complaint.class
        );

        if (complaint == null) {

            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "COMPLAINT_NOT_FOUND",
                    "Không tìm thấy khiếu nại"
            );
        }

        return toViews(
                List.of(complaint),
                customer.getId()
        ).get(0);
    }

    // Chuyen du lieu MongoDB sang DTO
    private List<ComplaintView> toViews(
            List<Complaint> complaints,
            String customerId
    ) {

        List<String> bookingIds = complaints.stream()
                .map(Complaint::getBookingId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        List<String> facilityIds = complaints.stream()
                .map(Complaint::getFacilityId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Map<String, Booking> bookings = new HashMap<>();

        Map<String, Facility> facilities = new HashMap<>();

        // Lay thong tin booking theo nhom
        if (!bookingIds.isEmpty()) {

            Query bookingQuery = Query.query(
                    Criteria.where("_id")
                            .in(bookingIds)
                            .and("customerId")
                            .is(customerId)
            );

            bookingQuery.fields()
                    .include("bookingCode");

            mongoTemplate.find(
                    bookingQuery,
                    Booking.class
            ).forEach(booking ->
                    bookings.put(
                            booking.getId(),
                            booking
                    )
            );
        }

        // Lay thong tin co so theo nhom
        if (!facilityIds.isEmpty()) {

            Query facilityQuery = Query.query(
                    Criteria.where("_id")
                            .in(facilityIds)
            );

            facilityQuery.fields().include("name");

            mongoTemplate.find(
                    facilityQuery,
                    Facility.class
            ).forEach(facility ->
                    facilities.put(
                            facility.getId(),
                            facility
                    )
            );
        }

        return complaints.stream()
                .map(complaint -> {

                    Booking booking = bookings.get(
                            complaint.getBookingId()
                    );

                    Facility facility = facilities.get(
                            complaint.getFacilityId()
                    );

                    ResponseView response =
                            complaint.getResponse() == null
                                    ? null
                                    : new ResponseView(
                                        complaint.getResponse()
                                                .getContent(),
                                        complaint.getResponse()
                                                .getRespondedAt()
                                    );

                    ResolutionView resolution =
                            complaint.getAdminResolution() == null
                                    ? null
                                    : new ResolutionView(
                                        complaint.getAdminResolution()
                                                .getDecision(),
                                        complaint.getAdminResolution()
                                                .getNote(),
                                        complaint.getAdminResolution()
                                                .getResolvedAt()
                                    );

                    return new ComplaintView(

                            complaint.getId(),

                            complaint.getBookingId(),

                            booking == null
                                    ? null
                                    : booking.getBookingCode(),

                            complaint.getFacilityId(),

                            facility == null
                                    ? null
                                    : facility.getName(),

                            complaint.getSubject(),

                            complaint.getContent(),

                            complaint.getImages() == null
                                    ? List.of()
                                    : complaint.getImages(),

                            complaint.getStatus(),

                            response,

                            resolution,

                            complaint.getCreatedAt(),

                            complaint.getUpdatedAt()
                    );

                }).toList();
    }

    // Kiem tra quyen CUSTOMER
    private User authenticateCustomer(
            String authorizationHeader
    ) {

        User customer = authHelper.authenticateCustomer(
                authorizationHeader
        );

        if (customer.getRoles() == null
                || !customer.getRoles().contains("CUSTOMER")) {

            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN_CUSTOMER_ONLY",
                    "Chức năng chỉ dành cho khách hàng"
            );
        }

        return customer;
    }

    // Kiem tra tham so phan trang
    private void validatePagination(
            int page,
            int size
    ) {

        if (page < 0 || page > 100000
                || size < 1 || size > 100) {

            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PAGINATION",
                    "Thông tin phân trang không hợp lệ"
            );
        }
    }
}

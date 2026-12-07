package com.example.backend.services;

import com.example.backend.dtos.admin.AdminComplaintDto;
import com.example.backend.dtos.admin.AdminComplaintDto.BookingSummary;
import com.example.backend.dtos.admin.ResolveComplaintRequest;
import com.example.backend.dtos.booking.OwnerBookingDto.CustomerSummary;
import com.example.backend.dtos.booking.OwnerBookingDto.FacilitySummary;
import com.example.backend.dtos.response.ApiErrorResponse.FieldErrorDetail;
import com.example.backend.dtos.response.PageMeta;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Booking;
import com.example.backend.models.Complaint;
import com.example.backend.models.Facility;
import com.example.backend.models.User;
import com.example.backend.models.embedded.AdminResolution;
import com.example.backend.models.embedded.ComplaintResponse;
import com.example.backend.repositories.BookingRepository;
import com.example.backend.repositories.ComplaintRepository;
import com.example.backend.repositories.FacilityRepository;
import com.example.backend.repositories.UserRepository;
import com.example.backend.security.AuthHelper;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminComplaintService {

    private static final Set<String> VALID_RESOLVE_STATUSES = Set.of("IN_PROGRESS", "RESOLVED", "REJECTED", "CLOSED");

    private final ComplaintRepository complaintRepository;
    private final UserRepository userRepository;
    private final FacilityRepository facilityRepository;
    private final BookingRepository bookingRepository;
    private final NotificationService notificationService;
    private final AuthHelper authHelper;

    @Data
    @AllArgsConstructor
    public static class PagedAdminComplaints {
        private List<AdminComplaintDto> items;
        private PageMeta meta;
    }

    public PagedAdminComplaints getComplaints(
            String authorizationHeader,
            String status,
            String keyword,
            int page,
            int size
    ) {
        authHelper.authenticateAdmin(authorizationHeader);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        String normalizedStatus = status != null ? status.trim().toUpperCase(Locale.ROOT) : "";
        List<Complaint> complaints = (!normalizedStatus.isEmpty() && !"ALL".equals(normalizedStatus))
                ? complaintRepository.findByStatusOrderByCreatedAtDesc(normalizedStatus)
                : complaintRepository.findAllByOrderByCreatedAtDesc();

        if (complaints.isEmpty()) {
            return new PagedAdminComplaints(Collections.emptyList(), PageMeta.of(safePage, safeSize, 0));
        }

        Set<String> userIds = new LinkedHashSet<>();
        Set<String> facilityIds = new LinkedHashSet<>();
        Set<String> bookingIds = new LinkedHashSet<>();
        for (Complaint c : complaints) {
            if (c.getUserId() != null) userIds.add(c.getUserId());
            if (c.getResponse() != null && c.getResponse().getRespondedBy() != null) userIds.add(c.getResponse().getRespondedBy());
            if (c.getAdminResolution() != null && c.getAdminResolution().getResolvedBy() != null) userIds.add(c.getAdminResolution().getResolvedBy());
            if (c.getFacilityId() != null) facilityIds.add(c.getFacilityId());
            if (c.getBookingId() != null) bookingIds.add(c.getBookingId());
        }

        Map<String, User> usersById = new HashMap<>();
        if (!userIds.isEmpty()) {
            for (User u : userRepository.findAllById(userIds)) {
                if (u.getId() != null) usersById.put(u.getId(), u);
            }
        }

        Map<String, Facility> facilitiesById = new HashMap<>();
        if (!facilityIds.isEmpty()) {
            for (Facility f : facilityRepository.findAllById(facilityIds)) {
                if (f.getId() != null) facilitiesById.put(f.getId(), f);
            }
        }

        Map<String, Booking> bookingsById = new HashMap<>();
        if (!bookingIds.isEmpty()) {
            for (Booking b : bookingRepository.findAllById(bookingIds)) {
                if (b.getId() != null) bookingsById.put(b.getId(), b);
            }
        }

        String normalizedKeyword = keyword != null ? keyword.trim().toLowerCase(Locale.ROOT) : "";
        if (!normalizedKeyword.isEmpty()) {
            complaints = complaints.stream()
                    .filter(c -> matchesKeyword(
                            c,
                            usersById.get(c.getUserId()),
                            facilitiesById.get(c.getFacilityId()),
                            bookingsById.get(c.getBookingId()),
                            normalizedKeyword
                    ))
                    .collect(Collectors.toList());
        }

        long total = complaints.size();
        int fromIndex = Math.min(safePage * safeSize, complaints.size());
        int toIndex = Math.min(fromIndex + safeSize, complaints.size());

        List<AdminComplaintDto> items = new ArrayList<>();
        if (fromIndex < toIndex) {
            for (Complaint c : complaints.subList(fromIndex, toIndex)) {
                User responder = c.getResponse() != null ? usersById.get(c.getResponse().getRespondedBy()) : null;
                User resolver = c.getAdminResolution() != null ? usersById.get(c.getAdminResolution().getResolvedBy()) : null;
                items.add(toDto(
                        c,
                        usersById.get(c.getUserId()),
                        facilitiesById.get(c.getFacilityId()),
                        bookingsById.get(c.getBookingId()),
                        responder,
                        resolver
                ));
            }
        }

        return new PagedAdminComplaints(items, PageMeta.of(safePage, safeSize, total));
    }

    public AdminComplaintDto getComplaintDetail(String authorizationHeader, String complaintId) {
        authHelper.authenticateAdmin(authorizationHeader);
        Complaint complaint = findComplaintOrThrow(complaintId);
        return enrichSingleComplaint(complaint);
    }

    public AdminComplaintDto resolveComplaint(
            String authorizationHeader,
            String complaintId,
            ResolveComplaintRequest request
    ) {
        User admin = authHelper.authenticateAdmin(authorizationHeader);
        Complaint complaint = findComplaintOrThrow(complaintId);

        if (request == null) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu xử lý khiếu nại không được để trống");
        }

        String targetStatus = request.getStatus() != null && !request.getStatus().isBlank()
                ? request.getStatus().trim().toUpperCase(Locale.ROOT)
                : "RESOLVED";

        if (!VALID_RESOLVE_STATUSES.contains(targetStatus)) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_STATUS",
                    "Trạng thái xử lý khiếu nại phải là IN_PROGRESS, RESOLVED, REJECTED hoặc CLOSED",
                    Collections.singletonList(new FieldErrorDetail("status", "INVALID_VALUE", "Trạng thái không hợp lệ"))
            );
        }

        String note = request.resolveNote();
        if (note.isEmpty()) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Vui lòng nhập nội dung phản hồi / kết luận xử lý khiếu nại",
                    Collections.singletonList(new FieldErrorDetail("note", "REQUIRED", "Nội dung kết luận không được để trống"))
            );
        }
        if (note.length() > 2000) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Nội dung kết luận tối đa 2000 ký tự",
                    Collections.singletonList(new FieldErrorDetail("note", "INVALID_LENGTH", "Nội dung tối đa 2000 ký tự"))
            );
        }

        String decision = (request.getDecision() != null && !request.getDecision().isBlank())
                ? request.getDecision().trim()
                : defaultDecisionLabel(targetStatus);

        Instant now = Instant.now();
        complaint.setAdminResolution(AdminResolution.builder()
                .resolvedBy(admin.getId())
                .decision(decision)
                .note(note)
                .resolvedAt(now)
                .build());
        complaint.setResponse(ComplaintResponse.builder()
                .content(note)
                .respondedBy(admin.getId())
                .respondedAt(now)
                .build());
        complaint.setStatus(targetStatus);
        complaint.setUpdatedAt(now);

        Complaint saved = complaintRepository.save(complaint);

        // Thông báo cho khách hàng gửi khiếu nại
        if (saved.getUserId() != null) {
            notificationService.createNotification(
                    saved.getUserId(),
                    "COMPLAINT",
                    "Cập nhật xử lý khiếu nại: " + saved.getSubject(),
                    "Quản trị viên đã cập nhật khiếu nại sang trạng thái " + targetStatus + ". Kết luận: " + note,
                    "COMPLAINT",
                    saved.getId()
            );
        }

        // Thông báo cho Chủ sân nếu có liên quan cơ sở
        if (saved.getFacilityId() != null) {
            facilityRepository.findById(saved.getFacilityId()).ifPresent(fac -> {
                if (fac.getOwnerId() != null) {
                    notificationService.createNotification(
                            fac.getOwnerId(),
                            "COMPLAINT",
                            "Kết quả phân xử khiếu nại tại " + fac.getName(),
                            "Khiếu nại \"" + saved.getSubject() + "\" đã được Admin cập nhật trạng thái " + targetStatus + ".",
                            "COMPLAINT",
                            saved.getId()
                    );
                }
            });
        }

        return enrichSingleComplaint(saved);
    }

    private AdminComplaintDto enrichSingleComplaint(Complaint complaint) {
        User customer = complaint.getUserId() != null ? userRepository.findById(complaint.getUserId()).orElse(null) : null;
        Facility facility = complaint.getFacilityId() != null ? facilityRepository.findById(complaint.getFacilityId()).orElse(null) : null;
        Booking booking = complaint.getBookingId() != null ? bookingRepository.findById(complaint.getBookingId()).orElse(null) : null;
        User responder = (complaint.getResponse() != null && complaint.getResponse().getRespondedBy() != null)
                ? userRepository.findById(complaint.getResponse().getRespondedBy()).orElse(null)
                : null;
        User resolver = (complaint.getAdminResolution() != null && complaint.getAdminResolution().getResolvedBy() != null)
                ? userRepository.findById(complaint.getAdminResolution().getResolvedBy()).orElse(null)
                : null;

        return toDto(complaint, customer, facility, booking, responder, resolver);
    }

    private Complaint findComplaintOrThrow(String complaintId) {
        if (complaintId == null || complaintId.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_COMPLAINT_ID", "Mã khiếu nại không hợp lệ");
        }
        return complaintRepository.findById(complaintId.trim())
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "COMPLAINT_NOT_FOUND",
                        "Không tìm thấy khiếu nại"
                ));
    }

    private String defaultDecisionLabel(String status) {
        return switch (status) {
            case "RESOLVED" -> "Chấp thuận và giải quyết khiếu nại";
            case "REJECTED" -> "Từ chối / Bác bỏ khiếu nại";
            case "CLOSED" -> "Đóng hồ sơ khiếu nại";
            default -> "Đang xác minh và xử lý";
        };
    }

    private boolean matchesKeyword(Complaint c, User user, Facility facility, Booking booking, String keyword) {
        if (c.getSubject() != null && c.getSubject().toLowerCase(Locale.ROOT).contains(keyword)) return true;
        if (c.getContent() != null && c.getContent().toLowerCase(Locale.ROOT).contains(keyword)) return true;
        if (user != null && user.getFullName() != null && user.getFullName().toLowerCase(Locale.ROOT).contains(keyword)) return true;
        if (facility != null && facility.getName() != null && facility.getName().toLowerCase(Locale.ROOT).contains(keyword)) return true;
        if (booking != null && booking.getBookingCode() != null && booking.getBookingCode().toLowerCase(Locale.ROOT).contains(keyword)) return true;
        return false;
    }

    private AdminComplaintDto toDto(
            Complaint c,
            User customer,
            Facility facility,
            Booking booking,
            User responder,
            User resolver
    ) {
        BookingSummary bookingSummary = null;
        if (booking != null) {
            String firstDate = (booking.getItems() != null && !booking.getItems().isEmpty())
                    ? booking.getItems().get(0).getBookingDate()
                    : null;
            bookingSummary = BookingSummary.builder()
                    .id(booking.getId())
                    .mongoId(booking.getId())
                    .bookingCode(booking.getBookingCode())
                    .bookingDate(firstDate)
                    .status(booking.getStatus())
                    .build();
        }

        FacilitySummary facilitySummary = facility != null
                ? FacilitySummary.builder()
                        .id(facility.getId())
                        .mongoId(facility.getId())
                        .name(facility.getName())
                        .build()
                : null;

        return AdminComplaintDto.builder()
                .id(c.getId())
                .mongoId(c.getId())
                .userId(c.getUserId())
                .user(toUserSummary(customer))
                .bookingId(c.getBookingId())
                .booking(bookingSummary)
                .facilityId(c.getFacilityId())
                .facility(facilitySummary)
                .subject(c.getSubject())
                .content(c.getContent())
                .images(c.getImages() != null ? c.getImages() : Collections.emptyList())
                .response(c.getResponse())
                .responder(toUserSummary(responder))
                .adminResolution(c.getAdminResolution())
                .resolver(toUserSummary(resolver))
                .status(c.getStatus())
                .createdAt(c.getCreatedAt())
                .updatedAt(c.getUpdatedAt())
                .build();
    }

    private CustomerSummary toUserSummary(User user) {
        if (user == null) {
            return null;
        }
        return CustomerSummary.builder()
                .id(user.getId())
                .mongoId(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .avatar(user.getAvatar())
                .build();
    }
}

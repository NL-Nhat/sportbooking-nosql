package com.example.backend.services;

import com.example.backend.dtos.booking.OwnerBookingDto;
import com.example.backend.dtos.dashboard.OwnerDashboardSummaryDto;
import com.example.backend.dtos.dashboard.OwnerDashboardSummaryDto.MonthlyRevenueItemDto;
import com.example.backend.dtos.dashboard.OwnerRevenueResponseDto;
import com.example.backend.dtos.dashboard.OwnerRevenueResponseDto.CourtRevenueItemDto;
import com.example.backend.dtos.dashboard.OwnerRevenueResponseDto.FacilityRevenueItemDto;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Booking;
import com.example.backend.models.Court;
import com.example.backend.models.Facility;
import com.example.backend.models.Payment;
import com.example.backend.models.User;
import com.example.backend.models.embedded.BookingItem;
import com.example.backend.models.embedded.PriceDetails;
import com.example.backend.repositories.BookingRepository;
import com.example.backend.repositories.CourtRepository;
import com.example.backend.repositories.FacilityRepository;
import com.example.backend.repositories.PaymentRepository;
import com.example.backend.repositories.UserRepository;
import com.example.backend.security.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class OwnerDashboardService {

    private static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter HH_MM_FORMATTER = DateTimeFormatter.ofPattern("HH:mm").withZone(DEFAULT_ZONE);

    private final FacilityRepository facilityRepository;
    private final CourtRepository courtRepository;
    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final JwtUtil jwtUtil;

    public OwnerRevenueResponseDto getOwnerRevenue(
            String authorizationHeader,
            String from,
            String to,
            String facilityId
    ) {
        User owner = authenticateOwner(authorizationHeader);

        List<Facility> ownedFacilities = facilityRepository.findByOwnerIdOrderByCreatedAtDesc(owner.getId());
        if (ownedFacilities.isEmpty()) {
            return OwnerRevenueResponseDto.builder()
                    .from(from)
                    .to(to)
                    .facilityId(facilityId)
                    .totalPaidAmount(BigDecimal.ZERO)
                    .totalDepositCollected(BigDecimal.ZERO)
                    .totalRemainingAmount(BigDecimal.ZERO)
                    .totalRefundAmount(BigDecimal.ZERO)
                    .averageOrderAmount(BigDecimal.ZERO)
                    .paidBookingCount(0)
                    .refundedBookingCount(0)
                    .totalBookingCount(0)
                    .facilityBreakdown(Collections.emptyList())
                    .courtBreakdown(Collections.emptyList())
                    .transactions(Collections.emptyList())
                    .build();
        }

        Map<String, Facility> facilitiesById = new HashMap<>();
        for (Facility facility : ownedFacilities) {
            if (facility.getId() != null) {
                facilitiesById.put(facility.getId(), facility);
            }
        }

        String normalizedFacilityId = facilityId != null ? facilityId.trim() : "";
        Set<String> targetFacilityIds;
        if (!normalizedFacilityId.isEmpty()) {
            if (!facilitiesById.containsKey(normalizedFacilityId)) {
                throw new AppException(
                        HttpStatus.NOT_FOUND,
                        "FACILITY_NOT_FOUND",
                        "Không tìm thấy cơ sở thể thao thuộc quyền sở hữu của bạn"
                );
            }
            targetFacilityIds = Collections.singleton(normalizedFacilityId);
        } else {
            targetFacilityIds = facilitiesById.keySet();
        }

        List<Booking> bookings = bookingRepository.findByFacilityIdInOrderByCreatedAtDesc(targetFacilityIds);
        String fromDate = from != null && !from.trim().isEmpty() ? from.trim() : null;
        String toDate = to != null && !to.trim().isEmpty() ? to.trim() : null;

        if (fromDate != null || toDate != null) {
            List<Booking> dateFiltered = new ArrayList<>();
            for (Booking booking : bookings) {
                String bDate = extractPrimaryBookingDate(booking);
                if (bDate == null) {
                    continue;
                }
                if (fromDate != null && bDate.compareTo(fromDate) < 0) {
                    continue;
                }
                if (toDate != null && bDate.compareTo(toDate) > 0) {
                    continue;
                }
                dateFiltered.add(booking);
            }
            bookings = dateFiltered;
        }

        Set<String> customerIds = new LinkedHashSet<>();
        Set<String> courtIds = new LinkedHashSet<>();
        List<String> bookingIds = new ArrayList<>(bookings.size());

        for (Booking booking : bookings) {
            if (booking.getId() != null) {
                bookingIds.add(booking.getId());
            }
            if (booking.getCustomerId() != null) {
                customerIds.add(booking.getCustomerId());
            }
            if (booking.getCourtId() != null) {
                courtIds.add(booking.getCourtId());
            }
        }

        Map<String, User> customersById = new HashMap<>();
        if (!customerIds.isEmpty()) {
            for (User customer : userRepository.findAllById(customerIds)) {
                if (customer.getId() != null) {
                    customersById.put(customer.getId(), customer);
                }
            }
        }

        Map<String, Court> courtsById = new HashMap<>();
        for (Court court : courtRepository.findByFacilityIdIn(targetFacilityIds)) {
            if (court.getId() != null) {
                courtsById.put(court.getId(), court);
            }
        }

        Map<String, List<Payment>> paymentsByBookingId = new HashMap<>();
        if (!bookingIds.isEmpty()) {
            for (Payment payment : paymentRepository.findByBookingIdInOrderByCreatedAtDesc(bookingIds)) {
                if (payment.getBookingId() != null) {
                    paymentsByBookingId
                            .computeIfAbsent(payment.getBookingId(), k -> new ArrayList<>())
                            .add(payment);
                }
            }
        }

        BigDecimal totalPaidAmount = BigDecimal.ZERO;
        BigDecimal totalDepositCollected = BigDecimal.ZERO;
        BigDecimal totalRemainingAmount = BigDecimal.ZERO;
        BigDecimal totalRefundAmount = BigDecimal.ZERO;
        int paidBookingCount = 0;
        int refundedBookingCount = 0;

        Map<String, FacilityRevenueItemDto> facilityAggMap = new HashMap<>();
        for (String facId : targetFacilityIds) {
            Facility fac = facilitiesById.get(facId);
            facilityAggMap.put(facId, FacilityRevenueItemDto.builder()
                    .facilityId(facId)
                    .facilityName(fac != null ? fac.getName() : "Cơ sở thể thao")
                    .bookingCount(0)
                    .paidAmount(BigDecimal.ZERO)
                    .remainingAmount(BigDecimal.ZERO)
                    .refundAmount(BigDecimal.ZERO)
                    .build());
        }

        Map<String, CourtRevenueItemDto> courtAggMap = new HashMap<>();
        for (Court court : courtsById.values()) {
            Facility fac = facilitiesById.get(court.getFacilityId());
            courtAggMap.put(court.getId(), CourtRevenueItemDto.builder()
                    .courtId(court.getId())
                    .courtName(court.getName())
                    .facilityId(court.getFacilityId())
                    .facilityName(fac != null ? fac.getName() : null)
                    .bookingCount(0)
                    .paidAmount(BigDecimal.ZERO)
                    .remainingAmount(BigDecimal.ZERO)
                    .build());
        }

        List<OwnerBookingDto> transactionDtos = new ArrayList<>(bookings.size());

        for (Booking booking : bookings) {
            PriceDetails pd = booking.getPriceDetails();
            BigDecimal paid = pd != null && pd.getPaidAmount() != null ? pd.getPaidAmount() : BigDecimal.ZERO;
            BigDecimal deposit = pd != null && pd.getDepositRequired() != null ? pd.getDepositRequired() : BigDecimal.ZERO;
            BigDecimal remaining = pd != null && pd.getRemainingAmount() != null ? pd.getRemainingAmount() : BigDecimal.ZERO;
            String payStatus = booking.getPaymentStatus() != null ? booking.getPaymentStatus() : "";

            boolean isPaidOrDeposit = "PAID".equalsIgnoreCase(payStatus) || "DEPOSIT_PAID".equalsIgnoreCase(payStatus);
            boolean isRefunded = "REFUNDED".equalsIgnoreCase(payStatus)
                    || "PARTIALLY_REFUNDED".equalsIgnoreCase(payStatus)
                    || "REFUND_PENDING".equalsIgnoreCase(payStatus);

            if (isPaidOrDeposit) {
                paidBookingCount++;
                totalPaidAmount = totalPaidAmount.add(paid);
                if ("DEPOSIT_PAID".equalsIgnoreCase(payStatus)) {
                    totalDepositCollected = totalDepositCollected.add(paid);
                } else if ("DEPOSIT_20_PERCENT".equalsIgnoreCase(booking.getPaymentOption())) {
                    totalDepositCollected = totalDepositCollected.add(deposit);
                }
                if (!"CANCELLED".equalsIgnoreCase(booking.getStatus())
                        && !"EXPIRED".equalsIgnoreCase(booking.getStatus())) {
                    totalRemainingAmount = totalRemainingAmount.add(remaining);
                }
            } else if (isRefunded) {
                refundedBookingCount++;
                BigDecimal refundVal = paid.compareTo(BigDecimal.ZERO) > 0 ? paid : deposit;
                totalRefundAmount = totalRefundAmount.add(refundVal);
            }

            FacilityRevenueItemDto facItem = facilityAggMap.get(booking.getFacilityId());
            if (facItem != null) {
                facItem.setBookingCount(facItem.getBookingCount() + 1);
                if (isPaidOrDeposit) {
                    facItem.setPaidAmount(facItem.getPaidAmount().add(paid));
                    facItem.setRemainingAmount(facItem.getRemainingAmount().add(remaining));
                } else if (isRefunded) {
                    BigDecimal refundVal = paid.compareTo(BigDecimal.ZERO) > 0 ? paid : deposit;
                    facItem.setRefundAmount(facItem.getRefundAmount().add(refundVal));
                }
            }

            CourtRevenueItemDto courtItem = courtAggMap.get(booking.getCourtId());
            if (courtItem != null) {
                courtItem.setBookingCount(courtItem.getBookingCount() + 1);
                if (isPaidOrDeposit) {
                    courtItem.setPaidAmount(courtItem.getPaidAmount().add(paid));
                    courtItem.setRemainingAmount(courtItem.getRemainingAmount().add(remaining));
                }
            }

            User customer = customersById.get(booking.getCustomerId());
            Facility facility = facilitiesById.get(booking.getFacilityId());
            Court court = courtsById.get(booking.getCourtId());
            List<Payment> payments = paymentsByBookingId.getOrDefault(booking.getId(), Collections.emptyList());

            transactionDtos.add(toBookingDto(booking, customer, facility, court, payments));
        }

        BigDecimal averageOrderAmount = paidBookingCount > 0
                ? totalPaidAmount.divide(BigDecimal.valueOf(paidBookingCount), 0, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        List<FacilityRevenueItemDto> facilityBreakdown = new ArrayList<>(facilityAggMap.values());
        facilityBreakdown.sort(Comparator.comparing(FacilityRevenueItemDto::getPaidAmount).reversed());

        List<CourtRevenueItemDto> courtBreakdown = new ArrayList<>(courtAggMap.values());
        courtBreakdown.sort(Comparator.comparing(CourtRevenueItemDto::getPaidAmount).reversed());

        return OwnerRevenueResponseDto.builder()
                .from(fromDate)
                .to(toDate)
                .facilityId(normalizedFacilityId.isEmpty() ? null : normalizedFacilityId)
                .totalPaidAmount(totalPaidAmount)
                .totalDepositCollected(totalDepositCollected)
                .totalRemainingAmount(totalRemainingAmount)
                .totalRefundAmount(totalRefundAmount)
                .averageOrderAmount(averageOrderAmount)
                .paidBookingCount(paidBookingCount)
                .refundedBookingCount(refundedBookingCount)
                .totalBookingCount(bookings.size())
                .facilityBreakdown(facilityBreakdown)
                .courtBreakdown(courtBreakdown)
                .transactions(transactionDtos)
                .build();
    }

    public OwnerDashboardSummaryDto getOwnerDashboardSummary(String authorizationHeader) {
        User owner = authenticateOwner(authorizationHeader);

        List<Facility> ownedFacilities = facilityRepository.findByOwnerIdOrderByCreatedAtDesc(owner.getId());
        YearMonth currentYm = YearMonth.now(DEFAULT_ZONE);
        List<YearMonth> lastFourMonths = List.of(
                currentYm.minusMonths(3),
                currentYm.minusMonths(2),
                currentYm.minusMonths(1),
                currentYm
        );

        Map<YearMonth, BigDecimal> revenueByMonth = new LinkedHashMap<>();
        for (YearMonth ym : lastFourMonths) {
            revenueByMonth.put(ym, BigDecimal.ZERO);
        }

        if (ownedFacilities.isEmpty()) {
            List<MonthlyRevenueItemDto> emptyMonthly = buildMonthlyRevenueItems(revenueByMonth, currentYm);
            return OwnerDashboardSummaryDto.builder()
                    .totalPaidRevenue(BigDecimal.ZERO)
                    .currentMonthRevenue(BigDecimal.ZERO)
                    .totalRemainingRevenue(BigDecimal.ZERO)
                    .totalBookings(0)
                    .pendingPaymentBookings(0)
                    .confirmedBookings(0)
                    .completedBookings(0)
                    .todayBookingsCount(0)
                    .totalFacilities(0)
                    .approvedFacilities(0)
                    .totalCourts(0)
                    .availableCourts(0)
                    .monthlyRevenue(emptyMonthly)
                    .recentBookings(Collections.emptyList())
                    .build();
        }

        Map<String, Facility> facilitiesById = new HashMap<>();
        int approvedFacilities = 0;
        for (Facility facility : ownedFacilities) {
            if (facility.getId() != null) {
                facilitiesById.put(facility.getId(), facility);
            }
            if ("APPROVED".equalsIgnoreCase(facility.getStatus())) {
                approvedFacilities++;
            }
        }

        List<Court> ownedCourts = courtRepository.findByFacilityIdIn(facilitiesById.keySet());
        Map<String, Court> courtsById = new HashMap<>();
        int availableCourts = 0;
        for (Court court : ownedCourts) {
            if (court.getId() != null) {
                courtsById.put(court.getId(), court);
            }
            if ("AVAILABLE".equalsIgnoreCase(court.getStatus())) {
                availableCourts++;
            }
        }

        List<Booking> bookings = bookingRepository.findByFacilityIdInOrderByCreatedAtDesc(facilitiesById.keySet());
        String todayStr = LocalDate.now(DEFAULT_ZONE).toString();

        BigDecimal totalPaidRevenue = BigDecimal.ZERO;
        BigDecimal totalRemainingRevenue = BigDecimal.ZERO;
        int pendingPaymentBookings = 0;
        int confirmedBookings = 0;
        int completedBookings = 0;
        int todayBookingsCount = 0;

        for (Booking booking : bookings) {
            String status = booking.getStatus() != null ? booking.getStatus() : "";
            String payStatus = booking.getPaymentStatus() != null ? booking.getPaymentStatus() : "";

            if ("PENDING_PAYMENT".equalsIgnoreCase(status)) {
                pendingPaymentBookings++;
            } else if ("CONFIRMED".equalsIgnoreCase(status)) {
                confirmedBookings++;
            } else if ("COMPLETED".equalsIgnoreCase(status)) {
                completedBookings++;
            }

            String bDate = extractPrimaryBookingDate(booking);
            if (todayStr.equals(bDate) && !"CANCELLED".equalsIgnoreCase(status) && !"EXPIRED".equalsIgnoreCase(status)) {
                todayBookingsCount++;
            }

            PriceDetails pd = booking.getPriceDetails();
            BigDecimal paid = pd != null && pd.getPaidAmount() != null ? pd.getPaidAmount() : BigDecimal.ZERO;
            BigDecimal remaining = pd != null && pd.getRemainingAmount() != null ? pd.getRemainingAmount() : BigDecimal.ZERO;

            if ("PAID".equalsIgnoreCase(payStatus) || "DEPOSIT_PAID".equalsIgnoreCase(payStatus)) {
                totalPaidRevenue = totalPaidRevenue.add(paid);
                if (!"CANCELLED".equalsIgnoreCase(status) && !"EXPIRED".equalsIgnoreCase(status)) {
                    totalRemainingRevenue = totalRemainingRevenue.add(remaining);
                }
                if (bDate != null && bDate.length() >= 7) {
                    try {
                        YearMonth ym = YearMonth.parse(bDate.substring(0, 7));
                        if (revenueByMonth.containsKey(ym)) {
                            revenueByMonth.put(ym, revenueByMonth.get(ym).add(paid));
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
        }

        List<Booking> topRecent = bookings.size() > 8 ? bookings.subList(0, 8) : bookings;
        Set<String> customerIds = new LinkedHashSet<>();
        for (Booking b : topRecent) {
            if (b.getCustomerId() != null) {
                customerIds.add(b.getCustomerId());
            }
        }

        Map<String, User> customersById = new HashMap<>();
        if (!customerIds.isEmpty()) {
            for (User customer : userRepository.findAllById(customerIds)) {
                if (customer.getId() != null) {
                    customersById.put(customer.getId(), customer);
                }
            }
        }

        List<OwnerBookingDto> recentBookingDtos = new ArrayList<>(topRecent.size());
        for (Booking b : topRecent) {
            User customer = customersById.get(b.getCustomerId());
            Facility facility = facilitiesById.get(b.getFacilityId());
            Court court = courtsById.get(b.getCourtId());
            recentBookingDtos.add(toBookingDto(b, customer, facility, court, Collections.emptyList()));
        }

        List<MonthlyRevenueItemDto> monthlyRevenueItems = buildMonthlyRevenueItems(revenueByMonth, currentYm);
        BigDecimal currentMonthRevenue = revenueByMonth.getOrDefault(currentYm, BigDecimal.ZERO);

        return OwnerDashboardSummaryDto.builder()
                .totalPaidRevenue(totalPaidRevenue)
                .currentMonthRevenue(currentMonthRevenue)
                .totalRemainingRevenue(totalRemainingRevenue)
                .totalBookings(bookings.size())
                .pendingPaymentBookings(pendingPaymentBookings)
                .confirmedBookings(confirmedBookings)
                .completedBookings(completedBookings)
                .todayBookingsCount(todayBookingsCount)
                .totalFacilities(ownedFacilities.size())
                .approvedFacilities(approvedFacilities)
                .totalCourts(ownedCourts.size())
                .availableCourts(availableCourts)
                .monthlyRevenue(monthlyRevenueItems)
                .recentBookings(recentBookingDtos)
                .build();
    }

    private List<MonthlyRevenueItemDto> buildMonthlyRevenueItems(
            Map<YearMonth, BigDecimal> revenueByMonth,
            YearMonth currentYm
    ) {
        List<MonthlyRevenueItemDto> list = new ArrayList<>(revenueByMonth.size());
        for (Map.Entry<YearMonth, BigDecimal> entry : revenueByMonth.entrySet()) {
            YearMonth ym = entry.getKey();
            String label = "T" + ym.getMonthValue() + (ym.equals(currentYm) ? " (Hiện tại)" : "");
            list.add(MonthlyRevenueItemDto.builder()
                    .month(label)
                    .yearMonth(ym.toString())
                    .amount(entry.getValue())
                    .build());
        }
        return list;
    }

    private String extractPrimaryBookingDate(Booking booking) {
        if (booking.getItems() != null && !booking.getItems().isEmpty()) {
            BookingItem first = booking.getItems().get(0);
            if (first != null && first.getBookingDate() != null) {
                return first.getBookingDate();
            }
        }
        if (booking.getCreatedAt() != null) {
            return booking.getCreatedAt().atZone(DEFAULT_ZONE).toLocalDate().toString();
        }
        return null;
    }

    private OwnerBookingDto toBookingDto(
            Booking booking,
            User customer,
            Facility facility,
            Court court,
            List<Payment> payments
    ) {
        List<BookingItem> items = booking.getItems() != null ? booking.getItems() : Collections.emptyList();
        String primaryBookingDate = extractPrimaryBookingDate(booking);

        List<String> timeSlotRanges = new ArrayList<>(items.size());
        for (BookingItem item : items) {
            if (item != null && item.getStartAt() != null && item.getEndAt() != null) {
                timeSlotRanges.add(
                        HH_MM_FORMATTER.format(item.getStartAt()) + " - " + HH_MM_FORMATTER.format(item.getEndAt())
                );
            }
        }

        OwnerBookingDto.CustomerSummary customerSummary = customer != null
                ? OwnerBookingDto.CustomerSummary.builder()
                        .id(customer.getId())
                        .mongoId(customer.getId())
                        .fullName(customer.getFullName())
                        .email(customer.getEmail())
                        .phone(customer.getPhone())
                        .avatar(customer.getAvatar())
                        .build()
                : null;

        OwnerBookingDto.FacilitySummary facilitySummary = facility != null
                ? OwnerBookingDto.FacilitySummary.builder()
                        .id(facility.getId())
                        .mongoId(facility.getId())
                        .name(facility.getName())
                        .build()
                : null;

        OwnerBookingDto.CourtSummary courtSummary = court != null
                ? OwnerBookingDto.CourtSummary.builder()
                        .id(court.getId())
                        .mongoId(court.getId())
                        .name(court.getName())
                        .build()
                : null;

        return OwnerBookingDto.builder()
                .id(booking.getId())
                .mongoId(booking.getId())
                .bookingCode(booking.getBookingCode())
                .customerId(booking.getCustomerId())
                .customer(customerSummary)
                .facilityId(booking.getFacilityId())
                .facility(facilitySummary)
                .courtId(booking.getCourtId())
                .court(courtSummary)
                .bookingDate(primaryBookingDate)
                .items(items)
                .timeSlotRanges(timeSlotRanges)
                .totalDurationMinutes(booking.getTotalDurationMinutes())
                .priceDetails(booking.getPriceDetails())
                .paymentOption(booking.getPaymentOption())
                .status(booking.getStatus())
                .paymentStatus(booking.getPaymentStatus())
                .holdExpiresAt(booking.getHoldExpiresAt())
                .cancellationDeadline(booking.getCancellationDeadline())
                .cancelledAt(booking.getCancelledAt())
                .cancelReason(booking.getCancelReason())
                .cancelledBy(booking.getCancelledBy())
                .completedAt(booking.getCompletedAt())
                .note(booking.getNote())
                .payments(payments != null ? payments : Collections.emptyList())
                .createdAt(booking.getCreatedAt())
                .updatedAt(booking.getUpdatedAt())
                .build();
    }

    private User authenticateOwner(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "UNAUTHORIZED",
                    "Vui lòng đăng nhập để tiếp tục"
            );
        }

        String accessToken = authorizationHeader.substring(7).trim();
        String userId = jwtUtil.extractUserId(accessToken);
        if (userId == null || userId.isBlank()) {
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_ACCESS_TOKEN",
                    "Access token không hợp lệ hoặc đã hết hạn"
            );
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AppException(
                        HttpStatus.UNAUTHORIZED,
                        "USER_NOT_FOUND",
                        "Không tìm thấy thông tin tài khoản"
                ));

        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_NOT_ACTIVE",
                    "Tài khoản của bạn đã bị khóa hoặc ngừng hoạt động"
            );
        }

        List<String> roles = user.getRoles() != null ? user.getRoles() : Collections.emptyList();
        if (!roles.contains("OWNER")) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN_OWNER_ONLY",
                    "Bạn không có quyền Chủ sân (OWNER) để truy cập tài nguyên này"
            );
        }

        return user;
    }
}


package com.example.backend.services;

import com.example.backend.exceptions.AppException;

import com.example.backend.models.Court;
import com.example.backend.models.OperatingHours;
import com.example.backend.models.PriceRule;
import com.example.backend.models.BlockedSlot;
import com.example.backend.models.BookingSlot;

import com.example.backend.models.embedded.TimeSlot;

import com.example.backend.repositories.CourtRepository;
import com.example.backend.repositories.FacilityRepository;
import com.example.backend.repositories.SportsCategoryRepository;
import com.example.backend.repositories.OperatingHoursRepository;
import com.example.backend.repositories.PriceRuleRepository;
import com.example.backend.repositories.BlockedSlotRepository;
import com.example.backend.repositories.BookingSlotRepository;

import lombok.RequiredArgsConstructor;

import org.bson.types.ObjectId;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PublicCourtAvailabilityService {

    // Mui gio Viet Nam
    private static final ZoneId ZONE =
            ZoneId.of("Asia/Ho_Chi_Minh");

    private final CourtRepository courtRepository;

    private final FacilityRepository facilityRepository;

    private final SportsCategoryRepository sportsCategoryRepository;

    private final OperatingHoursRepository operatingHoursRepository;

    private final PriceRuleRepository priceRuleRepository;

    private final BlockedSlotRepository blockedSlotRepository;

    private final BookingSlotRepository bookingSlotRepository;

    // DTO thong tin tung khung gio
    public record AvailabilitySlotView(

            String id,

            String startTime,

            String endTime,

            String startAt,

            String endAt,

            String slotLabel,

            BigDecimal price,

            String currency,

            String availabilityStatus,

            String status,

            String reason

    ) {}

    // DTO ket qua lich san theo ngay
    public record AvailabilityView(

            String courtId,

            String date,

            String timezone,

            List<AvailabilitySlotView> slots

    ) {}

    // Lay lich san theo ngay
    public AvailabilityView getAvailability(
            String courtId,
            String dateStr
    ) {

        // 1. Kiem tra ID va ngay
        if (courtId == null || !ObjectId.isValid(courtId)) {

            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "ID sân thể thao không hợp lệ"
            );
        }

        LocalDate date = parseDate(dateStr);

        // 2. Kiem tra san duoc cong khai
        Court court = courtRepository.findById(courtId)

                .filter(c ->
                        "AVAILABLE".equals(c.getStatus()))

                .orElseThrow(this::courtNotFound);

        // 3. Kiem tra co so da duoc duyet
        if (court.getFacilityId() == null) {
            throw courtNotFound();
        }

        facilityRepository.findById(court.getFacilityId())

                .filter(f ->
                        "APPROVED".equals(f.getStatus()))

                .orElseThrow(this::courtNotFound);

        // 4. Kiem tra danh muc dang hoat dong
        if (court.getCategoryId() == null) {
            throw courtNotFound();
        }

        sportsCategoryRepository.findById(
                        court.getCategoryId()
                )

                .filter(c ->
                        "ACTIVE".equals(c.getStatus()))

                .orElseThrow(this::courtNotFound);

        // 5. Lay cau hinh gio hoat dong
        OperatingHours operatingHours =
                operatingHoursRepository

                        .findByCourtId(courtId)

                        .orElse(null);

        // Khong co lich hoat dong
        if (operatingHours == null

                || operatingHours.getTimeSlots() == null

                || operatingHours.getTimeSlots().isEmpty()) {

            return emptyAvailability(courtId, date);
        }

        // Chi ho tro lich lap DAILY
        if (!"DAILY".equals(
                operatingHours.getRepeatMode())) {

            return emptyAvailability(courtId, date);
        }

        // Kiem tra hieu luc cua lich
        if (!isDateInRange(
                date.toString(),
                operatingHours.getEffectiveFrom(),
                operatingHours.getEffectiveTo()
        )) {

            return emptyAvailability(courtId, date);
        }

        // 6. Sap xep va kiem tra cac khung gio
        List<TimeSlot> timeSlots = validateTimeSlots(
                operatingHours.getTimeSlots()
        );

        // 7. Tinh thoi diem bat dau va ket thuc ngay
        Instant dayStart = date

                .atStartOfDay(ZONE)

                .toInstant();

        Instant dayEnd = date

                .plusDays(1)

                .atStartOfDay(ZONE)

                .toInstant();

        // 8. Lay danh sach khung gio bi chan
        List<BlockedSlot> blockedSlots =
                blockedSlotRepository

                        .findByCourtIdAndStartAtLessThanAndEndAtGreaterThan(
                                courtId,
                                dayEnd,
                                dayStart
                        );

        // 9. Lay cac slot BOOKED va HOLD
        List<BookingSlot> bookingSlots =
                bookingSlotRepository

                        .findByCourtIdInAndSlotDateAndStatusIn(
                                List.of(courtId),
                                date.toString(),
                                List.of("HOLD", "BOOKED")
                        );

        Instant now = Instant.now();

        // Bo qua HOLD da het han
        List<BookingSlot> occupiedSlots =
                bookingSlots.stream()

                        .filter(slot ->
                                isOccupied(slot, now))

                        .toList();

        // 10. Lay cac quy tac gia phu hop voi ngay
        List<PriceRule> priceRules =
                priceRuleRepository

                        .findByCourtIdOrderByPriorityDesc(
                                courtId
                        )

                        .stream()

                        .filter(rule ->
                                isApplicableRule(rule, date))

                        .sorted(priceRuleComparator(date))

                        .toList();

        // 11. Tao danh sach ket qua
        List<AvailabilitySlotView> result =
                new ArrayList<>();

        for (TimeSlot timeSlot : timeSlots) {

            String startTime = timeSlot.getStartTime();

            String endTime = timeSlot.getEndTime();

            LocalTime startLocal =
                    LocalTime.parse(startTime);

            LocalTime endLocal =
                    LocalTime.parse(endTime);

            Instant startAt = date

                    .atTime(startLocal)

                    .atZone(ZONE)

                    .toInstant();

            Instant endAt = date

                    .atTime(endLocal)

                    .atZone(ZONE)

                    .toInstant();

            // Tinh gia cua khung gio
            BigDecimal price = findSlotPrice(
                    priceRules,
                    startLocal,
                    endLocal
            );

            String status = "AVAILABLE";

            String reason = null;

            // Kiem tra slot da duoc dat
            boolean booked = occupiedSlots.stream()

                    .anyMatch(slot ->

                            "BOOKED".equals(slot.getStatus())

                            && overlaps(
                                    startAt,
                                    endAt,
                                    slot.getStartAt(),
                                    slot.getEndAt()
                            )
                    );

            // Kiem tra slot dang duoc giu cho
            boolean held = occupiedSlots.stream()

                    .anyMatch(slot ->

                            "HOLD".equals(slot.getStatus())

                            && overlaps(
                                    startAt,
                                    endAt,
                                    slot.getStartAt(),
                                    slot.getEndAt()
                            )
                    );

            // Kiem tra slot bi chu san chan
            boolean blocked = blockedSlots.stream()

                    .anyMatch(slot ->

                            overlaps(
                                    startAt,
                                    endAt,
                                    slot.getStartAt(),
                                    slot.getEndAt()
                            )
                    );

            // Xac dinh trang thai
            if (booked) {

                status = "BOOKED";

                reason = "Khung giờ đã được đặt";

            } else if (held) {

                status = "HOLD";

                reason = "Khung giờ đang được giữ chỗ";

            } else if (blocked) {

                status = "BLOCKED";

                reason = "Khung giờ bị khóa hoặc bảo trì";

            } else if (!startAt.isAfter(now)) {

                status = "BLOCKED";

                reason = "Khung giờ đã bắt đầu hoặc đã qua";

            } else if (price == null) {

                status = "BLOCKED";

                reason = "Chưa có quy tắc giá phù hợp";

            }

            // Them slot vao ket qua
            result.add(

                    new AvailabilitySlotView(

                            date + "_" + startTime,

                            startTime,

                            endTime,

                            formatDateTime(startAt),

                            formatDateTime(endAt),

                            startTime + " - " + endTime,

                            price,

                            "VND",

                            status,

                            status,

                            reason

                    )
            );
        }

        // 12. Tra ve lich san
        return new AvailabilityView(

                courtId,

                date.toString(),

                ZONE.getId(),

                result

        );
    }

    // Kiem tra ngay co dung dinh dang hay khong
    private LocalDate parseDate(String dateStr) {

        if (dateStr == null

                || !dateStr.matches(
                        "\\d{4}-\\d{2}-\\d{2}")) {

            throw invalidDate();
        }

        try {

            return LocalDate.parse(dateStr);

        } catch (DateTimeParseException ex) {

            throw invalidDate();
        }
    }

    // Kiem tra ngay nam trong khoang hieu luc
    private boolean isDateInRange(
            String date,
            String from,
            String to
    ) {

        boolean validFrom =

                from == null

                || from.isBlank()

                || date.compareTo(from) >= 0;

        boolean validTo =

                to == null

                || to.isBlank()

                || date.compareTo(to) <= 0;

        return validFrom && validTo;
    }

    // Kiem tra va sap xep gio hoat dong
    private List<TimeSlot> validateTimeSlots(
            List<TimeSlot> slots
    ) {

        List<TimeSlot> sorted =
                new ArrayList<>(slots);

        for (TimeSlot slot : sorted) {

            if (slot == null

                    || !isValidTime(slot.getStartTime())

                    || !isValidTime(slot.getEndTime())

                    || slot.getStartTime().compareTo(
                            slot.getEndTime()) >= 0) {

                throw invalidOperatingHours();
            }
        }

        sorted.sort(
                Comparator.comparing(
                        TimeSlot::getStartTime
                )
        );

        // Khong chap nhan cac khung gio chong lan
        for (int i = 1; i < sorted.size(); i++) {

            TimeSlot previous = sorted.get(i - 1);

            TimeSlot current = sorted.get(i);

            if (previous.getEndTime().compareTo(
                    current.getStartTime()) > 0) {

                throw invalidOperatingHours();
            }
        }

        return sorted;
    }

    // Kiem tra dinh dang HH:mm
    private boolean isValidTime(String value) {

        return value != null

                && value.matches(
                        "(?:[01]\\d|2[0-3]):[0-5]\\d"
                );
    }

    // Kiem tra booking slot con chiem cho hay khong
    private boolean isOccupied(
            BookingSlot slot,
            Instant now
    ) {

        if ("BOOKED".equals(slot.getStatus())) {

            return true;
        }

        if ("HOLD".equals(slot.getStatus())) {

            // Neu thieu expiresAt thi giu trang thai HOLD
            // de tranh hien thi nham thanh san trong
            return slot.getExpiresAt() == null

                    || slot.getExpiresAt().isAfter(now);
        }

        return false;
    }

    // Kiem tra hai khoang thoi gian giao nhau
    private boolean overlaps(
            Instant start1,
            Instant end1,
            Instant start2,
            Instant end2
    ) {

        return start2 != null

                && end2 != null

                && start2.isBefore(end2)

                && start1.isBefore(end2)

                && end1.isAfter(start2);
    }

    // Kiem tra quy tac gia ap dung cho ngay
    private boolean isApplicableRule(
            PriceRule rule,
            LocalDate date
    ) {

        // Chi lay quy tac ACTIVE
        if (!"ACTIVE".equals(rule.getStatus())) {

            return false;
        }

        // Gia phai lon hon 0
        if (rule.getPricePerSlot() == null

                || rule.getPricePerSlot().signum() <= 0) {

            return false;
        }

        // Kiem tra ngay hieu luc
        if (!isDateInRange(

                date.toString(),

                rule.getValidFrom(),

                rule.getValidTo()

        )) {

            return false;
        }

        // Kiem tra khoang gio cua quy tac
        if (!isValidTime(rule.getStartTime())

                || !isValidTime(rule.getEndTime())

                || rule.getStartTime().compareTo(
                        rule.getEndTime()) >= 0) {

            return false;
        }

        // Kiem tra ngay cu the
        boolean specificDate = matchesSpecificDate(
                rule,
                date
        );

        // Kiem tra thu trong tuan (1 den 7)
        boolean matchesDay =

                rule.getDaysOfWeek() != null

                && rule.getDaysOfWeek().contains(
                        date.getDayOfWeek().getValue()
                );

        return specificDate || matchesDay;
    }

    // Kiem tra quy tac ngay cu the
    private boolean matchesSpecificDate(
            PriceRule rule,
            LocalDate date
    ) {

        return rule.getSpecificDates() != null

                && rule.getSpecificDates().contains(
                        date.toString()
                );
    }

    // Sap xep quy tac gia theo muc do uu tien
    private Comparator<PriceRule> priceRuleComparator(
            LocalDate date
    ) {

        return Comparator

                // Ngay cu the uu tien truoc
                .comparingInt(
                        (PriceRule rule) ->
                                matchesSpecificDate(rule, date)
                                        ? 1 : 0
                )

                .reversed()

                // Priority cao uu tien truoc
                .thenComparing(

                        Comparator.comparingInt(
                                (PriceRule rule) ->

                                        rule.getPriority() == null

                                                ? 0

                                                : rule.getPriority()
                        ).reversed()
                )

                // Neu trung priority thi sap xep theo ID
                .thenComparing(

                        PriceRule::getId,

                        Comparator.nullsLast(
                                Comparator.naturalOrder()
                        )
                );
    }

    // Lay gia cho toan bo khung gio
    private BigDecimal findSlotPrice(
            List<PriceRule> rules,
            LocalTime start,
            LocalTime end
    ) {

        for (PriceRule rule : rules) {

            LocalTime ruleStart =
                    LocalTime.parse(rule.getStartTime());

            LocalTime ruleEnd =
                    LocalTime.parse(rule.getEndTime());

            // Quy tac gia phai bao phu toan bo slot
            if (!start.isBefore(ruleStart)

                    && !end.isAfter(ruleEnd)) {

                return rule.getPricePerSlot();
            }
        }

        // Khong tu tao gia mac dinh
        return null;
    }

    // Chuyen timestamp sang mui gio Viet Nam
    private String formatDateTime(Instant instant) {

        return instant

                .atZone(ZONE)

                .format(
                        DateTimeFormatter.ISO_OFFSET_DATE_TIME
                );
    }

    // Tra ve lich rong
    private AvailabilityView emptyAvailability(
            String courtId,
            LocalDate date
    ) {

        return new AvailabilityView(

                courtId,

                date.toString(),

                ZONE.getId(),

                List.of()

        );
    }

    // Loi ngay khong hop le
    private AppException invalidDate() {

        return new AppException(

                HttpStatus.BAD_REQUEST,

                "INVALID_DATE_FORMAT",

                "Ngày phải hợp lệ và có định dạng yyyy-MM-dd"

        );
    }

    // Loi khong tim thay san
    private AppException courtNotFound() {

        return new AppException(

                HttpStatus.NOT_FOUND,

                "COURT_NOT_FOUND",

                "Không tìm thấy sân thể thao"

        );
    }

    // Loi cau hinh lich hoat dong
    private AppException invalidOperatingHours() {

        return new AppException(

                HttpStatus.CONFLICT,

                "INVALID_OPERATING_HOURS",

                "Cấu hình giờ hoạt động của sân không hợp lệ"

        );
    }
}


package com.example.backend.services;

import com.example.backend.exceptions.AppException;

import com.example.backend.models.Court;
import com.example.backend.models.Facility;
import com.example.backend.models.SportsCategory;
import com.example.backend.models.OperatingHours;
import com.example.backend.models.PriceRule;

import com.example.backend.models.embedded.ImageItem;
import com.example.backend.models.embedded.TimeSlot;

import com.example.backend.repositories.CourtRepository;
import com.example.backend.repositories.FacilityRepository;
import com.example.backend.repositories.SportsCategoryRepository;
import com.example.backend.repositories.OperatingHoursRepository;
import com.example.backend.repositories.PriceRuleRepository;

import com.example.backend.services.PublicCourtService.CategoryView;
import com.example.backend.services.PublicCourtService.FacilityView;

import lombok.RequiredArgsConstructor;

import org.bson.types.ObjectId;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PublicCourtDetailService {

    private final CourtRepository courtRepository;
    private final FacilityRepository facilityRepository;
    private final SportsCategoryRepository sportsCategoryRepository;
    private final OperatingHoursRepository operatingHoursRepository;
    private final PriceRuleRepository priceRuleRepository;

    // DTO cấu hình giờ hoạt động
    public record OperatingHoursView(
            String repeatMode,
            String effectiveFrom,
            String effectiveTo,
            List<TimeSlot> timeSlots
    ) {}

    // DTO quy tắc giá công khai
    public record PriceRuleView(
            String id,
            String name,
            List<String> specificDates,
            List<Integer> daysOfWeek,
            String startTime,
            String endTime,
            BigDecimal pricePerSlot,
            String validFrom,
            String validTo,
            Integer priority,
            String status
    ) {}

    // DTO chi tiết sân thể thao
    public record CourtDetailView(
            String id,
            String facilityId,
            String categoryId,
            String name,
            String description,
            Map<String, Object> attributes,
            Integer capacity,
            List<ImageItem> images,
            String status,
            BigDecimal priceMin,
            CategoryView category,
            FacilityView facility,
            OperatingHoursView operatingHours,
            List<PriceRuleView> priceRules
    ) {}

    // Lấy thông tin chi tiết sân thể thao
    public CourtDetailView getCourtDetail(String id) {

        // 1. Kiểm tra ID sân
        if (id == null || !ObjectId.isValid(id)) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "ID sân thể thao không hợp lệ"
            );
        }

        // 2. Kiểm tra sân tồn tại và đang hoạt động
        Court court = courtRepository.findById(id)
                .filter(c ->
                        "AVAILABLE".equals(c.getStatus()))
                .orElseThrow(this::courtNotFound);

        // 3. Kiểm tra cơ sở thuộc sân
        if (court.getFacilityId() == null) {
            throw courtNotFound();
        }

        Facility facility = facilityRepository
                .findById(court.getFacilityId())
                .filter(f ->
                        "APPROVED".equals(f.getStatus()))
                .orElseThrow(this::courtNotFound);

        // 4. Kiểm tra danh mục môn thể thao
        if (court.getCategoryId() == null) {
            throw courtNotFound();
        }

        SportsCategory category = sportsCategoryRepository
                .findById(court.getCategoryId())
                .filter(c ->
                        "ACTIVE".equals(c.getStatus()))
                .orElseThrow(this::courtNotFound);

        // 5. Lấy ngày hiện tại theo múi giờ Việt Nam
        String today = LocalDate.now(
                ZoneId.of("Asia/Ho_Chi_Minh")
        ).toString();

        // 6. Lấy cấu hình giờ hoạt động
        OperatingHoursView operatingHours =
                operatingHoursRepository
                        .findByCourtId(id)
                        .map(this::toOperatingHoursView)
                        .orElse(null);

        // 7. Lấy các quy tắc giá công khai
        List<PriceRule> priceRules =
                priceRuleRepository
                        .findByCourtIdOrderByPriorityDesc(id)
                        .stream()
                        .filter(rule ->
                                isPublicPriceRule(rule, today))
                        .toList();

        // 8. Tính giá tham khảo thấp nhất
        BigDecimal priceMin = priceRules.stream()
                .filter(rule ->
                        rule.getValidFrom() == null
                        || rule.getValidFrom()
                                .compareTo(today) <= 0)
                .map(PriceRule::getPricePerSlot)
                .min(BigDecimal::compareTo)
                .orElse(null);

        // 9. Chuyển danh mục môn thể thao sang DTO
        CategoryView categoryView = new CategoryView(
                category.getId(),
                category.getName(),
                category.getCode()
        );

        // 10. Chuyển thông tin cơ sở sang DTO
        FacilityView facilityView = new FacilityView(
                facility.getId(),
                facility.getName(),
                facility.getAddress(),
                facility.getLocation(),

                facility.getImages() == null
                        ? List.of()
                        : facility.getImages(),

                facility.getAmenities() == null
                        ? List.of()
                        : facility.getAmenities(),

                facility.getAvgRating() == null
                        ? 0.0
                        : facility.getAvgRating(),

                facility.getReviewCount() == null
                        ? 0
                        : facility.getReviewCount()
        );

        // 11. Chuyển bảng giá sang DTO
        List<PriceRuleView> priceRuleViews =
                priceRules.stream()
                        .map(this::toPriceRuleView)
                        .toList();

        // 12. Trả về toàn bộ thông tin chi tiết sân
        return new CourtDetailView(
                court.getId(),
                court.getFacilityId(),
                court.getCategoryId(),
                court.getName(),
                court.getDescription(),

                court.getAttributes() == null
                        ? Map.of()
                        : court.getAttributes(),

                court.getCapacity(),

                court.getImages() == null
                        ? List.of()
                        : court.getImages(),

                court.getStatus(),
                priceMin,
                categoryView,
                facilityView,
                operatingHours,
                priceRuleViews
        );
    }

    // Kiểm tra quy tắc giá được phép công khai
    private boolean isPublicPriceRule(
            PriceRule rule,
            String today
    ) {

        // Chỉ lấy quy tắc đang hoạt động
        if (!"ACTIVE".equals(rule.getStatus())) {
            return false;
        }

        // Giá thuê phải lớn hơn 0
        if (rule.getPricePerSlot() == null
                || rule.getPricePerSlot().signum() <= 0) {
            return false;
        }

        // Bỏ qua quy tắc đã hết hiệu lực
        if (rule.getValidTo() != null
                && rule.getValidTo().compareTo(today) < 0) {
            return false;
        }

        // Kiểm tra các ngày áp dụng cụ thể
        if (rule.getSpecificDates() != null
                && !rule.getSpecificDates().isEmpty()) {

            return rule.getSpecificDates().stream()
                    .filter(date -> date != null)
                    .anyMatch(date ->
                            date.compareTo(today) >= 0

                            && (rule.getValidFrom() == null
                            || date.compareTo(
                                    rule.getValidFrom()) >= 0)

                            && (rule.getValidTo() == null
                            || date.compareTo(
                                    rule.getValidTo()) <= 0)
                    );
        }

        return true;
    }

    // Chuyển giờ hoạt động sang DTO
    private OperatingHoursView toOperatingHoursView(
            OperatingHours hours
    ) {

        return new OperatingHoursView(
                hours.getRepeatMode(),
                hours.getEffectiveFrom(),
                hours.getEffectiveTo(),

                hours.getTimeSlots() == null
                        ? List.of()
                        : hours.getTimeSlots()
        );
    }

    // Chuyển quy tắc giá sang DTO
    private PriceRuleView toPriceRuleView(PriceRule rule) {

        return new PriceRuleView(
                rule.getId(),
                rule.getName(),

                rule.getSpecificDates() == null
                        ? List.of()
                        : rule.getSpecificDates(),

                rule.getDaysOfWeek() == null
                        ? List.of()
                        : rule.getDaysOfWeek(),

                rule.getStartTime(),
                rule.getEndTime(),
                rule.getPricePerSlot(),
                rule.getValidFrom(),
                rule.getValidTo(),
                rule.getPriority(),
                rule.getStatus()
        );
    }

    // Thông báo khi không tìm thấy sân công khai
    private AppException courtNotFound() {

        return new AppException(
                HttpStatus.NOT_FOUND,
                "COURT_NOT_FOUND",
                "Không tìm thấy sân thể thao"
        );
    }
}

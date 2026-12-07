package com.example.backend.services;

import com.example.backend.dtos.category.SportsCategoryDto;
import com.example.backend.dtos.category.UpsertCategoryRequest;
import com.example.backend.dtos.response.ApiErrorResponse.FieldErrorDetail;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.SportsCategory;
import com.example.backend.repositories.SportsCategoryRepository;
import com.example.backend.security.AuthHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminCategoryService {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9_]{2,40}$");
    private static final Set<String> VALID_STATUSES = Set.of("ACTIVE", "INACTIVE");

    private final SportsCategoryRepository sportsCategoryRepository;
    private final AuthHelper authHelper;

    public List<SportsCategoryDto> getCategories(
            String authorizationHeader,
            String keyword,
            String status
    ) {
        authHelper.authenticateAdmin(authorizationHeader);

        List<SportsCategory> list = sportsCategoryRepository.findAllByOrderByCreatedAtDesc();

        String normalizedStatus = status != null ? status.trim().toUpperCase(Locale.ROOT) : "";
        if (!normalizedStatus.isEmpty() && !"ALL".equals(normalizedStatus)) {
            list = list.stream()
                    .filter(c -> normalizedStatus.equalsIgnoreCase(c.getStatus()))
                    .collect(Collectors.toList());
        }

        String normalizedKeyword = keyword != null ? keyword.trim().toLowerCase(Locale.ROOT) : "";
        if (!normalizedKeyword.isEmpty()) {
            list = list.stream()
                    .filter(c -> (c.getName() != null && c.getName().toLowerCase(Locale.ROOT).contains(normalizedKeyword))
                            || (c.getCode() != null && c.getCode().toLowerCase(Locale.ROOT).contains(normalizedKeyword))
                            || (c.getDescription() != null && c.getDescription().toLowerCase(Locale.ROOT).contains(normalizedKeyword)))
                    .collect(Collectors.toList());
        }

        return list.stream()
                .map(SportsCategoryDto::fromEntity)
                .collect(Collectors.toList());
    }

    public SportsCategoryDto createCategory(String authorizationHeader, UpsertCategoryRequest request) {
        authHelper.authenticateAdmin(authorizationHeader);

        if (request == null) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu danh mục không được để trống");
        }

        String name = request.getName() != null ? request.getName().trim().replaceAll("\\s+", " ") : "";
        String code = request.getCode() != null ? request.getCode().trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "_") : "";
        String description = request.getDescription() != null ? request.getDescription().trim() : "";
        String icon = request.getIcon() != null ? request.getIcon().trim() : "";
        String status = request.getStatus() != null && !request.getStatus().isBlank()
                ? request.getStatus().trim().toUpperCase(Locale.ROOT)
                : "ACTIVE";

        List<FieldErrorDetail> errors = new ArrayList<>();
        if (name.isEmpty()) {
            errors.add(new FieldErrorDetail("name", "REQUIRED", "Tên môn thể thao không được để trống"));
        } else if (name.length() < 2 || name.length() > 100) {
            errors.add(new FieldErrorDetail("name", "INVALID_LENGTH", "Tên môn thể thao phải từ 2 đến 100 ký tự"));
        }

        if (code.isEmpty()) {
            errors.add(new FieldErrorDetail("code", "REQUIRED", "Mã môn thể thao không được để trống"));
        } else if (!CODE_PATTERN.matcher(code).matches()) {
            errors.add(new FieldErrorDetail("code", "INVALID_FORMAT", "Mã môn chỉ gồm chữ in hoa, số và dấu gạch dưới (2-40 ký tự)"));
        }

        if (!VALID_STATUSES.contains(status)) {
            errors.add(new FieldErrorDetail("status", "INVALID_VALUE", "Trạng thái phải là ACTIVE hoặc INACTIVE"));
        }

        if (!errors.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu môn thể thao không hợp lệ", errors);
        }

        if (sportsCategoryRepository.existsByCode(code)) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "CATEGORY_CODE_ALREADY_EXISTS",
                    "Mã môn thể thao '" + code + "' đã tồn tại",
                    Collections.singletonList(new FieldErrorDetail("code", "ALREADY_EXISTS", "Mã môn thể thao đã tồn tại"))
            );
        }

        Instant now = Instant.now();
        SportsCategory category = SportsCategory.builder()
                .name(name)
                .code(code)
                .description(description)
                .icon(icon)
                .status(status)
                .createdAt(now)
                .updatedAt(now)
                .build();

        SportsCategory saved = sportsCategoryRepository.save(category);
        return SportsCategoryDto.fromEntity(saved);
    }

    public SportsCategoryDto updateCategory(
            String authorizationHeader,
            String id,
            UpsertCategoryRequest request
    ) {
        authHelper.authenticateAdmin(authorizationHeader);

        if (id == null || id.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_CATEGORY_ID", "Mã định danh danh mục không hợp lệ");
        }
        if (request == null) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu cập nhật không được để trống");
        }

        SportsCategory category = sportsCategoryRepository.findById(id.trim())
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "CATEGORY_NOT_FOUND",
                        "Không tìm thấy danh mục môn thể thao"
                ));

        List<FieldErrorDetail> errors = new ArrayList<>();

        if (request.getName() != null) {
            String name = request.getName().trim().replaceAll("\\s+", " ");
            if (name.isEmpty()) {
                errors.add(new FieldErrorDetail("name", "REQUIRED", "Tên môn thể thao không được để trống"));
            } else if (name.length() < 2 || name.length() > 100) {
                errors.add(new FieldErrorDetail("name", "INVALID_LENGTH", "Tên môn thể thao phải từ 2 đến 100 ký tự"));
            } else {
                category.setName(name);
            }
        }

        if (request.getCode() != null && !request.getCode().isBlank()) {
            String code = request.getCode().trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "_");
            if (!CODE_PATTERN.matcher(code).matches()) {
                errors.add(new FieldErrorDetail("code", "INVALID_FORMAT", "Mã môn chỉ gồm chữ in hoa, số và dấu gạch dưới (2-40 ký tự)"));
            } else if (!code.equals(category.getCode()) && sportsCategoryRepository.existsByCodeAndIdNot(code, category.getId())) {
                throw new AppException(
                        HttpStatus.CONFLICT,
                        "CATEGORY_CODE_ALREADY_EXISTS",
                        "Mã môn thể thao '" + code + "' đã tồn tại",
                        Collections.singletonList(new FieldErrorDetail("code", "ALREADY_EXISTS", "Mã môn thể thao đã tồn tại"))
                );
            } else {
                category.setCode(code);
            }
        }

        if (request.getDescription() != null) {
            category.setDescription(request.getDescription().trim());
        }

        if (request.getIcon() != null) {
            category.setIcon(request.getIcon().trim());
        }

        if (request.getStatus() != null && !request.getStatus().isBlank()) {
            String status = request.getStatus().trim().toUpperCase(Locale.ROOT);
            if (!VALID_STATUSES.contains(status)) {
                errors.add(new FieldErrorDetail("status", "INVALID_VALUE", "Trạng thái phải là ACTIVE hoặc INACTIVE"));
            } else {
                category.setStatus(status);
            }
        }

        if (!errors.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu cập nhật danh mục không hợp lệ", errors);
        }

        category.setUpdatedAt(Instant.now());
        SportsCategory saved = sportsCategoryRepository.save(category);
        return SportsCategoryDto.fromEntity(saved);
    }

    public SportsCategoryDto updateCategoryStatus(String authorizationHeader, String id, String status) {
        return updateCategory(
                authorizationHeader,
                id,
                UpsertCategoryRequest.builder().status(status).build()
        );
    }
}

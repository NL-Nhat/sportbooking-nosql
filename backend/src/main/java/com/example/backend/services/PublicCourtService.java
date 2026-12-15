
package com.example.backend.services;

import com.example.backend.dtos.response.ApiSuccessResponse;
import com.example.backend.dtos.response.PageMeta;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Court;
import com.example.backend.models.Facility;
import com.example.backend.models.SportsCategory;
import com.example.backend.models.embedded.Address;
import com.example.backend.models.embedded.GeoJsonLocation;
import com.example.backend.models.embedded.ImageItem;

import lombok.RequiredArgsConstructor;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.bson.types.Decimal128;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class PublicCourtService {

    private final MongoTemplate mongoTemplate;

    // Thông tin môn thể thao công khai
    public record CategoryView(
            String id,
            String name,
            String code
    ) {}

    // Thông tin cơ sở thể thao công khai
    public record FacilityView(
            String id,
            String name,
            Address address,
            GeoJsonLocation location,
            List<ImageItem> images,
            List<String> amenities,
            Double avgRating,
            Integer reviewCount
    ) {}

    // Dữ liệu sân trả về Frontend
    public record CourtView(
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
            FacilityView facility
    ) {}

    // Tìm kiếm và lọc danh sách sân thể thao
    public ApiSuccessResponse<List<CourtView>> getCourts(
            String keyword,
            String categoryId,
            String sportCode,
            String facilityId,
            String district,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Boolean indoor,
            String sort,
            int page,
            int size
    ) {

        // Kiểm tra tham số phân trang
        if (page < 0 || size < 1 || size > 100) {
            throw validationError(
                    "page phải >= 0 và size từ 1 đến 100"
            );
        }

        // Kiểm tra khoảng giá
        if (minPrice != null && minPrice.signum() < 0) {
            throw validationError(
                    "Giá tối thiểu không được âm"
            );
        }

        if (maxPrice != null && maxPrice.signum() < 0) {
            throw validationError(
                    "Giá tối đa không được âm"
            );
        }

        if (minPrice != null && maxPrice != null
                && minPrice.compareTo(maxPrice) > 0) {
            throw validationError(
                    "Giá tối thiểu không được lớn hơn giá tối đa"
            );
        }

        Document sortDocument = buildSort(sort);

        String today = LocalDate.now(
                ZoneId.of("Asia/Ho_Chi_Minh")
        ).toString();

        List<Document> pipeline = new ArrayList<>();

        // 1. Chỉ lấy các sân đang hoạt động
        Document courtFilter = new Document(
                "status", "AVAILABLE"
        );

        // Lọc theo môn thể thao
        if (hasText(categoryId)) {
            courtFilter.append(
                    "categoryId",
                    parseObjectId(categoryId, "categoryId")
            );
        }

        // Lọc theo cơ sở thể thao
        if (hasText(facilityId)) {
            courtFilter.append(
                    "facilityId",
                    parseObjectId(facilityId, "facilityId")
            );
        }

        // Lọc sân trong nhà hoặc ngoài trời
        if (indoor != null) {
            courtFilter.append(
                    "attributes.indoor", indoor
            );
        }

        pipeline.add(
                new Document("$match", courtFilter)
        );

        // 2. Liên kết collection facilities
        pipeline.add(new Document("$lookup",
                new Document("from", "facilities")
                        .append("localField", "facilityId")
                        .append("foreignField", "_id")
                        .append("as", "facility")
        ));

        pipeline.add(
                new Document("$unwind", "$facility")
        );

        // Chỉ lấy sân thuộc cơ sở đã được duyệt
        Document facilityFilter = new Document(
                "facility.status", "APPROVED"
        );

        if (hasText(district)) {
            Pattern districtPattern = Pattern.compile(
                    "^" + Pattern.quote(district.trim()) + "$",
                    Pattern.CASE_INSENSITIVE
                            | Pattern.UNICODE_CASE
            );

            facilityFilter.append(
                    "facility.address.district",
                    districtPattern
            );
        }

        pipeline.add(
                new Document("$match", facilityFilter)
        );

        // 3. Liên kết collection sports_categories
        pipeline.add(new Document("$lookup",
                new Document("from", "sports_categories")
                        .append("localField", "categoryId")
                        .append("foreignField", "_id")
                        .append("as", "category")
        ));

        pipeline.add(
                new Document("$unwind", "$category")
        );

        // Chỉ hiển thị danh mục đang hoạt động
        Document categoryFilter = new Document(
                "category.status", "ACTIVE"
        );

        if (hasText(sportCode)) {
            categoryFilter.append(
                    "category.code",
                    sportCode.trim()
                            .toUpperCase(Locale.ROOT)
            );
        }

        pipeline.add(
                new Document("$match", categoryFilter)
        );

        // 4. Tìm kiếm theo từ khóa
        if (hasText(keyword)) {

            Pattern keywordPattern = Pattern.compile(
                    Pattern.quote(keyword.trim()),
                    Pattern.CASE_INSENSITIVE
                            | Pattern.UNICODE_CASE
            );

            pipeline.add(new Document("$match",
                    new Document("$or", List.of(
                            new Document("name",
                                    keywordPattern),
                            new Document("facility.name",
                                    keywordPattern),
                            new Document(
                                    "facility.address.detail",
                                    keywordPattern),
                            new Document(
                                    "facility.address.ward",
                                    keywordPattern),
                            new Document(
                                    "facility.address.district",
                                    keywordPattern),
                            new Document(
                                    "facility.address.province",
                                    keywordPattern)
                    ))
            ));
        }

        // 5. Lấy giá thuê tham khảo thấp nhất của sân
        pipeline.add(buildPriceLookup(today));

        pipeline.add(new Document("$set",
                new Document("priceMin",
                        new Document("$ifNull",
                                Arrays.asList(
                                        new Document(
                                                "$arrayElemAt",
                                                List.of(
                                                        "$prices.priceMin",
                                                        0
                                                )
                                        ),
                                        null
                                )
                        )
                )
        ));

        // 6. Lọc theo khoảng giá thuê
        if (minPrice != null || maxPrice != null) {

            Document priceFilter = new Document();

            if (minPrice != null) {
                priceFilter.append(
                        "$gte", toDecimal128(minPrice)
                );
            }

            if (maxPrice != null) {
                priceFilter.append(
                        "$lte", toDecimal128(maxPrice)
                );
            }

            pipeline.add(new Document("$match",
                    new Document("priceMin", priceFilter)
            ));
        }

        // Đưa sân chưa có giá xuống cuối
        // khi sắp xếp theo giá
        pipeline.add(new Document("$set",
                new Document("missingPrice",
                        new Document("$cond", List.of(
                                new Document("$eq",
                                        Arrays.asList(
                                                "$priceMin", null
                                        )),
                                1,
                                0
                        ))
                )
        ));

        // 7. Sắp xếp và phân trang ngay tại MongoDB
        List<Document> dataPipeline = List.of(
                new Document("$sort", sortDocument),
                new Document("$skip", (long) page * size),
                new Document("$limit", size),

                // Không trả những trường trung gian
                new Document("$project",
                        new Document("prices", 0)
                                .append("missingPrice", 0))
        );

        List<Document> countPipeline = List.of(
                new Document("$count", "total")
        );

        pipeline.add(new Document("$facet",
                new Document("data", dataPipeline)
                        .append("metadata", countPipeline)
        ));

        // 8. Thực hiện truy vấn MongoDB
        Document result = mongoTemplate
                .getCollection("courts")
                .aggregate(pipeline)
                .first();

        if (result == null) {
            return ApiSuccessResponse.success(
                    "Lấy danh sách sân thành công",
                    List.of(),
                    PageMeta.of(page, size, 0)
            );
        }

        List<Document> rows = result.getList(
                "data", Document.class
        );

        List<Document> metadata = result.getList(
                "metadata", Document.class
        );

        long total = 0;

        if (metadata != null && !metadata.isEmpty()) {
            Number count = (Number) metadata
                    .get(0).get("total");

            total = count.longValue();
        }

        List<CourtView> courts = rows == null
                ? List.of()
                : rows.stream()
                        .map(this::toCourtView)
                        .toList();

        return ApiSuccessResponse.success(
                "Lấy danh sách sân thành công",
                courts,
                PageMeta.of(page, size, total)
        );
    }

    // Liên kết bảng giá và tìm giá tham khảo
    private Document buildPriceLookup(String today) {

        Document dateFilter = new Document(
                "$and", List.of(

                // Ngày bắt đầu có hiệu lực
                new Document("$or", List.of(
                        new Document("validFrom", null),
                        new Document("validFrom",
                                new Document("$lte", today))
                )),

                // Ngày kết thúc có hiệu lực
                new Document("$or", List.of(
                        new Document("validTo", null),
                        new Document("validTo",
                                new Document("$gte", today))
                )),

                // Quy tắc ngày cụ thể hoặc ngày lặp lại
                new Document("$or", List.of(
                        new Document("specificDates.0",
                                new Document("$exists", false)),

                        new Document("$expr",
                                new Document("$gt", List.of(
                                        new Document("$size",
                                                new Document("$filter",
                                                        new Document(
                                                                "input",
                                                                new Document(
                                                                        "$ifNull",
                                                                        List.of(
                                                                                "$specificDates",
                                                                                List.of()
                                                                        )
                                                                )
                                                        )
                                                                .append("as", "date")
                                                                .append("cond",
                                                                        new Document(
                                                                                "$and",
                                                                                List.of(
                                                                                        new Document(
                                                                                                "$gte",
                                                                                                List.of(
                                                                                                        "$$date",
                                                                                                        today
                                                                                                )
                                                                                        ),
                                                                                        new Document(
                                                                                                "$lte",
                                                                                                List.of(
                                                                                                        "$$date",
                                                                                                        new Document(
                                                                                                                "$ifNull",
                                                                                                                List.of(
                                                                                                                        "$validTo",
                                                                                                                        "9999-12-31"
                                                                                                                )
                                                                                                        )
                                                                                                )
                                                                                        )
                                                                                )
                                                                        )
                                                                )
                                                )
                                        ),
                                        0
                                ))
                        )
                ))
        ));

        Document ruleFilter = new Document(
                "$expr",
                new Document("$eq", List.of(
                        "$courtId", "$$currentCourtId"
                ))
        )
                .append("status", "ACTIVE")
                .append("pricePerSlot",
                        new Document("$gt",
                                new Decimal128(BigDecimal.ZERO)));

        return new Document("$lookup",
                new Document("from", "price_rules")
                        .append("let",
                                new Document(
                                        "currentCourtId", "$_id"
                                ))
                        .append("pipeline", List.of(
                                new Document("$match", ruleFilter),
                                new Document("$match", dateFilter),
                                new Document("$group",
                                        new Document("_id", null)
                                                .append("priceMin",
                                                        new Document(
                                                                "$min",
                                                                "$pricePerSlot"
                                                        ))
                                )
                        ))
                        .append("as", "prices")
        );
    }

    // Chỉ cho phép các kiểu sắp xếp hợp lệ
    private Document buildSort(String sort) {

        if (!hasText(sort)) {
            sort = "createdAt,desc";
        }

        Document result = switch (sort) {

            case "createdAt,asc" ->
                    new Document("createdAt", 1);

            case "createdAt,desc" ->
                    new Document("createdAt", -1);

            case "priceMin,asc" ->
                    new Document("missingPrice", 1)
                            .append("priceMin", 1);

            case "priceMin,desc" ->
                    new Document("missingPrice", 1)
                            .append("priceMin", -1);

            case "name,asc" ->
                    new Document("name", 1);

            case "name,desc" ->
                    new Document("name", -1);

            case "avgRating,desc" ->
                    new Document("facility.avgRating", -1);

            case "avgRating,asc" ->
                    new Document("facility.avgRating", 1);

            default -> throw validationError(
                    "Kiểu sắp xếp không hợp lệ"
            );
        };

        // Đảm bảo thứ tự ổn định khi phân trang
        return result.append("_id", 1);
    }

    // Chuyển kết quả MongoDB thành DTO công khai
    private CourtView toCourtView(Document row) {

        Court court = mongoTemplate.getConverter()
                .read(Court.class, row);

        Facility facility = mongoTemplate.getConverter()
                .read(
                        Facility.class,
                        row.get("facility", Document.class)
                );

        SportsCategory category = mongoTemplate.getConverter()
                .read(
                        SportsCategory.class,
                        row.get("category", Document.class)
                );

        CategoryView categoryView = new CategoryView(
                category.getId(),
                category.getName(),
                category.getCode()
        );

        FacilityView facilityView = new FacilityView(
                facility.getId(),
                facility.getName(),
                facility.getAddress(),
                facility.getLocation(),
                facility.getImages() == null
                        ? List.of() : facility.getImages(),
                facility.getAmenities() == null
                        ? List.of() : facility.getAmenities(),
                facility.getAvgRating() == null
                        ? 0.0 : facility.getAvgRating(),
                facility.getReviewCount() == null
                        ? 0 : facility.getReviewCount()
        );

        return new CourtView(
                court.getId(),
                court.getFacilityId(),
                court.getCategoryId(),
                court.getName(),
                court.getDescription(),
                court.getAttributes(),
                court.getCapacity(),
                court.getImages() == null
                        ? List.of() : court.getImages(),
                court.getStatus(),
                readPrice(row.get("priceMin")),
                categoryView,
                facilityView
        );
    }

    // Chuyển kiểu giá Decimal128 sang BigDecimal
    private BigDecimal readPrice(Object value) {

        if (value == null) {
            return null;
        }

        if (value instanceof Decimal128 decimal) {
            return decimal.bigDecimalValue();
        }

        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }

        return null;
    }

    // Chuyển giá nhập vào sang Decimal128
    private Decimal128 toDecimal128(BigDecimal value) {

        try {
            return new Decimal128(value);
        } catch (IllegalArgumentException | ArithmeticException ex) {
            throw validationError(
                    "Giá thuê vượt quá giới hạn hợp lệ"
            );
        }
    }

    // Kiểm tra ID MongoDB
    private ObjectId parseObjectId(
            String value,
            String fieldName
    ) {

        if (!ObjectId.isValid(value.trim())) {
            throw validationError(
                    fieldName + " không hợp lệ"
            );
        }

        return new ObjectId(value.trim());
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private AppException validationError(String message) {
        return new AppException(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR",
                message
        );
    }
}

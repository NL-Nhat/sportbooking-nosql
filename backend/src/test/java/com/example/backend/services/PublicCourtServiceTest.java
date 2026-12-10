
package com.example.backend.services;

import com.example.backend.dtos.response.PageMeta;
import com.example.backend.exceptions.AppException;

import com.example.backend.models.Court;
import com.example.backend.models.Facility;
import com.example.backend.models.SportsCategory;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.AggregateIterable;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.bson.types.Decimal128;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.convert.MongoConverter;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PublicCourtServiceTest {

    private MongoTemplate mongoTemplate;

    private MongoCollection<Document> collection;

    private AggregateIterable<Document> aggregation;

    private MongoConverter converter;

    private PublicCourtService service;

    private final String courtId =
            "690100000000000000000001";

    private final String facilityId =
            "690100000000000000000002";

    private final String categoryId =
            "690100000000000000000003";

    // Khoi tao cac doi tuong gia lap
    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {

        mongoTemplate = mock(MongoTemplate.class);

        collection = mock(MongoCollection.class);

        aggregation = mock(AggregateIterable.class);

        converter = mock(MongoConverter.class);

        service = new PublicCourtService(mongoTemplate);
    }

    // Gia lap ket qua truy van MongoDB
    private void mockResult(Document result) {

        when(mongoTemplate.getCollection("courts"))
                .thenReturn(collection);

        when(collection.aggregate(anyList()))
                .thenReturn(aggregation);

        when(aggregation.first())
                .thenReturn(result);
    }

    // TC01: So trang khong hop le
    @Test
    void testInvalidPage() {

        AppException exception = assertThrows(
                AppException.class,
                () -> service.getCourts(
                        null, null, null, null, null,
                        null, null, null,
                        "createdAt,desc",
                        -1, 10
                )
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatus()
        );

        verifyNoInteractions(mongoTemplate);
    }

    // TC02: Kich thuoc trang khong hop le
    @Test
    void testInvalidPageSize() {

        for (int size : List.of(0, 101)) {

            AppException exception = assertThrows(
                    AppException.class,
                    () -> service.getCourts(
                            null, null, null, null, null,
                            null, null, null,
                            "createdAt,desc",
                            0, size
                    )
            );

            assertEquals(
                    HttpStatus.BAD_REQUEST,
                    exception.getStatus()
            );
        }

        verifyNoInteractions(mongoTemplate);
    }

    // TC03: Gia thue am
    @Test
    void testNegativePrice() {

        AppException minException = assertThrows(
                AppException.class,
                () -> service.getCourts(
                        null, null, null, null, null,
                        new BigDecimal("-100000"),
                        null, null,
                        "createdAt,desc",
                        0, 10
                )
        );

        AppException maxException = assertThrows(
                AppException.class,
                () -> service.getCourts(
                        null, null, null, null, null,
                        null,
                        new BigDecimal("-100000"),
                        null,
                        "createdAt,desc",
                        0, 10
                )
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                minException.getStatus()
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                maxException.getStatus()
        );

        verifyNoInteractions(mongoTemplate);
    }

    // TC04: Gia toi thieu lon hon gia toi da
    @Test
    void testInvalidPriceRange() {

        AppException exception = assertThrows(
                AppException.class,
                () -> service.getCourts(
                        null, null, null, null, null,
                        new BigDecimal("500000"),
                        new BigDecimal("100000"),
                        null,
                        "createdAt,desc",
                        0, 10
                )
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatus()
        );
    }

    // TC05: ID mon the thao khong hop le
    @Test
    void testInvalidCategoryId() {

        AppException exception = assertThrows(
                AppException.class,
                () -> service.getCourts(
                        null, "123", null, null, null,
                        null, null, null,
                        "createdAt,desc",
                        0, 10
                )
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatus()
        );
    }

    // TC06: ID co so khong hop le
    @Test
    void testInvalidFacilityId() {

        AppException exception = assertThrows(
                AppException.class,
                () -> service.getCourts(
                        null, null, null, "123", null,
                        null, null, null,
                        "createdAt,desc",
                        0, 10
                )
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatus()
        );
    }

    // TC07: Kieu sap xep khong hop le
    @Test
    void testInvalidSort() {

        AppException exception = assertThrows(
                AppException.class,
                () -> service.getCourts(
                        null, null, null, null, null,
                        null, null, null,
                        "invalidField,desc",
                        0, 10
                )
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatus()
        );
    }

    // TC08: Danh sach san rong
    @Test
    void testEmptyCourtList() {

        Document result = new Document(
                "data", List.of()
        ).append(
                "metadata", List.of()
        );

        mockResult(result);

        var response = service.getCourts(
                null, null, null, null, null,
                null, null, null,
                "createdAt,desc",
                0, 10
        );

        assertTrue(response.isSuccess());

        assertTrue(response.getData().isEmpty());

        PageMeta meta = (PageMeta) response.getMeta();

        assertEquals(0L, meta.getTotalElements());

        assertEquals(0, meta.getTotalPages());

        assertFalse(meta.isHasNext());
    }

    // TC09: Lay danh sach san va du lieu phan trang
    @Test
    void testCourtListSuccess() {

        Court court = Court.builder()
                .id(courtId)
                .facilityId(facilityId)
                .categoryId(categoryId)
                .name("San bong so 1")
                .capacity(10)
                .status("AVAILABLE")
                .build();

        Facility facility = Facility.builder()
                .id(facilityId)
                .name("Sport Center Da Nang")
                .status("APPROVED")
                .avgRating(4.5)
                .reviewCount(10)
                .build();

        SportsCategory category =
                SportsCategory.builder()
                        .id(categoryId)
                        .name("Bong da")
                        .code("FOOTBALL")
                        .status("ACTIVE")
                        .build();

        Document facilityDocument = new Document(
                "_id", new ObjectId(facilityId)
        );

        Document categoryDocument = new Document(
                "_id", new ObjectId(categoryId)
        );

        Document row = new Document(
                "_id", new ObjectId(courtId)
        )
                .append("facility", facilityDocument)
                .append("category", categoryDocument)
                .append(
                        "priceMin",
                        new Decimal128(
                                new BigDecimal("500000")
                        )
                );

        Document result = new Document(
                "data", List.of(row)
        ).append(
                "metadata",
                List.of(new Document("total", 12))
        );

        mockResult(result);

        when(mongoTemplate.getConverter())
                .thenReturn(converter);

        when(converter.read(Court.class, row))
                .thenReturn(court);

        when(converter.read(
                Facility.class,
                facilityDocument
        )).thenReturn(facility);

        when(converter.read(
                SportsCategory.class,
                categoryDocument
        )).thenReturn(category);

        var response = service.getCourts(
                null, null, null, null, null,
                null, null, null,
                "createdAt,desc",
                1, 10
        );

        assertTrue(response.isSuccess());

        assertEquals(1, response.getData().size());

        var courtView = response.getData().get(0);

        assertEquals(courtId, courtView.id());

        assertEquals(
                "San bong so 1",
                courtView.name()
        );

        assertEquals(
                "FOOTBALL",
                courtView.category().code()
        );

        assertEquals(
                "Sport Center Da Nang",
                courtView.facility().name()
        );

        assertEquals(
                new BigDecimal("500000"),
                courtView.priceMin()
        );

        PageMeta meta = (PageMeta) response.getMeta();

        assertEquals(1, meta.getPage());

        assertEquals(10, meta.getSize());

        assertEquals(12L, meta.getTotalElements());

        assertEquals(2, meta.getTotalPages());

        assertFalse(meta.isHasNext());
    }

    // TC10: Kiem tra pipeline chua cac bo loc
    @Test
    void testCombinedFilters() {

        mockResult(new Document(
                "data", List.of()
        ).append(
                "metadata", List.of()
        ));

        var response = service.getCourts(
                "San bong",
                categoryId,
                "FOOTBALL",
                facilityId,
                "Cam Le",
                new BigDecimal("400000"),
                new BigDecimal("600000"),
                false,
                "priceMin,asc",
                0,
                8
        );

        assertTrue(response.isSuccess());

        Document expectedCourtFilter =
                new Document("status", "AVAILABLE")
                        .append(
                                "categoryId",
                                new ObjectId(categoryId)
                        )
                        .append(
                                "facilityId",
                                new ObjectId(facilityId)
                        )
                        .append("attributes.indoor", false);

        Document expectedPriceFilter =
                new Document(
                        "$gte",
                        new Decimal128(
                                new BigDecimal("400000")
                        )
                ).append(
                        "$lte",
                        new Decimal128(
                                new BigDecimal("600000")
                        )
                );

        verify(collection).aggregate(
                argThat(pipeline ->

                        pipeline.contains(
                                new Document(
                                        "$match",
                                        expectedCourtFilter
                                )
                        )

                        && pipeline.contains(
                                new Document(
                                        "$match",
                                        new Document(
                                                "category.status",
                                                "ACTIVE"
                                        ).append(
                                                "category.code",
                                                "FOOTBALL"
                                        )
                                )
                        )

                        && pipeline.contains(
                                new Document(
                                        "$match",
                                        new Document(
                                                "priceMin",
                                                expectedPriceFilter
                                        )
                                )
                        )
                )
        );
    }
}

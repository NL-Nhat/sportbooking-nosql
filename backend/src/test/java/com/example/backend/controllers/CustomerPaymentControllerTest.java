package com.example.backend.controllers;

import com.example.backend.dtos.payment.CreateCustomerPaymentRequest;
import com.example.backend.dtos.payment.CustomerPaymentResponse;
import com.example.backend.exceptions.AppException;
import com.example.backend.exceptions.GlobalExceptionHandler;
import com.example.backend.services.CustomerPaymentTransactionService;
import com.example.backend.services.CustomerPaymentTransactionService.CreationResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CustomerPaymentControllerTest {

    private CustomerPaymentTransactionService paymentTransactionService;
    private MockMvc mockMvc;

    private static final String TOKEN = "Bearer customer-jwt";
    private static final String BOOKING_ID = "690100000000000000000010";
    private static final String PAYMENT_ID = "690100000000000000000020";

    @BeforeEach
    void setUp() {
        paymentTransactionService = mock(CustomerPaymentTransactionService.class);
        CustomerPaymentController controller = new CustomerPaymentController(paymentTransactionService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private CustomerPaymentResponse sampleResponse(String paymentType, String option, BigDecimal amount, BigDecimal remaining) {
        Instant now = Instant.parse("2026-12-12T08:00:00Z");
        return new CustomerPaymentResponse(
                PAYMENT_ID,
                BOOKING_ID,
                paymentType,
                option,
                amount,
                "VND",
                "ONLINE",
                "PENDING",
                remaining,
                now.plusSeconds(3600),
                null,
                null,
                null,
                null,
                null,
                now,
                now
        );
    }

    // CT01: Tao giao dich dat coc 20% thanh cong -> HTTP 201 Created, status PENDING
    @Test
    void testCreateDepositPaymentReturns201() throws Exception {
        var response = sampleResponse("DEPOSIT", "DEPOSIT_20_PERCENT", BigDecimal.valueOf(200000), BigDecimal.valueOf(800000));
        when(paymentTransactionService.createPayment(
                eq(TOKEN),
                eq(BOOKING_ID),
                eq("idem-key-01"),
                eq(new CreateCustomerPaymentRequest("DEPOSIT_20_PERCENT"))
        )).thenReturn(new CreationResult(response, false));

        mockMvc.perform(post("/api/v1/bookings/{bookingId}/payments", BOOKING_ID)
                        .header(HttpHeaders.AUTHORIZATION, TOKEN)
                        .header("Idempotency-Key", "idem-key-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentOption\":\"DEPOSIT_20_PERCENT\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.paymentId").value(PAYMENT_ID))
                .andExpect(jsonPath("$.data.paymentType").value("DEPOSIT"))
                .andExpect(jsonPath("$.data.paymentOption").value("DEPOSIT_20_PERCENT"))
                .andExpect(jsonPath("$.data.amount").value(200000))
                .andExpect(jsonPath("$.data.projectedRemainingAmount").value(800000))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.paidAt").doesNotExist());
    }

    // CT02: Replay cung Idempotency-Key -> HTTP 200 OK
    @Test
    void testCreateFullPaymentReplayReturns200() throws Exception {
        var response = sampleResponse("FULL", "FULL_PAYMENT", BigDecimal.valueOf(1000000), BigDecimal.ZERO);
        when(paymentTransactionService.createPayment(
                eq(TOKEN),
                eq(BOOKING_ID),
                eq("idem-key-02"),
                eq(new CreateCustomerPaymentRequest("FULL_PAYMENT"))
        )).thenReturn(new CreationResult(response, true));

        mockMvc.perform(post("/api/v1/bookings/{bookingId}/payments", BOOKING_ID)
                        .header(HttpHeaders.AUTHORIZATION, TOKEN)
                        .header("Idempotency-Key", "idem-key-02")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentOption\":\"FULL_PAYMENT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.paymentType").value("FULL"))
                .andExpect(jsonPath("$.data.amount").value(1000000))
                .andExpect(jsonPath("$.data.projectedRemainingAmount").value(0));
    }

    // CT03: Loi nghiep vu & phan quyen duoc map chuan theo GlobalExceptionHandler
    @Test
    void testCreatePaymentErrorsMappedProperly() throws Exception {
        when(paymentTransactionService.createPayment(
                eq(TOKEN),
                eq(BOOKING_ID),
                eq("idem-conflict"),
                eq(new CreateCustomerPaymentRequest("FULL_PAYMENT"))
        )).thenThrow(new AppException(
                HttpStatus.CONFLICT,
                "IDEMPOTENCY_KEY_CONFLICT",
                "Idempotency-Key đã được sử dụng cho hình thức thanh toán khác"
        ));

        mockMvc.perform(post("/api/v1/bookings/{bookingId}/payments", BOOKING_ID)
                        .header(HttpHeaders.AUTHORIZATION, TOKEN)
                        .header("Idempotency-Key", "idem-conflict")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentOption\":\"FULL_PAYMENT\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("IDEMPOTENCY_KEY_CONFLICT"));

        mockMvc.perform(post("/api/v1/bookings/{bookingId}/payments", BOOKING_ID)
                        .header(HttpHeaders.AUTHORIZATION, TOKEN)
                        .header("Idempotency-Key", "bad-json")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_JSON_PAYLOAD"));
    }

    // CT04: GET /api/v1/payments/{paymentId} va GET /api/v1/bookings/{bookingId}/payments
    @Test
    void testReadPaymentsEndpoints() throws Exception {
        var response = sampleResponse("DEPOSIT", "DEPOSIT_20_PERCENT", BigDecimal.valueOf(200000), BigDecimal.valueOf(800000));
        when(paymentTransactionService.getMyPayment(TOKEN, PAYMENT_ID)).thenReturn(response);
        when(paymentTransactionService.getMyBookingPayments(TOKEN, BOOKING_ID)).thenReturn(List.of(response));

        mockMvc.perform(get("/api/v1/payments/{paymentId}", PAYMENT_ID)
                        .header(HttpHeaders.AUTHORIZATION, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.paymentId").value(PAYMENT_ID));

        mockMvc.perform(get("/api/v1/bookings/{bookingId}/payments", BOOKING_ID)
                        .header(HttpHeaders.AUTHORIZATION, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].paymentId").value(PAYMENT_ID));

        when(paymentTransactionService.getMyPayment("Bearer other-jwt", PAYMENT_ID))
                .thenThrow(new AppException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "Không tìm thấy giao dịch thanh toán"));

        mockMvc.perform(get("/api/v1/payments/{paymentId}", PAYMENT_ID)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer other-jwt"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("PAYMENT_NOT_FOUND"));
    }

    // CT05: Khong ton tai endpoint cong khai cho CUSTOMER tu xac nhan da thanh toan hoac endpoint trung lap
    @Test
    void testNoPublicCustomerPaymentConfirmationOrDuplicateEndpoints() throws Exception {
        mockMvc.perform(post("/api/v1/payments")
                        .header(HttpHeaders.AUTHORIZATION, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"" + BOOKING_ID + "\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/payments/{paymentId}/confirm", PAYMENT_ID)
                        .header(HttpHeaders.AUTHORIZATION, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PAID\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/bookings/{bookingId}/payments/confirm", BOOKING_ID)
                        .header(HttpHeaders.AUTHORIZATION, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SUCCESS\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/v1/bookings/{bookingId}/payments/{paymentId}", BOOKING_ID, PAYMENT_ID)
                        .header(HttpHeaders.AUTHORIZATION, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PAID\"}"))
                .andExpect(status().isNotFound());
    }
}

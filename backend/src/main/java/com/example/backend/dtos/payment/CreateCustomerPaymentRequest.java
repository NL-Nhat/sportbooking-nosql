package com.example.backend.dtos.payment;

/**
 * DTO yêu cầu chuẩn bị giao dịch thanh toán đặt sân của khách hàng.
 * Chỉ nhận lựa chọn hình thức thanh toán; mọi thông tin giá, trạng thái và user do Backend quyết định.
 */
public record CreateCustomerPaymentRequest(
        String paymentOption
) {}

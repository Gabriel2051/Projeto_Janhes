package com.sualanchonete.api.dto;

import com.sualanchonete.api.domain.OrderStatus;
import com.sualanchonete.api.domain.PaymentMethod;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderResponse(
        Long id,
        String customerName,
        String customerPhone,
        String customerAddress,
        String notes,
        PaymentMethod paymentMethod,
        OrderStatus status,
        BigDecimal total,
        BigDecimal amountPaid,
        BigDecimal changeAmount,
        LocalDateTime createdAt,
        LocalDateTime paidAt,
        LocalDateTime deliveredAt,
        List<OrderItemResponse> items
) {
}

package com.sualanchonete.api.dto;

import com.sualanchonete.api.domain.OrderStatus;
import com.sualanchonete.api.domain.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record OrderRequest(
        @NotBlank @Size(max = 120) String customerName,
        @Pattern(regexp = "^$|^[0-9() +.-]{8,20}$", message = "Telefone invalido") String customerPhone,
        @Size(max = 700) String customerAddress,
        @Size(max = 1000) String notes,
        @NotNull PaymentMethod paymentMethod,
        @NotNull OrderStatus status,
        BigDecimal amountPaid,
        @NotEmpty List<@Valid OrderItemRequest> items
) {
}

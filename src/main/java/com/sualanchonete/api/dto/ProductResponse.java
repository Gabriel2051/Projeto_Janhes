package com.sualanchonete.api.dto;

import com.sualanchonete.api.domain.ProductCategory;

import java.math.BigDecimal;

public record ProductResponse(
        Long id,
        String name,
        String description,
        String imageUrl,
        ProductCategory category,
        BigDecimal price,
        int stockQuantity,
        int lowStockThreshold,
        boolean lowStock,
        boolean active
) {
}

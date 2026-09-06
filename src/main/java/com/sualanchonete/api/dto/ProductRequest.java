package com.sualanchonete.api.dto;

import com.sualanchonete.api.domain.ProductCategory;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

import java.math.BigDecimal;

public record ProductRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 1000) String description,
        // Only http/https URLs are accepted — prevents javascript: and data: schemes
        // and limits the attack surface for potential SSRF if server-side processing is added.
        @URL(regexp = "^https?://.*", message = "imageUrl deve ser uma URL http ou https valida")
        @Size(max = 255) String imageUrl,
        @NotNull ProductCategory category,
        @NotNull @DecimalMin("0.01") BigDecimal price,
        @Min(0) int stockQuantity,
        @Min(0) int lowStockThreshold,
        boolean active
) {
}

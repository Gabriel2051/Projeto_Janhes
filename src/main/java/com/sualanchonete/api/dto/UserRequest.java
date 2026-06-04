package com.sualanchonete.api.dto;

import com.sualanchonete.api.domain.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UserRequest(
        @NotBlank @Size(max = 80) String username,
        @NotBlank @Email @Size(max = 160) String email,
        @Size(min = 8, max = 120) String password,
        @NotNull UserRole role,
        boolean active
) {
}

package com.sualanchonete.api.dto;

import com.sualanchonete.api.domain.UserRole;

import java.time.LocalDateTime;

public record UserResponse(Long id, String username, String email, UserRole role, boolean active, LocalDateTime createdAt) {
}

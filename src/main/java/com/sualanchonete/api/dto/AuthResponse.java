package com.sualanchonete.api.dto;

import com.sualanchonete.api.domain.UserRole;

public record AuthResponse(String accessToken, String username, UserRole role) {
}

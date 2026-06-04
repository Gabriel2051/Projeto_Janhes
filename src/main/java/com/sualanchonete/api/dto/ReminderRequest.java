package com.sualanchonete.api.dto;

import com.sualanchonete.api.domain.ReminderStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

public record ReminderRequest(
        @NotBlank String description,
        @NotNull LocalDateTime dueAt,
        @NotNull ReminderStatus status
) {
}

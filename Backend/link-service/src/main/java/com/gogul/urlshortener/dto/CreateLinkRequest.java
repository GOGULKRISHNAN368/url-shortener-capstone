package com.gogul.urlshortener.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateLinkRequest(
        @NotBlank(message = "destinationUrl is required") String destinationUrl, String alias,
        java.time.OffsetDateTime expiresAt, String password) {
}

package com.gogul.urlshortener.dto;

import java.util.List;

public record LinkPageResponse(
        List<CreateLinkResponse> content,
        long totalElements,
        int page,
        int size,
        int totalPages) {
}

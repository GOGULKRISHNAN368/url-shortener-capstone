package com.gogul.urlshortener.dto;

public record AuthenticatedUserResponse(
        long id,
        String name,
        String email,
        String profilePicture) {
}

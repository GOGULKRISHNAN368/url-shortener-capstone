package com.gogul.urlshortener.service;

import java.net.URL;

import com.gogul.urlshortener.dto.AuthenticatedUserResponse;
import com.gogul.urlshortener.model.UserRecord;
import com.gogul.urlshortener.repository.UserRepository;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private static final String GOOGLE_ISSUER = "https://accounts.google.com";
    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional
    public UserRecord upsertGoogleUser(OidcUser oidcUser) {
        URL issuer = oidcUser.getIssuer();
        if (issuer == null || !GOOGLE_ISSUER.equals(issuer.toString())) {
            throw new IllegalArgumentException("The Google identity issuer is not trusted");
        }
        if (!Boolean.TRUE.equals(oidcUser.getEmailVerified())) {
            throw new IllegalArgumentException("A verified Google email is required");
        }
        String subject = required(oidcUser.getSubject(), "Google subject")
                .trim();
        String email = required(oidcUser.getEmail(), "Google email").trim();
        String name = oidcUser.getFullName();
        if (name == null || name.isBlank()) name = email;
        return userRepository.upsertGoogleUser(subject, name.trim(), email, oidcUser.getPicture());
    }

    @Transactional(readOnly = true)
    public UserRecord requireUser(long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Authenticated user was not found"));
    }

    public AuthenticatedUserResponse toResponse(UserRecord user) {
        return new AuthenticatedUserResponse(user.id(), user.name(), user.email(), user.profilePicture());
    }

    private String required(String value, String label) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(label + " is missing");
        return value;
    }
}

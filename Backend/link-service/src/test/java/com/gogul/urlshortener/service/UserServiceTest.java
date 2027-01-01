package com.gogul.urlshortener.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.MalformedURLException;
import java.net.URL;

import com.gogul.urlshortener.model.UserRecord;
import com.gogul.urlshortener.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

class UserServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserService userService = new UserService(userRepository);

    @Test
    void upsertsVerifiedGoogleSubjectAndDoesNotUseEmailAsIdentity() throws MalformedURLException {
        OidcUser googleUser = mockGoogleUser("google-subject-123", "gogul@example.com", "Gogul Krishnan");
        UserRecord savedUser = new UserRecord(7L, "google-subject-123", "Gogul Krishnan", "gogul@example.com", null, null, null, null);
        when(userRepository.upsertGoogleUser("google-subject-123", "Gogul Krishnan", "gogul@example.com", null)).thenReturn(savedUser);

        UserRecord result = userService.upsertGoogleUser(googleUser);

        assertThat(result.id()).isEqualTo(7L);
        assertThat(result.googleId()).isEqualTo("google-subject-123");
    }

    @Test
    void rejectsUntrustedIssuer() throws MalformedURLException {
        OidcUser googleUser = mockGoogleUser("google-subject-123", "gogul@example.com", "Gogul");
        when(googleUser.getIssuer()).thenReturn(new URL("https://issuer.example.test"));

        assertThatThrownBy(() -> userService.upsertGoogleUser(googleUser))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("issuer");
    }

    private OidcUser mockGoogleUser(String subject, String email, String name) throws MalformedURLException {
        OidcUser googleUser = mock(OidcUser.class);
        when(googleUser.getIssuer()).thenReturn(new URL("https://accounts.google.com"));
        when(googleUser.getSubject()).thenReturn(subject);
        when(googleUser.getEmail()).thenReturn(email);
        when(googleUser.getEmailVerified()).thenReturn(true);
        when(googleUser.getFullName()).thenReturn(name);
        when(googleUser.getPicture()).thenReturn(null);
        return googleUser;
    }
}

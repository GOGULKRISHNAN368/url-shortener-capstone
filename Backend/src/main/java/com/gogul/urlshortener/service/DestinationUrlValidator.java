package com.gogul.urlshortener.service;

import java.net.URI;

import com.gogul.urlshortener.exception.InvalidStoredDestinationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class DestinationUrlValidator {

    private final URI publicBaseUri;

    public DestinationUrlValidator(
            @Value("${app.public-base-url:http://localhost:8080}") String publicBaseUrl) {
        this.publicBaseUri = URI.create(publicBaseUrl);
    }

    public URI validateStored(String destination) {
        if (destination == null || destination.isBlank() || containsHeaderBreak(destination)) {
            throw new InvalidStoredDestinationException();
        }
        try {
            URI uri = URI.create(destination);
            if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
                throw new InvalidStoredDestinationException();
            }
            if (uri.getHost() == null || uri.getHost().isBlank() || uri.getUserInfo() != null) {
                throw new InvalidStoredDestinationException();
            }
            if (isSelfReferencing(uri)) throw new InvalidStoredDestinationException();
            return uri;
        } catch (IllegalArgumentException exception) {
            throw new InvalidStoredDestinationException();
        }
    }

    private boolean isSelfReferencing(URI destination) {
        return equalsIgnoreCase(destination.getScheme(), publicBaseUri.getScheme())
                && equalsIgnoreCase(destination.getHost(), publicBaseUri.getHost())
                && effectivePort(destination) == effectivePort(publicBaseUri)
                && isShortlyPath(destination.getPath());
    }

    private boolean isShortlyPath(String path) {
        return path != null && (path.equals("/")
                || path.startsWith("/r/")
                || path.matches("/[0-9A-Za-z]{1,64}"));
    }

    private int effectivePort(URI uri) {
        if (uri.getPort() != -1) return uri.getPort();
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private boolean equalsIgnoreCase(String left, String right) {
        return left != null && left.equalsIgnoreCase(right);
    }

    private boolean containsHeaderBreak(String value) {
        return value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0;
    }
}

package com.gogul.urlshortener.controller;

import java.net.URI;

import com.gogul.urlshortener.repository.UrlRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PublicRedirectController {

    private final UrlRepository urlRepository;

    public PublicRedirectController(UrlRepository urlRepository) {
        this.urlRepository = urlRepository;
    }

    @GetMapping("/r/{shortCode}")
    public ResponseEntity<Void> redirect(@PathVariable String shortCode) {
        var url = urlRepository.findByShortCode(shortCode).orElse(null);
        if (url == null) return ResponseEntity.<Void>notFound().build();
        return ResponseEntity.<Void>status(302).location(URI.create(url.originalUrl())).build();
    }
}

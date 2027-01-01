package com.gogul.urlshortener.controller;

import com.gogul.urlshortener.dto.CreateLinkRequest;
import com.gogul.urlshortener.dto.CreateLinkResponse;
import com.gogul.urlshortener.dto.LinkPageResponse;
import com.gogul.urlshortener.exception.InvalidIdempotencyKeyException;
import com.gogul.urlshortener.service.LinkService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;

@RestController
@RequestMapping("/api/links")
public class LinkController {

    private final LinkService linkService;

    public LinkController(LinkService linkService) {
        this.linkService = linkService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreateLinkResponse createLink(
            @Valid @RequestBody CreateLinkRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @AuthenticationPrincipal Jwt jwt) {
        if (idempotencyKey == null || !idempotencyKey.matches("[A-Za-z0-9._~-]{16,128}")) {
            throw new InvalidIdempotencyKeyException("Idempotency-Key must be 16 to 128 safe characters");
        }
        return linkService.createLink(request.destinationUrl(), currentUserId(jwt), idempotencyKey, request.alias(), request.expiresAt(), request.password());
    }

    @GetMapping("/availability")
    public java.util.Map<String, Boolean> availability(@RequestParam String alias) {
        return java.util.Map.of("available", linkService.available(alias));
    }

    @GetMapping
    public LinkPageResponse listLinks(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "newest") String sort) {
        return linkService.findLinksForUser(currentUserId(jwt), page, size, search, sort);
    }

    @org.springframework.web.bind.annotation.PatchMapping("/by-code/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void edit(@AuthenticationPrincipal Jwt jwt,@org.springframework.web.bind.annotation.PathVariable String code,
                     @RequestBody java.util.Map<String,String> body) {
        linkService.edit(currentUserId(jwt),code,body.get("destinationUrl"));
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/by-code/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal Jwt jwt,@org.springframework.web.bind.annotation.PathVariable String code) {
        linkService.remove(currentUserId(jwt),code);
    }

    private long currentUserId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}

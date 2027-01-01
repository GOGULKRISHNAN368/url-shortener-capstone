package com.gogul.urlshortener.controller;

import java.net.URI;
import java.util.*;
import com.gogul.urlshortener.service.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;

@RestController
public class PreviewController {
    private final RedirectService redirects;
    private final ShortCodeValidator validator;
    private final RedirectRateLimiter limiter;

    public PreviewController(RedirectService redirects,ShortCodeValidator validator,RedirectRateLimiter limiter) {
        this.redirects=redirects;
        this.validator=validator;
        this.limiter=limiter;
    }

    @GetMapping("/api/preview/{code}")
    public ResponseEntity<?> preview(@PathVariable String code,HttpServletRequest request) {
        if (!validator.isValid(code)) return ResponseEntity.badRequest().cacheControl(CacheControl.noStore()).build();
        if (!limiter.allow(request.getRemoteAddr())) return ResponseEntity.status(429).cacheControl(CacheControl.noStore()).build();
        try {
            var found=redirects.resolveDetailed(code);
            if(found.isEmpty()) return ResponseEntity.notFound().build();
            var destination=URI.create(found.get().destination());
            var host=destination.getHost();
            boolean warning=!"https".equalsIgnoreCase(destination.getScheme()) || host.contains("xn--")
                    || destination.getUserInfo()!=null || host.matches("[0-9.]+");
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(Map.of("host",host,"warning",warning,"locked",false));
        } catch(RedirectService.PasswordRequired protectedLink) {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("locked",true));
        }
    }
}

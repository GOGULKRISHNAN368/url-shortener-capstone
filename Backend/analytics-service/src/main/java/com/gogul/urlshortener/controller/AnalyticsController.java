package com.gogul.urlshortener.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.gogul.urlshortener.analytics.AnalyticsService;
import com.gogul.urlshortener.analytics.AnalyticsService.AnalyticsRange;
import com.gogul.urlshortener.dto.AnalyticsBreakdownResponse;
import com.gogul.urlshortener.dto.AnalyticsOverviewResponse;
import com.gogul.urlshortener.dto.AnalyticsPointResponse;
import com.gogul.urlshortener.dto.LinkAnalyticsResponse;
import com.gogul.urlshortener.dto.TopLinkAnalyticsResponse;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {
    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) { this.analyticsService = analyticsService; }

    @GetMapping("/overview")
    public AnalyticsOverviewResponse overview(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String from,
            @RequestParam(required = false) String to, @RequestParam(required = false) Long linkId) {
        AnalyticsRange range = analyticsService.range(from, to);
        return analyticsService.overview(userId(jwt), range, linkId);
    }

    @GetMapping("/timeline")
    public List<AnalyticsPointResponse> timeline(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String from,
            @RequestParam(required = false) String to, @RequestParam(defaultValue = "day") String granularity,
            @RequestParam(required = false) Long linkId) {
        AnalyticsRange range = analyticsService.range(from, to);
        return analyticsService.timeline(userId(jwt), range, linkId, granularity);
    }

    @GetMapping({"/devices", "/browsers", "/operating-systems", "/locations", "/referrers", "/traffic-types", "/models", "/sources", "/bot-categories", "/bot-reasons"})
    public List<AnalyticsBreakdownResponse> breakdown(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String from, @RequestParam(required = false) String to,
            @RequestParam(required = false) Long linkId, jakarta.servlet.http.HttpServletRequest request) {
        String type = request.getRequestURI().substring(request.getRequestURI().lastIndexOf('/') + 1);
        AnalyticsRange range = analyticsService.range(from, to);
        return analyticsService.breakdown(userId(jwt), range, linkId, type);
    }

    @GetMapping("/top-links")
    public List<TopLinkAnalyticsResponse> topLinks(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String from,
            @RequestParam(required = false) String to, @RequestParam(defaultValue = "10") int limit) {
        return analyticsService.topLinks(userId(jwt), analyticsService.range(from, to), limit);
    }

    @GetMapping("/links/{linkId}")
    public LinkAnalyticsResponse link(@AuthenticationPrincipal Jwt jwt, @PathVariable long linkId,
            @RequestParam(required = false) String from, @RequestParam(required = false) String to) {
        return analyticsService.link(userId(jwt), linkId, analyticsService.range(from, to));
    }

    @GetMapping(value = "/export", produces = "text/csv")
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String from,
            @RequestParam(required = false) String to, @RequestParam(required = false) Long linkId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.setContentDisposition(ContentDisposition.attachment().filename("shortly-analytics.csv").build());
        return ResponseEntity.ok().headers(headers)
                .body(analyticsService.export(userId(jwt), analyticsService.range(from, to), linkId).getBytes(StandardCharsets.UTF_8));
    }

    private long userId(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }
}

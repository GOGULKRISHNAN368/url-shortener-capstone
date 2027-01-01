package com.gogul.urlshortener.analytics;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ClickEventMetadataExtractor {

    private final byte[] visitorSecret;
    private final ClientIpResolver clientIpResolver;
    private final GeoIpService geoIpService;
    private final String wafBotHeader;
    private final boolean trustWafHeaders;

    public ClickEventMetadataExtractor(
            @Value("${app.analytics.visitor-hmac-secret:}") String visitorSecret,
            ClientIpResolver clientIpResolver,
            GeoIpService geoIpService,
            @Value("${app.analytics.waf-bot-header:X-Shortly-WAF-Bot}") String wafBotHeader,
            @Value("${app.analytics.trust-waf-headers:false}") boolean trustWafHeaders) {
        this.visitorSecret = visitorSecret == null ? new byte[0] : visitorSecret.getBytes(StandardCharsets.UTF_8);
        this.clientIpResolver = clientIpResolver;
        this.geoIpService = geoIpService;
        this.wafBotHeader = wafBotHeader;
        this.trustWafHeaders = trustWafHeaders;
    }

    public ClickEvent extract(ResolvedRedirect redirect, HttpServletRequest request) {
        String userAgent = bounded(request.getHeader("User-Agent"), 512, "Unknown");
        String clientIp = clientIpResolver.resolve(request);
        GeoLocation location = geoIpService.lookup(clientIp);
        return new ClickEvent(
                UUID.randomUUID(),
                1,
                redirect.linkId(),
                bounded(redirect.shortCode(), 64, "Unknown"),
                java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC),
                "GET",
                userAgent,
                referrerDomain(request.getHeader("Referer")),
                navigationHeaders(request),
                visitorHash(clientIp, userAgent),
                location.countryCode(),
                location.countryName(),
                location.city(),
                trustWafHeaders ? bounded(request.getHeader(wafBotHeader), 64, null) : null);
    }

    private Map<String, String> navigationHeaders(HttpServletRequest request) {
        Map<String, String> headers = new LinkedHashMap<>();
        for (String name : new String[]{"Accept", "Accept-Language", "Accept-Encoding", "Sec-Fetch-Site", "Sec-CH-UA", "Sec-CH-UA-Mobile", "Sec-CH-UA-Platform", "Sec-Fetch-Mode", "Sec-Fetch-Dest", "Purpose", "Sec-Purpose"}) {
            String value = bounded(request.getHeader(name), 128, null);
            if (value != null) headers.put(name.toLowerCase(Locale.ROOT), value);
        }
        return headers;
    }

    private String visitorHash(String clientIp, String userAgent) {
        if (visitorSecret.length == 0 || clientIp == null || clientIp.isBlank()) return "unknown";
        try {
            var mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(visitorSecret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((clientIp + "|" + userAgent).getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.InvalidKeyException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Could not create the analytics visitor identifier", exception);
        }
    }

    private String referrerDomain(String referer) {
        if (referer == null || referer.isBlank()) return null;
        try {
            java.net.URI uri = java.net.URI.create(referer);
            String host = uri.getHost();
            if (host == null || host.contains(":") || host.matches("[0-9.]+")) return null;
            return bounded(host, 255, null);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private String bounded(String value, int maxLength, String fallback) {
        if (value == null || value.isBlank()) return fallback;
        String trimmed = value.trim();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }
}

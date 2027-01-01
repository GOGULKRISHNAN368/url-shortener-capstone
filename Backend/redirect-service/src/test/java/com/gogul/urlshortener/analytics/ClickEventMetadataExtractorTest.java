package com.gogul.urlshortener.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;

class ClickEventMetadataExtractorTest {
    @Test
    void capturesBoundedMetadataWithoutRawIp() {
        ClientIpResolver ipResolver = mock(ClientIpResolver.class);
        GeoIpService geoIp = mock(GeoIpService.class);
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(ipResolver.resolve(request)).thenReturn("203.0.113.10");
        when(geoIp.lookup("203.0.113.10")).thenReturn(new GeoLocation("IN", "India", "Chennai"));
        when(request.getHeader("User-Agent")).thenReturn("Browser/1.0");
        when(request.getHeader("Referer")).thenReturn("https://example.com/articles?id=private");
        when(request.getHeader("Accept")).thenReturn("text/html");
        when(request.getHeader("Sec-CH-UA")).thenReturn("a".repeat(200));
        when(request.getHeader("Authorization")).thenReturn("fixture");
        when(request.getHeader("Cookie")).thenReturn("fixture");

        ClickEvent event = new ClickEventMetadataExtractor("analytics-secret", ipResolver, geoIp,
                "X-Shortly-WAF-Bot", false).extract(new ResolvedRedirect(7L, "abc123", "https://destination.example"), request);

        assertThat(event.linkId()).isEqualTo(7L);
        assertThat(event.requestMethod()).isEqualTo("GET");
        assertThat(event.referrerDomain()).isEqualTo("example.com");
        assertThat(event.navigationHeaders()).containsEntry("accept", "text/html");
        assertThat(event.visitorHash()).isNotEqualTo("203.0.113.10").hasSize(64);
        assertThat(event.countryCode()).isEqualTo("IN");
        assertThat(event.navigationHeaders()).doesNotContainKeys("cookie", "authorization");
        assertThat(event.navigationHeaders().get("sec-ch-ua")).hasSize(128);
        when(request.getHeader("Referer")).thenReturn("https://203.0.113.10/path");
        assertThat(new ClickEventMetadataExtractor("analytics-secret", ipResolver, geoIp,
                "X-Shortly-WAF-Bot", false).extract(new ResolvedRedirect(7L, "abc123", "https://destination.example"), request)
                .referrerDomain()).isNull();
    }
}

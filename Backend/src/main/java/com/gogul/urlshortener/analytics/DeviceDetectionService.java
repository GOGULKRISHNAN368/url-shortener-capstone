package com.gogul.urlshortener.analytics;

import nl.basjes.parse.useragent.UserAgentAnalyzer;
import org.springframework.stereotype.Component;

@Component
public class DeviceDetectionService {
    private final UserAgentAnalyzer analyzer = UserAgentAnalyzer.newBuilder()
            .hideMatcherLoadStats()
            .withCache(10_000)
            .build();

    public DeviceInfo detect(String userAgent) {
        String value = userAgent == null || userAgent.isBlank() ? "Unknown" : userAgent;
        try {
            var parsed = analyzer.parse(value);
            return new DeviceInfo(
                    known(parsed.getValue("DeviceClass")),
                    known(parsed.getValue("AgentName")),
                    known(parsed.getValue("AgentVersion")),
                    known(parsed.getValue("OperatingSystemName")),
                    known(parsed.getValue("OperatingSystemVersion")),
                    "true".equalsIgnoreCase(parsed.getValue("IsRobot")),
                    nullable(parsed.getValue("AgentName")));
        } catch (RuntimeException exception) {
            return new DeviceInfo("Unknown", "Unknown", "Unknown", "Unknown", "Unknown", false, null);
        }
    }

    private String known(String value) { return value == null || value.isBlank() ? "Unknown" : value; }
    private String nullable(String value) { return value == null || value.isBlank() || "Unknown".equalsIgnoreCase(value) ? null : value; }
}

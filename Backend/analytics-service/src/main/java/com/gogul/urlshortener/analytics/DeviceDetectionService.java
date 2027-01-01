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
                    nullable(parsed.getValue("AgentName")), model(parsed.getValue("DeviceName"), value));
        } catch (RuntimeException exception) {
            return new DeviceInfo("Unknown", "Unknown", "Unknown", "Unknown", "Unknown", false, null);
        }
    }

    // Report only explicit handset identifiers. Generic parser labels cannot identify a model.
    private String model(String name, String ua) {
        if (name == null || !ua.contains("Android")) return "Unknown";
        var match = java.util.regex.Pattern.compile("(?i)\\b(SM-[A-Z0-9]{3,12}|Pixel [0-9]{1,2}[a-z]?(?: Pro| XL)?|CPH[0-9]{4})\\b").matcher(ua);
        return match.find() && name.toLowerCase(java.util.Locale.ROOT).contains(match.group().toLowerCase(java.util.Locale.ROOT))
                ? match.group() : "Unknown";
    }

    private String known(String value) { return value == null || value.isBlank() ? "Unknown" : value; }
    private String nullable(String value) { return value == null || value.isBlank() || "Unknown".equalsIgnoreCase(value) ? null : value; }
}

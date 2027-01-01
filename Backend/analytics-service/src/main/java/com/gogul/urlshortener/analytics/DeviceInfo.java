package com.gogul.urlshortener.analytics;

public record DeviceInfo(
        String deviceType,
        String browser,
        String browserVersion,
        String operatingSystem,
        String operatingSystemVersion,
        boolean robot,
        String robotName) {
}

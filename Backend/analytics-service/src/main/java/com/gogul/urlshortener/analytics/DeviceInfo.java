package com.gogul.urlshortener.analytics;

public record DeviceInfo(
        String deviceType,
        String browser,
        String browserVersion,
        String operatingSystem,
        String operatingSystemVersion,
        boolean robot,
        String robotName,
        String model) {
    public DeviceInfo(String type, String browser, String version, String os, String osVersion, boolean robot, String name) {
        this(type, browser, version, os, osVersion, robot, name, "Unknown");
    }
}

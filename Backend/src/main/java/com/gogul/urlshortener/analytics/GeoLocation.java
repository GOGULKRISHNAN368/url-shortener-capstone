package com.gogul.urlshortener.analytics;

public record GeoLocation(String countryCode, String countryName, String city) {
    public static GeoLocation unknown() {
        return new GeoLocation(null, null, null);
    }
}

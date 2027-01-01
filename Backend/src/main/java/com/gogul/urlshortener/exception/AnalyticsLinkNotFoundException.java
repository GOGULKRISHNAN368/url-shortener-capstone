package com.gogul.urlshortener.exception;

public class AnalyticsLinkNotFoundException extends RuntimeException {
    public AnalyticsLinkNotFoundException() { super("Link analytics were not found"); }
}

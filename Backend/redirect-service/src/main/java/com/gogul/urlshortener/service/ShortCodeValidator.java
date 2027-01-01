package com.gogul.urlshortener.service;

import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

@Component
public class ShortCodeValidator {

    public static final int MAX_LENGTH = 64;
    private static final Pattern BASE62 = Pattern.compile("[0-9a-zA-Z]{1," + MAX_LENGTH + "}");

    public boolean isValid(String shortCode) {
        return shortCode != null && BASE62.matcher(shortCode).matches();
    }
}

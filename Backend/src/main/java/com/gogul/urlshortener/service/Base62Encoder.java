package com.gogul.urlshortener.service;

import org.springframework.stereotype.Component;

@Component
public class Base62Encoder {

    private static final char[] ALPHABET =
            "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ".toCharArray();

    public String encode(long value) {
        if (value == 0) {
            return "0";
        }

        StringBuilder encoded = new StringBuilder();
        long remaining = value;
        while (remaining > 0) {
            encoded.append(ALPHABET[(int) (remaining % ALPHABET.length)]);
            remaining /= ALPHABET.length;
        }
        return encoded.reverse().toString();
    }
}

package com.gogul.urlshortener.exception;

public class RedisAuthenticationServiceUnavailableException extends RuntimeException {

    public RedisAuthenticationServiceUnavailableException(Throwable cause) {
        super("Authentication session storage is temporarily unavailable", cause);
    }
}

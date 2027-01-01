package com.gogul.urlshortener.exception;

public class RedirectOverloadException extends RuntimeException {

    public RedirectOverloadException() {
        super("Short-link retrieval is temporarily busy");
    }
}

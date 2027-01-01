package com.gogul.urlshortener.exception;

public class InvalidStoredDestinationException extends RuntimeException {

    public InvalidStoredDestinationException() {
        super("The destination for this link is unavailable");
    }
}

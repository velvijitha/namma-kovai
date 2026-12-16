package com.nammakovai.common.exception;

/** Thrown by services when a request clashes with existing data. Becomes HTTP 409. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}

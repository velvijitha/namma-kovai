package com.nammakovai.common.exception;

/** Thrown when we do not know who the caller is (failed login, ended session). Becomes HTTP 401. */
public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException(String message) {
        super(message);
    }
}

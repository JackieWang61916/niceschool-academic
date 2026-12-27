package com.nsapi.niceschoolapi.common.exception;

public class InvalidAccountException extends IllegalArgumentException {
    public InvalidAccountException(String message) {
        super(message);
    }
}

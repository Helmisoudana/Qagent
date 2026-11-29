package com.demo.banque.exception;

public class OperationInvalideException extends RuntimeException {

    public OperationInvalideException(String message) {
        super(message);
    }
}

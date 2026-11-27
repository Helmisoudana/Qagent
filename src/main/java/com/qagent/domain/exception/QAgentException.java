/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.exception;

public class QAgentException extends RuntimeException {

    public QAgentException(String message) {
        super(message);
    }

    public QAgentException(String message, Throwable cause) {
        super(message, cause);
    }
}

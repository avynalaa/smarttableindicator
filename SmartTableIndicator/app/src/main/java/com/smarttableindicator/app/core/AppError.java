package com.smarttableindicator.app.core;

public class AppError {

    private final ErrorType type;
    private final String message;
    private final Throwable cause;

    public AppError(ErrorType type, String message, Throwable cause) {
        this.type = type;
        this.message = message;
        this.cause = cause;
    }

    public AppError(ErrorType type, String message) {
        this(type, message, null);
    }

    public ErrorType getType() {
        return type;
    }

    public String getMessage() {
        return message;
    }

    public Throwable getCause() {
        return cause;
    }

    public enum ErrorType {
        NETWORK,
        FIREBASE_DATABASE,
        FIREBASE_AUTH,
        VALIDATION,
        UNKNOWN
    }
}
package com.google.android.ump;

public class FormError {
    private final int errorCode;
    private final String message;

    public FormError(int errorCode, String message) {
        this.errorCode = errorCode;
        this.message = message != null ? message : "";
    }

    public int getErrorCode() {
        return errorCode;
    }

    public String getMessage() {
        return message;
    }
}

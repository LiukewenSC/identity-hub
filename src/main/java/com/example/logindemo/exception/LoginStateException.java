package com.example.logindemo.exception;

public class LoginStateException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String customMessage;

    public LoginStateException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
        this.customMessage = null;
    }

    public LoginStateException(ErrorCode errorCode, String customMessage) {
        super(customMessage);
        this.errorCode = errorCode;
        this.customMessage = customMessage;
    }

    public String getCode() {
        return errorCode.getCode();
    }

    @Override
    public String getMessage() {
        return customMessage != null ? customMessage : errorCode.getMessage();
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}

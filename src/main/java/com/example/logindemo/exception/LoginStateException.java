package com.example.logindemo.exception;

public class LoginStateException extends RuntimeException {

    private final String code;

    public LoginStateException(String message) {
        super(message);
        this.code = "LOGIN_STATE_ERROR";
    }

    public LoginStateException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}

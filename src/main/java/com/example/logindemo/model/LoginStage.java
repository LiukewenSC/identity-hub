package com.example.logindemo.model;

public enum LoginStage {
    WAIT_STEP1_AUTHN,
    WAIT_STEP2_AUTHN,
    WAIT_CHANGE_PASSWORD,
    LOGIN_COMPLETE,
    FINISHED;

    public static LoginStage next(LoginStage current) {
        if (current == FINISHED) {
            return FINISHED;
        }
        int nextOrd = current.ordinal() + 1;
        if (nextOrd >= values().length) {
            return LOGIN_COMPLETE;
        }
        return values()[nextOrd];
    }

    public static boolean isComplete(LoginStage stage) {
        return stage == LOGIN_COMPLETE;
    }

    public static boolean isFinal(LoginStage stage) {
        return stage == FINISHED;
    }
}

package com.example.logindemo.exception;

/**
 * 登录态参数解析异常：由 LoginStateResolver 在加载与校验 {@code @LoginStateParam}
 * 时抛出（格式非法、过期、已结束、会话绑定不匹配等），由 GlobalExceptionHandler
 * 单独处理并转换为 API 响应。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class LoginStateException extends RuntimeException {

    /** 业务错误码，决定响应中的 code 与默认提示语。 */
    private final ErrorCode errorCode;

    /** 自定义错误消息；为 null 时回退到错误码的默认消息。 */
    private final String customMessage;

    /** 使用错误码的默认消息构造异常。 */
    public LoginStateException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
        this.customMessage = null;
    }

    /** 使用自定义消息构造异常，覆盖错误码的默认消息。 */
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

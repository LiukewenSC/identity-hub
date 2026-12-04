package com.example.logindemo.model;

import java.util.UUID;

/**
 * 统一 API 响应包装：成功与失败都通过 success/code/message 表达，
 * requestId 用于串联单次请求的日志。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class ApiResult<T> {

    /** 是否成功。 */
    private boolean success;

    /** 业务状态码；成功固定为 200，失败使用 ErrorCode 的 code。 */
    private String code;

    /** 提示消息；成功固定为 OK，失败使用错误码消息或自定义消息。 */
    private String message;

    /** 请求标识，构造时生成 16 位随机串，便于日志排查。 */
    private String requestId;

    /** 业务数据载荷，失败时为 null。 */
    private T data;

    /** 生成 16 位随机 requestId。 */
    public ApiResult() {
        this.requestId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    /** 构造携带数据的成功响应。 */
    public static <T> ApiResult<T> ok(T data) {
        ApiResult<T> result = new ApiResult<>();
        result.success = true;
        result.code = "200";
        result.message = "OK";
        result.data = data;
        return result;
    }

    /** 构造无数据的成功响应。 */
    public static <T> ApiResult<T> ok() {
        return ok(null);
    }

    /** 构造失败响应，携带错误码与消息。 */
    public static <T> ApiResult<T> error(String code, String message) {
        ApiResult<T> result = new ApiResult<>();
        result.success = false;
        result.code = code;
        result.message = message;
        return result;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getRequestId() {
        return requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }
}

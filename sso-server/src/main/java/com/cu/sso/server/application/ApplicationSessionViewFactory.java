package com.cu.sso.server.application;

import com.cu.sso.application.core.model.ApplicationPluginInstanceView;
import com.cu.sso.application.core.model.ApplicationSessionView;
import com.cu.sso.application.core.model.KeyValue;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.model.LoginState;
import com.cu.sso.server.model.SpCodePayload;
import java.util.List;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * 把宿主登录态与通用应用视图转换为应用插件可消费的会话视图。
 * 回跳地址与完整授权参数来自登录态中持久化的 sp_code 载荷。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Component
public class ApplicationSessionViewFactory {

    /** JSON 处理器，用于解析登录态中持久化的授权上下文。 */
    private final ObjectMapper objectMapper;

    public ApplicationSessionViewFactory(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 构造插件会话视图。直接登录没有 SP 载荷时，回跳地址与参数为空，
     * 由插件自行决定默认回跳目标。
     */
    public ApplicationSessionView from(LoginState loginState, ApplicationPluginInstanceView application) {
        SpCodePayload payload = parsePayload(loginState.getSpCodePayload());

        String redirectUri = payload == null ? null : payload.getSpRedirectUrl();
        String httpMethod = payload == null ? null : payload.getHttpMethod();
        List<KeyValue> parameters = payload == null ? List.of() : List.copyOf(payload.getParameters());

        return new ApplicationSessionView(
                application,
                loginState.getLoginStateId(),
                loginState.getUdAccountUuid(),
                loginState.getBindSessionId(),
                redirectUri,
                httpMethod,
                parameters);
    }

    /** 解析登录态中持久化的授权上下文；缺失表示直接登录。 */
    private SpCodePayload parsePayload(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, SpCodePayload.class);
        } catch (JacksonException e) {
            throw new BusinessException(ErrorCode.INVALID_SP_CODE, "Failed to parse spCodePayload");
        }
    }

}

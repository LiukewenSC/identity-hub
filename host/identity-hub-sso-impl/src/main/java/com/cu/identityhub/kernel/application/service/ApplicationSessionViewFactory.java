package com.cu.identityhub.kernel.application.service;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.KeyValue;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.kernel.login.domain.LoginState;
import com.cu.identityhub.kernel.login.domain.SpCodePayload;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.cu.identityhub.kernel.login.error.LoginErrors;

/**
 * 把宿主登录态与通用应用视图转换为应用插件可消费的会话视图。
 * 回跳地址与完整授权参数来自登录态中持久化的 sp_code 载荷。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Component
public class ApplicationSessionViewFactory {

    /** 授权上下文解析失败诊断日志；只记录异常类型，不记录协议载荷。 */
    private static final Logger log = LoggerFactory.getLogger(ApplicationSessionViewFactory.class);

    /** JSON 处理器，用于解析登录态中持久化的授权上下文。 */
    private final ObjectMapper objectMapper;

    /** 用户目录，用于补全对外声明的工号。 */
    private final UserDirectory userDirectory;

    public ApplicationSessionViewFactory(ObjectMapper objectMapper, UserDirectory userDirectory) {
        this.objectMapper = objectMapper;
        this.userDirectory = userDirectory;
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
        Long userId = loginState.getUserId();
        String employeeNo = userId == null ? null
                : userDirectory.findById(userId).map(user -> user.getEmployeeNo()).orElse(null);

        return new ApplicationSessionView(
                application,
                loginState.getLoginStateId(),
                userId == null ? 0L : userId,
                employeeNo,
                loginState.getBindSessionId(),
                new ParsedAuthorizationRequest(redirectUri, httpMethod, parameters));
    }

    /** 解析登录态中持久化的授权上下文；缺失表示直接登录。 */
    private SpCodePayload parsePayload(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, SpCodePayload.class);
        } catch (JacksonException e) {
            log.warn("Failed to parse persisted spCodePayload: exception={}",
                    e.getClass().getSimpleName());
            throw new BusinessException(LoginErrors.INVALID_SP_CODE, "Failed to parse spCodePayload");
        }
    }

}

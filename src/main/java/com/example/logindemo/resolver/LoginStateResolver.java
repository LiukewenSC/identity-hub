package com.example.logindemo.resolver;

import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.exception.LoginStateException;
import com.example.logindemo.filter.CachedBodyRequestWrapper;
import com.example.logindemo.model.LoginStage;
import com.example.logindemo.model.LoginState;
import com.example.logindemo.repository.LoginSessionRepository;
import com.example.logindemo.repository.LoginStateRepository;
import com.example.logindemo.service.impl.SessionCookieManager;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * 登录态参数解析器：从 GET 查询参数或 POST JSON body 中提取 loginStateId，
 * 加载并校验登录态（LS_ 格式、未过期、未 FINISHED、会话绑定一致）。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Component
public class LoginStateResolver implements HandlerMethodArgumentResolver {

    /** 登录态仓储。 */
    private final LoginStateRepository loginStateRepository;

    /** 登录会话仓储，用于校验绑定会话仍然存在。 */
    private final LoginSessionRepository loginSessionRepository;

    /** 会话 cookie 读写器，用于比对绑定会话。 */
    private final SessionCookieManager sessionCookieManager;

    /** JSON 解析器，用于从请求体提取 loginStateId。 */
    private final ObjectMapper objectMapper;

    public LoginStateResolver(LoginStateRepository loginStateRepository,
                              LoginSessionRepository loginSessionRepository,
                              SessionCookieManager sessionCookieManager,
                              ObjectMapper objectMapper) {
        this.loginStateRepository = loginStateRepository;
        this.loginSessionRepository = loginSessionRepository;
        this.sessionCookieManager = sessionCookieManager;
        this.objectMapper = objectMapper;
    }

    /** 仅解析标注了 {@link LoginStateParam} 的参数。 */
    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(LoginStateParam.class);
    }

    /**
     * 解析步骤：GET 取 loginStateId 查询参数、POST 取 JSON body；校验 LS_ 前缀；
     * 加载未过期登录态；拒绝 FINISHED；当登录态绑定会话时要求 cookie 会话一致且仍存在。
     */
    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        HttpServletRequest request = webRequest.getNativeRequest(HttpServletRequest.class);
        if (request == null) {
            throw new LoginStateException(ErrorCode.INVALID_LOGIN_STATE, "Unable to obtain HttpServletRequest");
        }

        // 1. Extract loginStateId
        String loginStateId = null;
        if ("GET".equalsIgnoreCase(request.getMethod())) {
            loginStateId = request.getParameter("loginStateId");
        } else if ("POST".equalsIgnoreCase(request.getMethod())) {
            loginStateId = extractLoginStateIdFromBody(request);
        }

        // 2. Validate format
        if (loginStateId == null || !loginStateId.startsWith("LS_")) {
            throw new LoginStateException(ErrorCode.INVALID_LOGIN_STATE_FORMAT);
        }

        // 3. Load from repository (includes expiry check)
        LoginState loginState = loginStateRepository.findById(loginStateId)
                .orElseThrow(() -> new LoginStateException(ErrorCode.INVALID_LOGIN_STATE));

        // 4. Reject if FINISHED
        if (LoginStage.isFinal(loginState.getStage())) {
            throw new LoginStateException(ErrorCode.LOGIN_STATE_ALREADY_FINISHED);
        }

        // 5. Session binding check (P5 security requirement)
        if (loginState.getBindSessionId() != null) {
            String cookieSessionId = sessionCookieManager.readSessionId(request);
            if (cookieSessionId == null || !cookieSessionId.equals(loginState.getBindSessionId())) {
                throw new LoginStateException(ErrorCode.SESSION_BINDING_MISMATCH);
            }
            if (loginSessionRepository.findById(cookieSessionId).isEmpty()) {
                throw new LoginStateException(ErrorCode.SESSION_NOT_FOUND);
            }
        }

        return loginState;
    }

    /** 从缓存的 JSON 请求体中读取 loginStateId 字段；解析失败返回 null。 */
    private String extractLoginStateIdFromBody(HttpServletRequest request) {
        try {
            if (request instanceof CachedBodyRequestWrapper wrapper) {
                byte[] body = wrapper.getCachedBody();
                if (body == null || body.length == 0) {
                    return null;
                }
                JsonNode node = objectMapper.readTree(body);
                JsonNode loginStateIdNode = node.get("loginStateId");
                if (loginStateIdNode != null && loginStateIdNode.isTextual()) {
                    return loginStateIdNode.asText();
                }
            }
        } catch (Exception e) {
            // Failed to parse body - return null
        }
        return null;
    }
}

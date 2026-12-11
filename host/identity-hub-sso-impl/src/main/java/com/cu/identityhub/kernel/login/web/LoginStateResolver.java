package com.cu.identityhub.kernel.login.web;

import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.kernel.login.error.LoginStateException;
import com.cu.identityhub.kernel.web.filter.CachedBodyRequestWrapper;
import com.cu.identityhub.kernel.login.domain.LoginStage;
import com.cu.identityhub.kernel.login.domain.LoginState;
import com.cu.identityhub.kernel.login.domain.LoginStateContext;
import com.cu.identityhub.kernel.login.service.LoginStateBindingService;
import com.cu.identityhub.kernel.web.security.SessionCookieManager;
import com.cu.identityhub.kernel.login.store.LoginSessionStore;
import com.cu.identityhub.kernel.login.store.LoginStateStore;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.cu.identityhub.kernel.login.error.LoginErrors;

/**
 * 登录态参数解析器：从 GET 查询参数或 POST JSON body 中提取 loginStateId，
 * 加载并校验登录态（LS_ 格式、未过期、未 FINISHED、会话绑定一致）。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Component
public class LoginStateResolver implements HandlerMethodArgumentResolver {

    /** 请求体解析诊断日志；只记录异常类型，不记录请求体内容。 */
    private static final Logger log = LoggerFactory.getLogger(LoginStateResolver.class);

    /** 登录态缓存 Store。 */
    private final LoginStateStore loginStateStore;

    /** 登录会话缓存 Store。 */
    private final LoginSessionStore loginSessionStore;

    /** 会话 cookie 读写器，用于比对绑定会话。 */
    private final SessionCookieManager sessionCookieManager;

    /** 登录态浏览器绑定服务。 */
    private final LoginStateBindingService loginStateBindingService;

    /** JSON 解析器，用于从请求体提取 loginStateId。 */
    private final ObjectMapper objectMapper;

    public LoginStateResolver(LoginStateStore loginStateStore,
                              LoginSessionStore loginSessionStore,
                              SessionCookieManager sessionCookieManager,
                              LoginStateBindingService loginStateBindingService,
                              ObjectMapper objectMapper) {
        this.loginStateStore = loginStateStore;
        this.loginSessionStore = loginSessionStore;
        this.sessionCookieManager = sessionCookieManager;
        this.loginStateBindingService = loginStateBindingService;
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
            throw new LoginStateException(LoginErrors.INVALID_LOGIN_STATE, "Unable to obtain HttpServletRequest");
        }

        // 1. 按请求方法提取登录态 ID；GET 只读查询参数，POST 只读 JSON body。
        String loginStateId = null;
        if ("GET".equalsIgnoreCase(request.getMethod())) {
            loginStateId = request.getParameter("loginStateId");
        } else if ("POST".equalsIgnoreCase(request.getMethod())) {
            loginStateId = extractLoginStateIdFromBody(request);
        }

        // 2. 只接受 LS_ 前缀，提前拒绝明显伪造或缺失的 ID。
        if (loginStateId == null || !loginStateId.startsWith("LS_")) {
            throw new LoginStateException(LoginErrors.INVALID_LOGIN_STATE_FORMAT);
        }

        // 3. 缓存读取同时按 TTL 过滤，已过期与不存在都会按无效登录态处理。
        CacheEntry<LoginState> entry = loginStateStore.findById(loginStateId)
                .orElseThrow(() -> new LoginStateException(LoginErrors.INVALID_LOGIN_STATE));
        LoginState loginState = entry.value();

        // 4. FINISHED 表示结果已被消费，不能再次查询步骤或继续操作。
        if (LoginStage.isFinal(loginState.getStage())) {
            throw new LoginStateException(LoginErrors.LOGIN_STATE_ALREADY_FINISHED);
        }

        // 登录态必须由发起浏览器的 HttpOnly Cookie 持有者继续操作。
        if (!loginStateBindingService.verify(loginState, request)) {
            throw new LoginStateException(LoginErrors.INVALID_LOGIN_STATE,
                    "Login flow does not belong to this browser");
        }

        // 5. 已绑定会话的登录态只能由同一 cookie 持有者继续使用。
        if (loginState.getBindSessionId() != null) {
            String cookieSessionId = sessionCookieManager.readSessionId(request);
            if (cookieSessionId == null || !cookieSessionId.equals(loginState.getBindSessionId())) {
                throw new LoginStateException(LoginErrors.SESSION_BINDING_MISMATCH);
            }
            // 再查一次会话，防止 cookie 虽匹配但缓存中的会话已过期、被删除或被用户撤销。
            if (loginSessionStore.findById(cookieSessionId).isEmpty()) {
                throw new LoginStateException(LoginErrors.SESSION_NOT_FOUND);
            }
        }

        // 解析器返回完整聚合与 revision，由各服务方法自行校验阶段并做 CAS。
        return new LoginStateContext(loginState, entry.revision());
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
                if (loginStateIdNode != null && loginStateIdNode.isString()) {
                    return loginStateIdNode.asString();
                }
            }
        } catch (Exception e) {
            // 解析失败返回 null，由后续登录态校验统一拒绝。
            log.debug("Failed to parse loginStateId from request body: exception={}",
                    e.getClass().getSimpleName());
        }
        return null;
    }
}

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

@Component
public class LoginStateResolver implements HandlerMethodArgumentResolver {

    private final LoginStateRepository loginStateRepository;
    private final LoginSessionRepository loginSessionRepository;
    private final SessionCookieManager sessionCookieManager;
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

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(LoginStateParam.class);
    }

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

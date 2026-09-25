package com.example.logindemo.controller;

import com.example.logindemo.controller.dto.BeginAuthResponse;
import com.example.logindemo.controller.dto.FinishAuthResult;
import com.example.logindemo.controller.dto.ListAuthResponse;
import com.example.logindemo.filter.CachedBodyRequestWrapper;
import com.example.logindemo.model.ApiResult;
import com.example.logindemo.model.LoginState;
import com.example.logindemo.resolver.LoginStateParam;
import com.example.logindemo.service.BeginAuthResult;
import com.example.logindemo.service.ListAuthResult;
import com.example.logindemo.service.LoginService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/open/v2.0/public/login")
public class LoginAuthController {

    private final LoginService loginService;
    private final ObjectMapper objectMapper;

    public LoginAuthController(LoginService loginService, ObjectMapper objectMapper) {
        this.loginService = loginService;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/list_first_authns")
    public ApiResult<ListAuthResponse> listFirstAuthns(@LoginStateParam LoginState loginState) {
        ListAuthResult result = loginService.listFirstAuthns(loginState);
        return ApiResult.ok(new ListAuthResponse(result.getAppSecurityLevel(), result.getItems()));
    }

    @GetMapping("/begin_first_auth")
    public ApiResult<BeginAuthResponse> beginFirstAuth(
            @LoginStateParam LoginState loginState,
            @RequestParam String enterpriseAuthId,
            @RequestParam(required = false) String redirectUri) {
        BeginAuthResult result = loginService.beginFirstAuth(loginState, enterpriseAuthId, redirectUri);
        return ApiResult.ok(new BeginAuthResponse(result.getLocationURL(), result.getTraceId()));
    }

    @PostMapping("/finish_first_auth")
    public ApiResult<FinishAuthResult> finishFirstAuth(
            @LoginStateParam LoginState loginState,
            HttpServletRequest request, HttpServletResponse response) {
        String traceId = extractTraceIdFromBody(request);
        FinishAuthResult result = loginService.finishFirstAuth(loginState, traceId, request, response);
        return ApiResult.ok(result);
    }

    private String extractTraceIdFromBody(HttpServletRequest request) {
        try {
            if (request instanceof CachedBodyRequestWrapper wrapper) {
                byte[] body = wrapper.getCachedBody();
                if (body != null && body.length > 0) {
                    JsonNode node = objectMapper.readTree(body);
                    JsonNode traceIdNode = node.get("traceId");
                    if (traceIdNode != null && traceIdNode.isTextual()) {
                        return traceIdNode.asText();
                    }
                }
            }
        } catch (Exception e) {
            // ignore
        }
        return null;
    }
}

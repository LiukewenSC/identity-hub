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

/**
 * 登录认证端点：列出、发起与完成第一步认证，
 * 路径前缀 /api/open/v2.0/public/login。
 *
 * @author kewen
 * @since 2026-09-25
 */
@RestController
@RequestMapping("/api/open/v2.0/public/login")
public class LoginAuthController {

    /** 登录流程服务。 */
    private final LoginService loginService;

    /** JSON 解析器，用于从缓存请求体中提取 traceId。 */
    private final ObjectMapper objectMapper;

    public LoginAuthController(LoginService loginService, ObjectMapper objectMapper) {
        this.loginService = loginService;
        this.objectMapper = objectMapper;
    }

    /** 列出当前登录态可用的第一步认证源（仅 WAIT_STEP1_AUTHN 阶段）。 */
    @GetMapping("/list_first_authns")
    public ApiResult<ListAuthResponse> listFirstAuthns(@LoginStateParam LoginState loginState) {
        ListAuthResult result = loginService.listFirstAuthns(loginState);
        return ApiResult.ok(new ListAuthResponse(result.getAppSecurityLevel(), result.getItems()));
    }

    /** 发起第一步认证：校验认证源后创建轨迹，返回认证入口 URL 与 traceId。 */
    @GetMapping("/begin_first_auth")
    public ApiResult<BeginAuthResponse> beginFirstAuth(
            @LoginStateParam LoginState loginState,
            @RequestParam String enterpriseAuthId,
            @RequestParam(required = false) String redirectUri) {
        BeginAuthResult result = loginService.beginFirstAuth(loginState, enterpriseAuthId, redirectUri);
        return ApiResult.ok(new BeginAuthResponse(result.getLocationURL(), result.getTraceId()));
    }

    /** 完成第一步认证：traceId 从缓存请求体提取，消费轨迹并推进状态机。 */
    @PostMapping("/finish_first_auth")
    public ApiResult<FinishAuthResult> finishFirstAuth(
            @LoginStateParam LoginState loginState,
            HttpServletRequest request, HttpServletResponse response) {
        String traceId = extractTraceIdFromBody(request);
        FinishAuthResult result = loginService.finishFirstAuth(loginState, traceId, request, response);
        return ApiResult.ok(result);
    }

    /** 从缓存的 JSON 请求体中读取 traceId；解析失败返回 null。 */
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
            // 忽略解析异常
        }
        return null;
    }
}

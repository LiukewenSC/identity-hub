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
        // 参数解析器已加载并校验登录态，服务层再检查阶段、筛选插件并写入认证源白名单。
        ListAuthResult result = loginService.listFirstAuthns(loginState);
        return ApiResult.ok(new ListAuthResponse(result.getAppSecurityLevel(), result.getItems()));
    }

    /** 发起第一步认证：校验认证源后创建轨迹，返回认证入口 URL 与 traceId。 */
    @GetMapping("/begin_first_auth")
    public ApiResult<BeginAuthResponse> beginFirstAuth(
            @LoginStateParam LoginState loginState,
            @RequestParam String enterpriseAuthId,
            @RequestParam(required = false) String redirectUri) {
        // enterpriseAuthId 用于选择认证源，redirectUri 交由插件处理；控制器不承载业务校验。
        BeginAuthResult result = loginService.beginFirstAuth(loginState, enterpriseAuthId, redirectUri);
        return ApiResult.ok(new BeginAuthResponse(result.getLocationURL(), result.getTraceId()));
    }

    /** 完成第一步认证：traceId 从缓存请求体提取，消费轨迹并推进状态机。 */
    @PostMapping("/finish_first_auth")
    public ApiResult<FinishAuthResult> finishFirstAuth(
            @LoginStateParam LoginState loginState,
            HttpServletRequest request, HttpServletResponse response) {
        // 不通过 @RequestBody 绑定 DTO，避免过滤器已缓存的请求体被提前消耗。
        String traceId = extractTraceIdFromBody(request);
        // 服务层消费 trace 后可能写会话 cookie，因此必须透传当前响应。
        FinishAuthResult result = loginService.finishFirstAuth(loginState, traceId, request, response);
        return ApiResult.ok(result);
    }

    /** 从缓存的 JSON 请求体中读取 traceId；解析失败返回 null。 */
    private String extractTraceIdFromBody(HttpServletRequest request) {
        try {
            if (request instanceof CachedBodyRequestWrapper wrapper) {
                byte[] body = wrapper.getCachedBody();
                // 空请求体或没有文本 traceId 时交给服务层按无效轨迹处理。
                if (body != null && body.length > 0) {
                    JsonNode node = objectMapper.readTree(body);
                    JsonNode traceIdNode = node.get("traceId");
                    if (traceIdNode != null && traceIdNode.isTextual()) {
                        return traceIdNode.asText();
                    }
                }
            }
        } catch (Exception e) {
            // JSON 损坏不作为控制器异常抛出，统一由服务层的轨迹查询返回业务错误。
            // 忽略解析异常
        }
        return null;
    }
}

package com.cu.identityhub.kernel.login.api;

import com.cu.identityhub.kernel.login.api.dto.BeginAuthResp;
import com.cu.identityhub.kernel.login.api.dto.FinishAuthResp;
import com.cu.identityhub.kernel.login.service.FinishAuthResult;
import com.cu.identityhub.kernel.login.api.dto.ListAuthResp;
import com.cu.identityhub.kernel.web.filter.CachedBodyRequestWrapper;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.kernel.login.domain.LoginStateContext;
import com.cu.identityhub.kernel.login.web.LoginStateParam;
import com.cu.identityhub.kernel.login.service.BeginAuthResult;
import com.cu.identityhub.kernel.login.service.ListAuthResult;
import com.cu.identityhub.kernel.login.service.AuthenticationSourceIconResult;
import com.cu.identityhub.kernel.login.service.LoginService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * 登录认证端点：列出、发起与完成第一步与第二步认证，
 * 路径前缀 /api/open/v2.0/public/login。
 *
 * @author kewen
 * @since 2026-09-25
 */
@RestController
@RequestMapping("/api/open/v2.0/public/login")
public class LoginAuthController {

    /** 请求体解析诊断日志；只记录异常类型，不记录请求体内容。 */
    private static final Logger log = LoggerFactory.getLogger(LoginAuthController.class);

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
    public ApiResult<ListAuthResp> listFirstAuthns(@LoginStateParam LoginStateContext context) {
        // 参数解析器已加载并校验登录态，服务层再检查阶段、筛选插件并写入认证源白名单。
        ListAuthResult result = loginService.listFirstAuthns(context);
        return ApiResult.ok(new ListAuthResp(result.getAppSecurityLevel(), result.getItems()));
    }

    /**
     * 取回认证源有效图片（公开取流，位图内联，支持 ETag 条件请求）。
     * 登录页在拿到实例标识后按此端点渲染图标；图片不可用时返回 404，前端回退占位且不阻断选择流程。
     * 本端点不要求登录态：图标是公开展示素材，服务层以“已启用且插件已加载”为门卫。
     */
    @GetMapping("/authentication-source-icon/{authenticationPluginInstanceId}")
    public ResponseEntity<byte[]> authenticationSourceIcon(
            @PathVariable String authenticationPluginInstanceId, HttpServletRequest request) {
        Optional<AuthenticationSourceIconResult> image =
                loginService.resolveAuthenticationSourceIcon(authenticationPluginInstanceId);
        if (image.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        String etag = "\"" + image.get().sha256Hex() + "\"";
        if (etag.equals(request.getHeader(HttpHeaders.IF_NONE_MATCH))) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.get().contentType()))
                .header(HttpHeaders.ETAG, etag)
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePrivate())
                .body(image.get().content());
    }

    /** 发起第一步认证：校验认证源后创建轨迹，返回认证入口 URL 与 traceId。 */
    @GetMapping("/begin_first_auth")
    public ApiResult<BeginAuthResp> beginFirstAuth(
            @LoginStateParam LoginStateContext context,
            @RequestParam String authenticationPluginInstanceId,
            @RequestParam(required = false) String redirectUri) {
        // authenticationPluginInstanceId 用于选择认证源，redirectUri 交由插件处理；控制器不承载业务校验。
        BeginAuthResult result = loginService.beginFirstAuth(context, authenticationPluginInstanceId, redirectUri);
        return ApiResult.ok(new BeginAuthResp(result.getLocationURL(), result.getTraceId()));
    }

    /** 完成第一步认证：traceId 从缓存请求体提取，校验轨迹并推进状态机。 */
    @PostMapping("/finish_first_auth")
    public ApiResult<FinishAuthResp> finishFirstAuth(
            @LoginStateParam LoginStateContext context,
            HttpServletRequest request, HttpServletResponse response) {
        // 不通过 @RequestBody 绑定 DTO，避免过滤器已缓存的请求体被提前消耗。
        String traceId = extractTraceIdFromBody(request);
        // 登录态 CAS 成功后可能写会话 cookie，因此必须透传当前响应。
        FinishAuthResult result = loginService.finishFirstAuth(context, traceId, request, response);
        return ApiResult.ok(new FinishAuthResp(
                result.getCurrentSteps(), result.isNeedBind(), result.isNeedComplement(), result.getRedirectUri()));
    }

    /** 列出当前登录态可用的第二步认证源（仅 WAIT_STEP2_AUTHN 阶段）。 */
    @GetMapping("/list_second_authns")
    public ApiResult<ListAuthResp> listSecondAuthns(@LoginStateParam LoginStateContext context) {
        // 与第一步共用列表响应形状，前端按阶段切换数据源即可，不需要第二套渲染结构。
        ListAuthResult result = loginService.listSecondAuthns(context);
        return ApiResult.ok(new ListAuthResp(result.getAppSecurityLevel(), result.getItems()));
    }

    /** 发起第二步认证：校验认证源后创建携带预期身份的轨迹，返回认证入口 URL 与 traceId。 */
    @GetMapping("/begin_second_auth")
    public ApiResult<BeginAuthResp> beginSecondAuth(
            @LoginStateParam LoginStateContext context,
            @RequestParam String authenticationPluginInstanceId,
            @RequestParam(required = false) String redirectUri) {
        BeginAuthResult result = loginService.beginSecondAuth(context, authenticationPluginInstanceId, redirectUri);
        return ApiResult.ok(new BeginAuthResp(result.getLocationURL(), result.getTraceId()));
    }

    /** 完成第二步认证：traceId 从缓存请求体提取，校验身份一致性并推进状态机。 */
    @PostMapping("/finish_second_auth")
    public ApiResult<FinishAuthResp> finishSecondAuth(
            @LoginStateParam LoginStateContext context,
            HttpServletRequest request, HttpServletResponse response) {
        // 与第一步完成共用请求体提取方式，避免过滤器已缓存的请求体被提前消耗。
        String traceId = extractTraceIdFromBody(request);
        FinishAuthResult result = loginService.finishSecondAuth(context, traceId, request, response);
        return ApiResult.ok(new FinishAuthResp(
                result.getCurrentSteps(), result.isNeedBind(), result.isNeedComplement(), result.getRedirectUri()));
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
                    if (traceIdNode != null && traceIdNode.isString()) {
                        return traceIdNode.asString();
                    }
                }
            }
        } catch (Exception e) {
            // JSON 损坏不作为控制器异常抛出，统一由服务层的轨迹查询返回业务错误。
            log.debug("Failed to parse traceId from request body: exception={}",
                    e.getClass().getSimpleName());
        }
        return null;
    }
}

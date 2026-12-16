package com.cu.identityhub.plugin.application.oauth2.support;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * OAuth2/OIDC scope 共享执法：授权入口的子集校验、授权码协议数据中已授予
 * scope 的读取回退，以及 scope 到对外声明的统一映射。
 *
 * <p>声明映射只在此定义一份，userinfo 与 id_token 附加声明共用
 * {@link #isClaimGranted(String, String)} 过滤，避免两处口径漂移：
 * {@code sub} 恒授予；{@code profile} 授予资料类声明；{@code email} 授予
 * 邮箱；{@code phone} 授予手机号；其余未知 scope 不产生额外声明。</p>
 *
 * @author kewen
 * @since 2026-12-16
 */
public final class OAuth2ScopeSupport {

    /** 协议数据解析失败诊断日志；只记录异常类型，不记录 scope 或授权码。 */
    private static final Logger log = LoggerFactory.getLogger(OAuth2ScopeSupport.class);

    /** {@code profile} scope 授予的声明。 */
    public static final List<String> PROFILE_CLAIMS =
            List.of("preferred_username", "name", "employee_no", "dept_code", "dept_codes");

    /** {@code email} scope 授予的声明。 */
    public static final List<String> EMAIL_CLAIMS = List.of("email");

    /** {@code phone} scope 授予的声明。 */
    public static final List<String> PHONE_CLAIMS = List.of("phone_number");

    private OAuth2ScopeSupport() {
    }

    /**
     * 把空格分隔的 scope 字符串拆为去重保序的取值列表；空/空白返回空列表。
     *
     * @param scope 空格分隔的 scope 字符串，可为 null
     * @return 拆分后的 scope 取值
     */
    public static List<String> parseScopes(String scope) {
        if (scope == null || scope.isBlank()) {
            return List.of();
        }
        Set<String> values = new LinkedHashSet<>();
        for (String value : scope.trim().split("\\s+")) {
            if (!value.isBlank()) {
                values.add(value);
            }
        }
        return List.copyOf(values);
    }

    /**
     * 校验请求 scope 是应用允许清单的子集，并返回授予的 scope 字符串。
     * 请求缺省/空白时授予配置默认清单（允许清单原样）；
     * 超出清单按 OAuth2 标准以 {@code invalid_scope} 拒绝，不得建登录态。
     *
     * @param requestedScope 授权请求携带的 scope，可为 null 或空白
     * @param allowedScopes 应用配置登记的允许清单
     * @return 授予的空格分隔 scope 字符串
     * @throws ApplicationPluginException 请求 scope 含允许清单之外取值时抛出
     */
    public static String resolveGrantedScope(String requestedScope, List<String> allowedScopes) {
        List<String> allowed = allowedScopes == null ? List.of() : allowedScopes;
        List<String> requested = parseScopes(requestedScope);
        if (requested.isEmpty()) {
            return String.join(" ", allowed);
        }
        if (!allowed.containsAll(requested)) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.INVALID_AUTHORIZATION_REQUEST,
                    "invalid_scope",
                    "Requested scope exceeds the application's allowed scopes");
        }
        return String.join(" ", requested);
    }

    /**
     * 从已消费授权码的 protocolData 读取已授予 scope（与 OIDC nonce 读取同款
     * JSON 方式）。字段缺失、空白或解析失败时回退到调用方给的回退 scope
     * （换码处为应用配置默认清单），不抛错中断兑换。
     *
     * @param objectMapper JSON 处理器
     * @param protocolData 授权码保存的协议数据 JSON，可为 null
     * @param fallbackScope 解析失败/缺失时的回退 scope，可为 null
     * @return 授予的空格分隔 scope 字符串；回退也为空时返回空字符串
     */
    public static String scopeFromProtocolData(ObjectMapper objectMapper, String protocolData,
                                               String fallbackScope) {
        if (protocolData != null && !protocolData.isBlank()) {
            try {
                JsonNode root = objectMapper.readTree(protocolData);
                JsonNode scope = root == null ? null : root.get("scope");
                if (scope != null && scope.isString() && !scope.asString().isBlank()) {
                    return String.join(" ", parseScopes(scope.asString()));
                }
            } catch (JacksonException e) {
                // 解析失败按回退口径继续兑换；日志只记异常类型，不带协议材料。
                log.warn("OAuth2 protocol data scope parse failed: exception={}",
                        e.getClass().getSimpleName());
            }
        }
        return String.join(" ", parseScopes(fallbackScope));
    }

    /**
     * 判断授予 scope 是否允许返回某声明：{@code sub} 恒允许；资料/邮箱/手机号
     * 声明分别要求 {@code profile}/{@code email}/{@code phone} 已授予；
     * 授予为空（含存量空 scope token）时除 {@code sub} 外一律拒绝（失败关闭）。
     *
     * @param grantedScope 已授予的空格分隔 scope，可为 null 或空白
     * @param claimName 声明名
     * @return 允许返回该声明时为 true
     */
    public static boolean isClaimGranted(String grantedScope, String claimName) {
        if ("sub".equals(claimName)) {
            return true;
        }
        List<String> granted = parseScopes(grantedScope);
        if (PROFILE_CLAIMS.contains(claimName)) {
            return granted.contains("profile");
        }
        if (EMAIL_CLAIMS.contains(claimName)) {
            return granted.contains("email");
        }
        if (PHONE_CLAIMS.contains(claimName)) {
            return granted.contains("phone");
        }
        return false;
    }
}

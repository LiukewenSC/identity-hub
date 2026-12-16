package com.cu.identityhub.plugin.application.oauth2.support;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * OAuth2 端点请求参数工具：读取 query/form 参数并解析 HTTP Basic 客户端凭据。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class OAuth2RequestParameters {

    private OAuth2RequestParameters() {
    }

    /** 读取 query 与 form 参数，同名取第一个值。 */
    public static Map<String, String> from(HttpServletRequest request) {
        Map<String, String> parameters = new LinkedHashMap<>();
        for (Map.Entry<String, String[]> entry : request.getParameterMap().entrySet()) {
            String[] values = entry.getValue();
            if (values != null && values.length > 0 && values[0] != null) {
                parameters.put(entry.getKey(), values[0]);
            }
        }
        return parameters;
    }

    /** 解析 Basic 头中的 client_id/client_secret；格式非法返回 null。 */
    public static String[] basicCredentials(String authorizationHeader) {
        // 认证方案名大小写不敏感（RFC 7235），"basic " 等写法必须同样接受。
        if (authorizationHeader == null || !authorizationHeader.regionMatches(true, 0, "Basic ", 0, 6)) {
            return null;
        }
        try {
            String decoded = new String(Base64.getDecoder().decode(authorizationHeader.substring(6)),
                    StandardCharsets.UTF_8);
            String[] parts = decoded.split(":", 2);
            if (parts.length != 2) {
                return null;
            }
            return new String[]{urlDecode(parts[0]), urlDecode(parts[1])};
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String urlDecode(String value) {
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return value;
        }
    }
}

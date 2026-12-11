package com.cu.identityhub.plugin.authentication.oidc;

import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * OIDC 外部调用的 HTTP 客户端工厂：统一限制连接与读取超时，
 * 避免 IdP 无响应时长期占用请求线程。
 *
 * @author kewen
 * @since 2026-12-09
 */
final class OidcHttpClients {

    /** 建立连接的超时时间。 */
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);

    /** 等待响应的超时时间。 */
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

    /** 工具类不允许实例化。 */
    private OidcHttpClients() {
    }

    /**
     * 创建带超时的 RestClient。
     *
     * @return HTTP 客户端
     */
    static RestClient create() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(CONNECT_TIMEOUT);
        factory.setReadTimeout(READ_TIMEOUT);
        return RestClient.builder()
                .requestFactory(factory)
                .build();
    }
}

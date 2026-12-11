package com.cu.identityhub.plugin.notification.serverchan;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import com.cu.identityhub.plugin.notification.core.model.SystemNotificationMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * 基于 JDK HttpClient 的 ServerChan 发送器：调用 SCMax 新版推送接口并映射失败语义。
 *
 * <p>SendKey 只放在 Authorization 头中，不进入 URL 或请求体；异常与日志只携带
 * HTTP 状态码和 Retry-After 数值，不包含密钥、正文或远端响应体。</p>
 *
 * @author kewen
 * @since 2026-12-09
 */
public class HttpServerChanSender implements ServerChanSender {

    /** 发送失败诊断日志；只记录异常类型、HTTP 状态码与 Retry-After。 */
    private static final Logger log = LoggerFactory.getLogger(HttpServerChanSender.class);

    /** 鉴权头名称；SendKey 只出现在该头中，避免进入 URL 或请求体。 */
    private static final String AUTHORIZATION_HEADER = "Authorization";

    /** 请求内容类型头名称。 */
    private static final String CONTENT_TYPE_HEADER = "Content-Type";

    /** SCMax 只接受 JSON 请求体；显式声明 UTF-8 避免中文标题乱码。 */
    private static final String CONTENT_TYPE_JSON = "application/json; charset=UTF-8";

    /** 构造 title/desp/tags 请求体。 */
    private final ObjectMapper objectMapper;

    /** 端点解析策略；生产使用 SendKey 推导的专属域名，测试可替换为本地服务。 */
    private final Function<ServerChanConfig, URI> endpointResolver;

    /** 按连接超时复用 HttpClient，避免每次发送创建线程和连接池。 */
    private final Map<Integer, HttpClient> clients = new ConcurrentHashMap<>();

    /**
     * 创建使用 SCMax 标准专属域名的发送器。
     */
    public HttpServerChanSender() {
        this(ServerChanConfig::endpoint);
    }

    /**
     * 创建可替换端点解析器的发送器，供测试指向本地模拟服务。
     *
     * @param endpointResolver 端点解析器
     */
    HttpServerChanSender(Function<ServerChanConfig, URI> endpointResolver) {
        this.objectMapper = new ObjectMapper();
        this.endpointResolver = endpointResolver;
    }

    /**
     * 调用 SCMax 发送系统通知；远端拒绝或传输失败时按契约异常上抛。
     *
     * @param config  已校验的实例配置
     * @param message 系统通知消息
     */
    @Override
    public void send(ServerChanConfig config, SystemNotificationMessage message) {
        HttpRequest request = HttpRequest.newBuilder(endpointResolver.apply(config))
                .timeout(Duration.ofMillis(config.getTimeoutMillis()))
                .header(AUTHORIZATION_HEADER, "Bearer " + config.getSendKey())
                .header(CONTENT_TYPE_HEADER, CONTENT_TYPE_JSON)
                .POST(HttpRequest.BodyPublishers.ofString(createBody(config, message),
                        StandardCharsets.UTF_8))
                .build();

        HttpResponse<Void> response;
        try {
            response = clientFor(config.getTimeoutMillis())
                    .send(request, HttpResponse.BodyHandlers.discarding());
        } catch (HttpTimeoutException e) {
            log.warn("ServerChan send failed: exception={}, reason=timeout",
                    e.getClass().getSimpleName());
            throw NotificationPluginException.sendFailed(
                    NotificationPluginErrors.SEND_FAILED, "serverchan request timeout");
        } catch (IOException e) {
            log.warn("ServerChan send failed: exception={}, reason=transport",
                    e.getClass().getSimpleName());
            throw NotificationPluginException.sendFailed(
                    NotificationPluginErrors.SEND_FAILED, "serverchan transport failure");
        } catch (InterruptedException e) {
            // 恢复中断标记，交由上层线程策略处理。
            Thread.currentThread().interrupt();
            log.warn("ServerChan send failed: exception={}, reason=interrupted",
                    e.getClass().getSimpleName());
            throw NotificationPluginException.sendFailed(
                    NotificationPluginErrors.SEND_FAILED, "serverchan request interrupted");
        }

        int status = response.statusCode();
        if (status >= 200 && status < 300) {
            return;
        }
        // 401/403 表示 Key 无效、停用或账号受限，属于配置问题，指引管理员检查实例配置。
        if (status == 401 || status == 403) {
            log.warn("ServerChan rejected credentials: httpStatus={}", status);
            throw NotificationPluginException.invalidConfig(
                    NotificationPluginErrors.INVALID_CONFIG);
        }
        String retryAfter = response.headers().firstValue("Retry-After").orElse("-");
        log.warn("ServerChan send failed: httpStatus={}, retryAfter={}", status, retryAfter);
        throw NotificationPluginException.sendFailed(NotificationPluginErrors.SEND_FAILED,
                "serverchan http status " + status + ", retry-after " + retryAfter);
    }

    /** 只映射契约约定的 title/desp/tags；收件人不属于 SCMax 语义，不能写入请求体。 */
    private String createBody(ServerChanConfig config, SystemNotificationMessage message) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("title", message.title());
        payload.put("desp", message.content());
        if (!config.getTags().isEmpty()) {
            ArrayNode tags = payload.putArray("tags");
            config.getTags().forEach(tags::add);
        }
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            log.warn("ServerChan send failed: exception={}, reason=serialization",
                    e.getClass().getSimpleName());
            throw NotificationPluginException.sendFailed(
                    NotificationPluginErrors.SEND_FAILED, "serverchan payload serialization failed");
        }
    }

    /** 连接超时随实例配置变化，按超时值缓存客户端；禁止重定向，避免鉴权头被带到其他主机。 */
    private HttpClient clientFor(int timeoutMillis) {
        return clients.computeIfAbsent(timeoutMillis, timeout -> HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(timeout))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build());
    }
}

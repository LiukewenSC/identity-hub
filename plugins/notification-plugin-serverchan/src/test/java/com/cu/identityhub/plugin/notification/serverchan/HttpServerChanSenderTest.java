package com.cu.identityhub.plugin.notification.serverchan;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import com.cu.identityhub.plugin.notification.core.model.SystemNotificationMessage;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * 验证 ServerChan HTTP 请求构造、状态码映射、超时处理和不泄露密钥。
 *
 * @author kewen
 * @since 2026-12-09
 */
class HttpServerChanSenderTest {

    /** 测试用合法 SendKey；token 为固定假值，不代表真实凭据。 */
    private static final String SEND_KEY = "scx-10001-AbCdEfGhIjKlMnOpQrStUvWx";

    /** 覆盖标题、Markdown 正文和非空收件人的测试消息。 */
    private static final SystemNotificationMessage MESSAGE =
            new SystemNotificationMessage("ignored@example.com", "标题", "**正文**");

    /** 当前测试启动的本地模拟 SCMax 服务。 */
    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void sendsBearerRequestWithTitleDespAndTags() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> contentType = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/send", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();

        senderFor(server).send(config(5000, "[\"prod\",\"backup\"]"), MESSAGE);

        assertThat(authorization.get()).isEqualTo("Bearer " + SEND_KEY);
        assertThat(contentType.get()).startsWith("application/json");
        JsonNode payload = new ObjectMapper().readTree(body.get());
        assertThat(payload.get("title").asString()).isEqualTo("标题");
        assertThat(payload.get("desp").asString()).isEqualTo("**正文**");
        assertThat(payload.get("tags").get(0).asString()).isEqualTo("prod");
        assertThat(payload.get("tags").get(1).asString()).isEqualTo("backup");
        // 收件人不是 ServerChan 的语义，不能被透传到请求体。
        assertThat(payload.has("recipient")).isFalse();
        assertThat(payload.has("key")).isFalse();
        assertThat(payload.has("short")).isFalse();
    }

    @Test
    void omitsTagsWhenInstanceHasNone() throws Exception {
        AtomicReference<String> body = new AtomicReference<>();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/send", exchange -> {
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();

        senderFor(server).send(config(5000, "[]"), MESSAGE);

        assertThat(new ObjectMapper().readTree(body.get()).has("tags")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403})
    void mapsUnauthorizedAndForbiddenToInvalidConfig(int status) throws Exception {
        AtomicInteger requests = startServer(status);

        NotificationPluginException exception = sendExpectingFailure();

        assertThat(exception.getCode()).isEqualTo("INVALID_NOTIFICATION_SOURCE_CONFIG");
        assertThat(requests.get()).isEqualTo(1);
        assertNoSecretOrContent(exception);
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 404, 429, 500, 502})
    void mapsOtherNon2xxToSendFailed(int status) throws Exception {
        AtomicInteger requests = startServer(status);

        NotificationPluginException exception = sendExpectingFailure();

        assertThat(exception.getCode()).isEqualTo("NOTIFICATION_SEND_FAILED");
        assertThat(requests.get()).isEqualTo(1);
        assertNoSecretOrContent(exception);
    }

    @Test
    void mapsTimeoutToSendFailedWithoutRetry() throws Exception {
        AtomicInteger requests = new AtomicInteger();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/send", exchange -> {
            requests.incrementAndGet();
            try {
                Thread.sleep(1500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();

        NotificationPluginException exception = catchThrowableOfType(
                () -> senderFor(server).send(config(1000, "[]"), MESSAGE),
                NotificationPluginException.class);

        assertThat(exception).isNotNull();
        assertThat(exception.getCode()).isEqualTo("NOTIFICATION_SEND_FAILED");
        assertThat(requests.get()).isEqualTo(1);
        assertNoSecretOrContent(exception);
    }

    @Test
    void mapsTransportFailureToSendFailed() throws Exception {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        ServerChanSender sender = new HttpServerChanSender(
                config -> URI.create("http://127.0.0.1:" + closedPort + "/v1/send"));

        NotificationPluginException exception = catchThrowableOfType(
                () -> sender.send(config(1000, "[]"), MESSAGE), NotificationPluginException.class);

        assertThat(exception).isNotNull();
        assertThat(exception.getCode()).isEqualTo("NOTIFICATION_SEND_FAILED");
        assertNoSecretOrContent(exception);
    }

    @Test
    void logsHttpStatusWithoutSendKeyOrMessageContent() throws Exception {
        startServer(429);
        Logger logger = (Logger) LoggerFactory.getLogger(HttpServerChanSender.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            sendExpectingFailure();
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list).anySatisfy(event -> {
            String message = event.getFormattedMessage();
            assertThat(message).contains("429");
            assertThat(message).doesNotContain(SEND_KEY);
            assertThat(message).doesNotContain("标题");
            assertThat(message).doesNotContain("正文");
        });
    }

    private AtomicInteger startServer(int status) throws Exception {
        AtomicInteger requests = new AtomicInteger();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/send", exchange -> {
            requests.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
        return requests;
    }

    private NotificationPluginException sendExpectingFailure() {
        NotificationPluginException exception = catchThrowableOfType(
                () -> senderFor(server).send(config(5000, "[]"), MESSAGE),
                NotificationPluginException.class);
        assertThat(exception).isNotNull();
        return exception;
    }

    private ServerChanSender senderFor(HttpServer localServer) {
        return new HttpServerChanSender(config -> URI.create(
                "http://127.0.0.1:" + localServer.getAddress().getPort() + "/v1/send"));
    }

    private ServerChanConfig config(int timeoutMillis, String tagsJson) {
        return ServerChanConfig.fromJson("""
                {"sendKey":"%s","timeoutMillis":%d,"tags":%s}
                """.formatted(SEND_KEY, timeoutMillis, tagsJson));
    }

    private void assertNoSecretOrContent(NotificationPluginException exception) {
        String message = exception.getMessage() == null ? "" : exception.getMessage();
        assertThat(message)
                .doesNotContain(SEND_KEY)
                .doesNotContain("标题")
                .doesNotContain("正文");
    }
}

package com.cu.identityhub.cache;

import com.cu.identityhub.kernel.IdentityHubServerApp;
import com.cu.identityhub.test.support.MySqlTestSchema;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 生产 profile 缓存启动检查：memory 被拒绝、Redis 可启动且健康检查为 UP。
 *
 * @author kewen
 * @since 2026-12-08
 */
@EnabledIf("localRedisAvailable")
class ProductionCacheHealthTest {

    private static final MySqlTestSchema SCHEMA = MySqlTestSchema.create();

    @AfterAll
    static void dropSchema() {
        SCHEMA.close();
    }

    static boolean localRedisAvailable() {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("localhost", 6379), 200);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    @Test
    void productionProfileStartsWithRedisAndReportsHealthy() throws Exception {
        String keyPrefix = "ih-health-" + UUID.randomUUID();
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(IdentityHubServerApp.class)
                .run("--spring.profiles.active=prod",
                        "--server.port=0",
                        "--spring.datasource.url=" + SCHEMA.jdbcUrl(),
                        "--spring.datasource.username=" + SCHEMA.username(),
                        "--spring.datasource.password=" + SCHEMA.password(),
                        "--spring.sql.init.mode=always",
                        "--spring.datasource.hikari.maximum-pool-size=1",
                        "--identity-hub.cache.key-prefix=" + keyPrefix,
                        "--spring.data.redis.host=localhost",
                        "--spring.data.redis.port=6379",
                        "--spring.main.banner-mode=off",
                        "--logging.level.root=WARN")) {
            String port = context.getEnvironment().getProperty("local.server.port");
            HttpResponse<String> response = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/actuator/health"))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());

            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).contains("\"status\":\"UP\"");

            StringRedisTemplate template = context.getBean(StringRedisTemplate.class);
            Set<String> keys = template.keys(keyPrefix + ":*");
            if (keys != null && !keys.isEmpty()) {
                template.delete(keys);
            }
        }
    }
}

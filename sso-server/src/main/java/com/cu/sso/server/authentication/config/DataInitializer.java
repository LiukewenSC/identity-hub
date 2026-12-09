package com.cu.sso.server.authentication.config;

import com.cu.sso.server.config.AppProperties;

import com.cu.sso.server.authentication.repository.AuthenticationPluginInstanceRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 启动数据初始化：确保 ./data 目录存在，并把本地 OIDC 客户端密钥注入认证源实例。
 * 邮箱验证码等插件私有配置与其他认证源一致，统一存放在 auth_plugin_attributes，
 * 由管理端或种子数据维护，不再从单独的 JSON 文件注入。
 * 用户账号与密码哈希由 user-directory 自行初始化和播种，主模块不再直接处理。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Component
public class DataInitializer implements CommandLineRunner {

    /** 日志。 */
    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    /** 认证源实例仓储。 */
    private final AuthenticationPluginInstanceRepository instanceRepository;

    /** 应用配置。 */
    private final AppProperties appProperties;

    /** JSON 处理器。 */
    private final ObjectMapper objectMapper = new ObjectMapper();

    public DataInitializer(AuthenticationPluginInstanceRepository instanceRepository,
                           AppProperties appProperties) {
        this.instanceRepository = instanceRepository;
        this.appProperties = appProperties;
    }

    /** 应用启动后执行：创建数据目录并注入本地 OIDC 密钥。 */
    @Override
    public void run(String... args) {
        ensureDataDirectory();
        initializeOidcClientSecret();
    }

    /** 确保 ./data 目录存在；创建失败只记录警告，不阻断启动。 */
    private void ensureDataDirectory() {
        Path dataDir = Paths.get("./data");
        if (!Files.exists(dataDir)) {
            try {
                Files.createDirectories(dataDir);
                log.info("Created data directory: {}", dataDir.toAbsolutePath());
            } catch (IOException e) {
                log.warn("Failed to create data directory: {}", e.getMessage());
            }
        }
    }

    /** 将本地演示 OIDC 密钥注入认证源实例属性，避免把真实密钥提交到种子 SQL。 */
    private void initializeOidcClientSecret() {
        instanceRepository.findByAuthenticationPluginInstanceId("oidc").ifPresent(instance -> {
            try {
                JsonNode parsed = objectMapper.readTree(instance.getAuthPluginAttributes());
                if (!(parsed instanceof ObjectNode attributes)) {
                    return;
                }
                JsonNode current = attributes.get("clientSecret");
                String currentSecret = current != null && current.isString() ? current.asString() : "";
                if (!currentSecret.isBlank() && !"local-dev-secret".equals(currentSecret)) {
                    return;
                }

                String secret = resolveOidcClientSecret();
                if (secret.isBlank()) {
                    log.warn("OIDC client secret is not configured; set LOGIN_DEMO_OIDC_CLIENT_SECRET or create {}",
                            appProperties.getOidcClientSecretFile());
                    return;
                }

                attributes.put("clientSecret", secret);
                instanceRepository.updateAuthPluginAttributes(
                        instance.getAuthenticationPluginInstanceId(), objectMapper.writeValueAsString(attributes));
                log.info("Initialized OIDC client secret for authentication plugin instance: oidc");
            } catch (Exception e) {
                log.warn("Failed to initialize OIDC client secret: {}", e.getMessage());
            }
        });
    }

    /** 按环境变量、本地密钥文件的顺序读取 OIDC 客户端密钥。 */
    private String resolveOidcClientSecret() throws IOException {
        String secret = appProperties.getOidcClientSecret();
        if (secret != null && !secret.isBlank()) {
            return secret.trim();
        }

        Path secretFile = Paths.get(appProperties.getOidcClientSecretFile());
        if (Files.isRegularFile(secretFile)) {
            return Files.readString(secretFile).trim();
        }
        return "";
    }
}

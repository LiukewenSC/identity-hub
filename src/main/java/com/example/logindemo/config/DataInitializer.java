package com.example.logindemo.config;

import com.example.logindemo.repository.UdAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 启动数据初始化：确保 ./data 目录存在，并把种子账号的明文初始密码
 * 转换为 BCrypt 哈希（仅当当前值不是 $2a$ 哈希时）。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Component
public class DataInitializer implements CommandLineRunner {

    /** 日志。 */
    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    /** 用户账号仓储。 */
    private final UdAccountRepository udAccountRepository;

    /** 直接执行幂等种子修复。 */
    private final JdbcClient jdbcClient;

    /** 登录 Demo 配置。 */
    private final AppProperties appProperties;

    public DataInitializer(UdAccountRepository udAccountRepository,
                           JdbcClient jdbcClient,
                           AppProperties appProperties) {
        this.udAccountRepository = udAccountRepository;
        this.jdbcClient = jdbcClient;
        this.appProperties = appProperties;
    }

    /** 应用启动后执行：创建数据目录并初始化种子账号密码。 */
    @Override
    public void run(String... args) {
        ensureDataDirectory();
        initializePasswords();
        initializeAuthenticationSources();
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

    /** 清理旧 Mock 种子并确保真实 OIDC 认证源与演示绑定存在。 */
    private void initializeAuthenticationSources() {
        // 作废旧 Mock 认证轨迹与由其建立的会话，避免升级后 TTL 内继续使用免密结果。
        jdbcClient.sql("""
                DELETE FROM auth_trace
                WHERE enterprise_auth_uuid = 'auth_uuid_mock_oidc'
                   OR auth_id = 'system_plugin_mock_oidc'
                """).update();
        jdbcClient.sql("""
                DELETE FROM login_session
                WHERE finish_auth_ids LIKE '%auth_uuid_mock_oidc%'
                """).update();
        // 清理旧 Mock 登录态及其浏览器绑定，再删除认证源种子本身。
        jdbcClient.sql("""
                DELETE FROM login_state_binding
                WHERE login_state_id IN (
                    SELECT login_state_id FROM login_state
                    WHERE step1_authn_source_uuid = 'auth_uuid_mock_oidc'
                )
                """).update();
        jdbcClient.sql("""
                DELETE FROM login_state
                WHERE step1_authn_source_uuid = 'auth_uuid_mock_oidc'
                """).update();
        jdbcClient.sql("""
                DELETE FROM enterprise_auth
                WHERE enterprise_auth_uuid = 'auth_uuid_mock_oidc'
                   OR enterprise_auth_id = 'mock_oidc'
                   OR auth_id = 'system_plugin_mock_oidc'
                """).update();

        // 新库与旧库都确保存在真实 OIDC 认证源和 admin 显式绑定。
        AppProperties.Oidc oidc = appProperties.getOidc();
        jdbcClient.sql("""
                INSERT OR IGNORE INTO enterprise_auth
                    (enterprise_auth_uuid, enterprise_auth_id, auth_id, name,
                     auth_type, security_level, enabled, display_order)
                VALUES ('auth_uuid_oidc', :enterpriseAuthId, :authId, 'OIDC Login',
                        'REDIRECT', 5, 1, 2)
                """)
                .param("enterpriseAuthId", oidc.getEnterpriseAuthId())
                .param("authId", oidc.getAuthId())
                .update();

        jdbcClient.sql("""
                INSERT OR IGNORE INTO external_identity
                    (id, auth_id, issuer, sub, user_uuid, created_at)
                VALUES ('external_identity_idp_admin', :authId, :issuer, 'admin',
                        'usr_admin_001', :createdAt)
                """)
                .param("authId", oidc.getAuthId())
                .param("issuer", oidc.getIssuer())
                .param("createdAt", java.time.Instant.now().getEpochSecond())
                .update();
    }

    /** 为 admin（admin123）与 user1（password1）写入 BCrypt 哈希；已是哈希则跳过。 */
    private void initializePasswords() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

        udAccountRepository.findByUsername("admin").ifPresent(account -> {
            if (!account.getPasswordHash().startsWith("$2a$")) {
                String hash = encoder.encode("admin123");
                udAccountRepository.updatePasswordHash(account.getUuid(), hash);
                log.info("Initialized password hash for user: admin");
            }
        });

        udAccountRepository.findByUsername("user1").ifPresent(account -> {
            if (!account.getPasswordHash().startsWith("$2a$")) {
                String hash = encoder.encode("password1");
                udAccountRepository.updatePasswordHash(account.getUuid(), hash);
                log.info("Initialized password hash for user: user1");
            }
        });
    }
}

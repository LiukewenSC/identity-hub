package com.cu.sso.user.directory.internal;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 用户目录演示种子数据：只在开发/演示环境使用，幂等写入 admin、user1 与 kewen。
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class UserDirectorySeeder implements InitializingBean {

    /** admin/admin123 的 BCrypt 哈希。 */
    private static final String ADMIN_PASSWORD_HASH =
            "$2a$10$rovnGd.duPfoJMJlDETxleyCudoHbHzezyXVUMxTxE1smcrggS7ju";

    /** user1/password1 的 BCrypt 哈希。 */
    private static final String USER1_PASSWORD_HASH =
            "$2a$10$/JRtNkL3SVcnDNgOTd/r7endF7sdfWckD56SM7h1p7DGMEKNVhsMi";

    /** kewen/kewen123 的 BCrypt 哈希；kewen 主要用于邮箱验证码登录联调。 */
    private static final String KEWEN_PASSWORD_HASH =
            "$2a$10$vegEdTWFUGLaZzSXXYaiZe6WAXH4NRdFcrxZXV1qATv8PABxO.9Pe";

    private static final String INSERT_ACCOUNT = """
            INSERT OR IGNORE INTO ud_account
              (uuid, username, password_hash, display_name, email, phone, enabled, locked, archived)
            VALUES
              (:uuid, :username, :passwordHash, :displayName, :email, :phone, 1, 0, 0)
            """;

    private final JdbcClient jdbcClient;

    public UserDirectorySeeder(JdbcClient jdbcClient, UserDirectorySchemaInitializer schemaInitializer) {
        this.jdbcClient = jdbcClient;
        // 构造期依赖确保建表先于播种完成。
    }

    @Override
    public void afterPropertiesSet() {
        seed();
    }

    /** 幂等写入演示账号。 */
    public void seed() {
        insert("usr_admin_001", "admin", ADMIN_PASSWORD_HASH, "Administrator",
                "admin@example.com", "13800000001");
        insert("usr_user1_001", "user1", USER1_PASSWORD_HASH, "Test User One",
                "user1@example.com", "13800000002");
        insert("usr_kewen_001", "kewen", KEWEN_PASSWORD_HASH, "Kewen",
                "kewen@example.com", "13900000003");
    }

    private void insert(String uuid, String username, String passwordHash, String displayName,
                        String email, String phone) {
        jdbcClient.sql(INSERT_ACCOUNT)
                .param("uuid", uuid)
                .param("username", username)
                .param("passwordHash", passwordHash)
                .param("displayName", displayName)
                .param("email", email)
                .param("phone", phone)
                .update();
    }
}

package com.cu.sso.user.directory.internal;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 用户目录建表初始化器：用户账号表由 user-directory 独占管理。
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class UserDirectorySchemaInitializer implements InitializingBean {

    private static final String CREATE_UD_ACCOUNT = """
            CREATE TABLE IF NOT EXISTS ud_account (
              uuid TEXT PRIMARY KEY,
              username TEXT NOT NULL UNIQUE,
              password_hash TEXT NOT NULL,
              display_name TEXT,
              email TEXT,
              phone TEXT,
              enabled INTEGER DEFAULT 1,
              locked INTEGER DEFAULT 0,
              archived INTEGER DEFAULT 0
            )
            """;

    private final JdbcClient jdbcClient;

    public UserDirectorySchemaInitializer(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public void afterPropertiesSet() {
        initialize();
    }

    /** 幂等建表，供自动装配与测试显式调用。 */
    public void initialize() {
        jdbcClient.sql(CREATE_UD_ACCOUNT).update();
    }
}

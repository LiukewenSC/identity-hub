package com.cu.sso.user.directory.internal;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Instant;

/**
 * 用户目录建表初始化器：用户、凭据、组织机构和用户部门关系由 user-directory 独占管理。
 *
 * <p>本次新增的四张表不使用数据库外键，引用完整性由业务层事务保证。
 * 根部门固定为 id=0、dept_code=ROOT、parent_id=0，所有部门最终挂在它下面。</p>
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class UserDirectorySchemaInitializer implements InitializingBean {

    private static final String CREATE_UD_USER = """
            CREATE TABLE IF NOT EXISTS ud_user (
              id          INTEGER PRIMARY KEY,
              employee_no TEXT NOT NULL UNIQUE,
              username    TEXT NOT NULL UNIQUE,
              name        TEXT,
              nick_name   TEXT,
              email       TEXT,
              phone       TEXT,
              gender      INTEGER,
              enabled     INTEGER NOT NULL DEFAULT 1,
              locked      INTEGER NOT NULL DEFAULT 0,
              archived    INTEGER NOT NULL DEFAULT 0,
              create_time INTEGER NOT NULL,
              update_time INTEGER NOT NULL
            )
            """;

    private static final String CREATE_UD_USER_CREDENTIAL = """
            CREATE TABLE IF NOT EXISTS ud_user_credential (
              id                      INTEGER PRIMARY KEY,
              user_id                 INTEGER NOT NULL UNIQUE,
              password                TEXT,
              password_expired_time   INTEGER,
              account_locked_deadline INTEGER,
              enabled                 INTEGER NOT NULL DEFAULT 1,
              remark                  TEXT,
              create_time             INTEGER NOT NULL,
              update_time             INTEGER NOT NULL
            )
            """;

    private static final String CREATE_UD_DEPT = """
            CREATE TABLE IF NOT EXISTS ud_dept (
              id          INTEGER PRIMARY KEY,
              dept_code   TEXT NOT NULL UNIQUE,
              name        TEXT NOT NULL,
              parent_id   INTEGER NOT NULL DEFAULT 0,
              sort_order  INTEGER NOT NULL DEFAULT 0,
              archived    INTEGER NOT NULL DEFAULT 0,
              create_time INTEGER NOT NULL,
              update_time INTEGER NOT NULL
            )
            """;

    private static final String CREATE_UD_USER_DEPT = """
            CREATE TABLE IF NOT EXISTS ud_user_dept (
              id          INTEGER PRIMARY KEY,
              user_id     INTEGER NOT NULL,
              dept_id     INTEGER NOT NULL,
              is_primary  INTEGER NOT NULL DEFAULT 0,
              create_time INTEGER NOT NULL,
              update_time INTEGER NOT NULL,
              UNIQUE (user_id, dept_id)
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

    /** 幂等建表并写入根部门，供自动装配与测试显式调用。 */
    public void initialize() {
        rejectLegacyAccountTable();
        jdbcClient.sql(CREATE_UD_USER).update();
        jdbcClient.sql(CREATE_UD_USER_CREDENTIAL).update();
        jdbcClient.sql(CREATE_UD_DEPT).update();
        jdbcClient.sql(CREATE_UD_USER_DEPT).update();

        // 邮箱和手机号只对非空值唯一；SQLite 部分唯一索引允许多个 NULL。
        jdbcClient.sql("""
                CREATE UNIQUE INDEX IF NOT EXISTS idx_ud_user_email
                    ON ud_user(email) WHERE email IS NOT NULL
                """).update();
        jdbcClient.sql("""
                CREATE UNIQUE INDEX IF NOT EXISTS idx_ud_user_phone
                    ON ud_user(phone) WHERE phone IS NOT NULL
                """).update();
        // 一个用户最多一个主部门，兼职部门不受该索引约束。
        jdbcClient.sql("""
                CREATE UNIQUE INDEX IF NOT EXISTS idx_ud_user_dept_primary
                    ON ud_user_dept(user_id) WHERE is_primary = 1
                """).update();
        // 部门树按父节点加载，部门侧按部门反查用户都需要普通索引。
        jdbcClient.sql("""
                CREATE INDEX IF NOT EXISTS idx_ud_dept_parent_id ON ud_dept(parent_id)
                """).update();
        jdbcClient.sql("""
                CREATE INDEX IF NOT EXISTS idx_ud_user_dept_dept_id ON ud_user_dept(dept_id)
                """).update();
        // 同一父部门下部门名唯一；不同父部门允许重名。
        jdbcClient.sql("""
                CREATE UNIQUE INDEX IF NOT EXISTS idx_ud_dept_parent_name
                    ON ud_dept(parent_id, name)
                """).update();

        // 根部门是整棵树的唯一入口，id=0 同时也让 parent_id=0 指向它。
        long now = Instant.now().getEpochSecond();
        jdbcClient.sql("""
                INSERT OR IGNORE INTO ud_dept
                    (id, dept_code, name, parent_id, sort_order, archived, create_time, update_time)
                VALUES
                    (0, 'ROOT', '根组织', 0, 0, 0, :createTime, :updateTime)
                """)
                .param("createTime", now)
                .param("updateTime", now)
                .update();
    }

    /**
     * 旧版数据库只有 ud_account 单表，新代码无法在其上运行。
     * 这里直接失败并提示重建演示库，避免在错误结构上继续创建新表。
     */
    private void rejectLegacyAccountTable() {
        boolean legacyExists = jdbcClient.sql("""
                SELECT name FROM sqlite_master
                WHERE type = 'table' AND name = 'ud_account'
                """).query(String.class).optional().isPresent();
        if (legacyExists) {
            throw new IllegalStateException(
                    "检测到旧版 ud_account 表，当前版本已改用 ud_user。"
                            + "请删除 data/login-demo.db 后重启，开发库不提供自动迁移。");
        }
    }
}

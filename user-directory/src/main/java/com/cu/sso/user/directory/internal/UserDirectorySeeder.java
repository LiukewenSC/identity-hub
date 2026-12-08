package com.cu.sso.user.directory.internal;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Instant;

/**
 * 用户目录演示种子数据：只在开发/演示环境使用，幂等写入用户、凭据、部门和部门关系。
 *
 * <p>根部门由建表初始化器写入；这里补充三个演示部门、三个演示用户，
 * 并让 kewen 同时拥有研发部主部门和运维部兼职部门，便于联调兼职场景。</p>
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class UserDirectorySeeder implements InitializingBean {

    /** admin/admin123 的 BCrypt 哈希。 */
    private static final String ADMIN_PASSWORD_HASH =
            "{bcrypt}$2a$10$rovnGd.duPfoJMJlDETxleyCudoHbHzezyXVUMxTxE1smcrggS7ju";

    /** user1/password1 的 BCrypt 哈希。 */
    private static final String USER1_PASSWORD_HASH =
            "{bcrypt}$2a$10$/JRtNkL3SVcnDNgOTd/r7endF7sdfWckD56SM7h1p7DGMEKNVhsMi";

    /** kewen/kewen123 的 BCrypt 哈希；kewen 主要用于邮箱验证码登录联调。 */
    private static final String KEWEN_PASSWORD_HASH =
            "{bcrypt}$2a$10$vegEdTWFUGLaZzSXXYaiZe6WAXH4NRdFcrxZXV1qATv8PABxO.9Pe";

    private static final String INSERT_DEPT = """
            INSERT OR IGNORE INTO ud_dept
              (dept_code, name, parent_id, sort_order, archived, create_time, update_time)
            VALUES
              (:deptCode, :name, 0, :sortOrder, 0, :createTime, :updateTime)
            """;

    private static final String INSERT_USER = """
            INSERT OR IGNORE INTO ud_user
              (employee_no, username, name, nick_name, email, phone, gender,
               enabled, locked, archived, create_time, update_time)
            VALUES
              (:employeeNo, :username, :name, :nickName, :email, :phone, :gender,
               1, 0, 0, :createTime, :updateTime)
            """;

    private static final String INSERT_CREDENTIAL = """
            INSERT OR IGNORE INTO ud_user_credential
              (user_id, password, enabled, create_time, update_time)
            SELECT id, :password, 1, :createTime, :updateTime
            FROM ud_user
            WHERE employee_no = :employeeNo
            """;

    private static final String INSERT_PRIMARY_DEPT = """
            INSERT OR IGNORE INTO ud_user_dept
              (user_id, dept_id, is_primary, create_time, update_time)
            SELECT u.id, d.id, 1, :createTime, :updateTime
            FROM ud_user u, ud_dept d
            WHERE u.employee_no = :employeeNo
              AND d.dept_code = :deptCode
              AND NOT EXISTS (
                  SELECT 1 FROM ud_user_dept x
                  WHERE x.user_id = u.id AND x.is_primary = 1
              )
            """;

    private static final String INSERT_PART_TIME_DEPT = """
            INSERT OR IGNORE INTO ud_user_dept
              (user_id, dept_id, is_primary, create_time, update_time)
            SELECT u.id, d.id, 0, :createTime, :updateTime
            FROM ud_user u, ud_dept d
            WHERE u.employee_no = :employeeNo
              AND d.dept_code = :deptCode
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

    /** 幂等写入演示部门、用户、凭据和部门关系。 */
    public void seed() {
        long now = Instant.now().getEpochSecond();
        insertDept("D001", "研发部", 1, now);
        insertDept("D002", "运维部", 2, now);
        insertDept("D003", "财务部", 3, now);

        insertUser("E0001", "admin", "Administrator", "Admin",
                "admin@example.com", "13800000001", 1, ADMIN_PASSWORD_HASH, now);
        insertUser("E0002", "user1", "Test User One", "User One",
                "user1@example.com", "13800000002", 1, USER1_PASSWORD_HASH, now);
        insertUser("E0003", "kewen", "Kewen", "Kewen",
                "kewen@example.com", "13900000003", 1, KEWEN_PASSWORD_HASH, now);

        insertPrimaryDept("E0001", "ROOT", now);
        insertPrimaryDept("E0002", "D001", now);
        insertPrimaryDept("E0003", "D001", now);
        insertPartTimeDept("E0003", "D002", now);
    }

    private void insertDept(String deptCode, String name, int sortOrder, long now) {
        jdbcClient.sql(INSERT_DEPT)
                .param("deptCode", deptCode)
                .param("name", name)
                .param("sortOrder", sortOrder)
                .param("createTime", now)
                .param("updateTime", now)
                .update();
    }

    private void insertUser(String employeeNo, String username, String name, String nickName,
                            String email, String phone, int gender, String passwordHash, long now) {
        jdbcClient.sql(INSERT_USER)
                .param("employeeNo", employeeNo)
                .param("username", username)
                .param("name", name)
                .param("nickName", nickName)
                .param("email", email)
                .param("phone", phone)
                .param("gender", gender)
                .param("createTime", now)
                .param("updateTime", now)
                .update();
        jdbcClient.sql(INSERT_CREDENTIAL)
                .param("employeeNo", employeeNo)
                .param("password", passwordHash)
                .param("createTime", now)
                .param("updateTime", now)
                .update();
    }

    private void insertPrimaryDept(String employeeNo, String deptCode, long now) {
        jdbcClient.sql(INSERT_PRIMARY_DEPT)
                .param("employeeNo", employeeNo)
                .param("deptCode", deptCode)
                .param("createTime", now)
                .param("updateTime", now)
                .update();
    }

    private void insertPartTimeDept(String employeeNo, String deptCode, long now) {
        jdbcClient.sql(INSERT_PART_TIME_DEPT)
                .param("employeeNo", employeeNo)
                .param("deptCode", deptCode)
                .param("createTime", now)
                .param("updateTime", now)
                .update();
    }
}

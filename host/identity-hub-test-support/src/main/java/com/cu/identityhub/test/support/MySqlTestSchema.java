package com.cu.identityhub.test.support;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 固定 MySQL 实例上的测试 schema：每次创建独立数据库，执行中央
 * `relation/sql/schema.sql`、`data.sql` 与可选的 `sample/sample-data.sql`，
 * 测试结束后删除数据库。
 *
 * <p>连接信息来自环境变量：
 * `IDENTITY_HUB_TEST_MYSQL_URL`（到 MySQL 服务器、不含 schema）、
 * `IDENTITY_HUB_TEST_MYSQL_USER`、`IDENTITY_HUB_TEST_MYSQL_PASSWORD`。</p>
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class MySqlTestSchema implements AutoCloseable {

    /** 测试 MySQL 服务器地址环境变量。 */
    public static final String URL_ENV = "IDENTITY_HUB_TEST_MYSQL_URL";

    /** 测试 MySQL 用户名环境变量。 */
    public static final String USER_ENV = "IDENTITY_HUB_TEST_MYSQL_USER";

    /** 测试 MySQL 密码环境变量。 */
    public static final String PASSWORD_ENV = "IDENTITY_HUB_TEST_MYSQL_PASSWORD";

    /**
     * 测试种子管理员口令（仅限本地测试 MySQL 的临时 schema，库用后即删，禁止用于任何部署环境）。
     * 生产口令由 `db-init.sh` 随机生成并渲染，本常量只服务于测试支持层的确定性渲染。
     */
    public static final String SEEDED_ADMIN_PASSWORD = "test-admin-password";

    /** 测试种子管理员口令的 bcrypt 哈希体（与 {@link #SEEDED_ADMIN_PASSWORD} 对应，cost 10）。 */
    private static final String SEEDED_ADMIN_PASSWORD_HASH_BODY =
            "$2a$10$Vtv9qYC3G5AYRUt.eHGmlurYV5Pe/b6j2xAhczgKy0DDU0feSk3Vu";

    /** 管理端内部应用的测试 clientSecret（仅测试渲染用）。 */
    private static final String TEST_ADMIN_CLIENT_SECRET = "test-admin-client-secret";

    /** 用户端内部应用的测试 clientSecret（仅测试渲染用）。 */
    private static final String TEST_PORTAL_CLIENT_SECRET = "test-portal-client-secret";

    private static final String CONNECTION_PARAMETERS =
            "useUnicode=true&characterEncoding=utf8&serverTimezone=UTC"
                    + "&allowPublicKeyRetrieval=true&useSSL=false";

    private static final Set<SchemaHandle> CREATED_SCHEMAS = ConcurrentHashMap.newKeySet();

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            for (SchemaHandle handle : CREATED_SCHEMAS) {
                handle.dropQuietly();
            }
        }, "mysql-test-schema-cleanup"));
    }

    private final String baseUrl;
    private final String schemaName;
    private final String jdbcUrl;
    private final String username;
    private final String password;
    private final DataSource dataSource;

    private MySqlTestSchema(String baseUrl, String schemaName, String jdbcUrl,
                            String username, String password, DataSource dataSource) {
        this.baseUrl = baseUrl;
        this.schemaName = schemaName;
        this.jdbcUrl = jdbcUrl;
        this.username = username;
        this.password = password;
        this.dataSource = dataSource;
    }

    /**
     * 创建独立测试 schema 并执行中央 schema 与种子脚本。
     *
     * @return 已初始化的测试 schema
     */
    public static MySqlTestSchema create() {
        return create(true, false);
    }

    /**
     * 创建独立测试 schema 并执行中央基础种子与 sample 种子。
     *
     * @return 已初始化基础与 sample 数据的测试 schema
     */
    public static MySqlTestSchema createWithSampleData() {
        return create(true, true);
    }

    /**
     * 创建独立测试 schema，只执行中央 schema，不加载演示种子。
     *
     * @return 已初始化表结构的测试 schema
     */
    public static MySqlTestSchema createSchemaOnly() {
        MySqlTestSchema schema = create(false, false);
        schema.seedRootDepartment();
        return schema;
    }

    private static MySqlTestSchema create(boolean seedData, boolean sampleData) {
        String baseUrl = normalizeBaseUrl(requireEnvironment(URL_ENV));
        String username = requireEnvironment(USER_ENV);
        String password = System.getenv(PASSWORD_ENV);
        if (password == null) {
            password = "";
        }

        String schemaName = "ih_test_" + UUID.randomUUID().toString()
                .replace("-", "").substring(0, 16);
        createDatabase(baseUrl, schemaName, username, password);
        CREATED_SCHEMAS.add(new SchemaHandle(baseUrl, schemaName, username, password));

        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("com.mysql.cj.jdbc.Driver");
        dataSource.setUrl(jdbcUrl(baseUrl, schemaName));
        dataSource.setUsername(username);
        dataSource.setPassword(password);
        MySqlTestSchema schema = new MySqlTestSchema(
                baseUrl, schemaName, jdbcUrl(baseUrl, schemaName), username, password, dataSource);
        schema.runScripts(seedData, sampleData);
        return schema;
    }

    /** 返回指向测试 schema 的数据源。 */
    public DataSource dataSource() {
        return dataSource;
    }

    /** 返回测试 schema 的 JDBC URL。 */
    public String jdbcUrl() {
        return jdbcUrl;
    }

    /** 返回测试 MySQL 用户名。 */
    public String username() {
        return username;
    }

    /** 返回测试 MySQL 密码。 */
    public String password() {
        return password;
    }

    /** 返回测试 schema 名称。 */
    public String schemaName() {
        return schemaName;
    }

    /** 删除测试 schema；清理失败不阻断测试，残留由 JVM 退出钩子兜底。 */
    @Override
    public void close() {
        try (Connection connection = DriverManager.getConnection(adminUrl(baseUrl), username, password);
             Statement statement = connection.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS `" + schemaName + "`");
        } catch (SQLException ignored) {
            // 测试上下文可能仍持有连接，清理失败不应掩盖真正的断言结果。
        } finally {
            CREATED_SCHEMAS.remove(new SchemaHandle(baseUrl, schemaName, username, password));
        }
    }

    private void runScripts(boolean seedData, boolean sampleData) {
        List<Resource> scripts = new ArrayList<>();
        scripts.add(new ClassPathResource("relation/sql/schema.sql"));
        if (seedData) {
            scripts.add(renderedBaseSeedScript());
        }
        if (sampleData) {
            scripts.add(new ClassPathResource("sample/sample-data.sql"));
        }
        ResourceDatabasePopulator populator =
                new ResourceDatabasePopulator(scripts.toArray(Resource[]::new));
        populator.setSqlScriptEncoding(StandardCharsets.UTF_8.name());
        populator.setContinueOnError(false);
        populator.execute(dataSource);
    }

    /**
     * 读取中央基础种子脚本并把凭据占位符渲染为确定性测试值。
     * <p>生产路径由 `scripts/db-init.sh` 随机渲染同一组占位符；测试层只提供固定
     * 测试值，保证种子断言可重复。占位符残留说明 data.sql 与 db-init/测试渲染口径漂移，立即失败。</p>
     *
     * @return 已渲染的基础种子脚本资源
     */
    private Resource renderedBaseSeedScript() {
        String sql;
        try (InputStream in = new ClassPathResource("relation/sql/data.sql").getInputStream()) {
            sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("无法读取中央基础种子脚本 relation/sql/data.sql", e);
        }
        String rendered = sql
                .replace("__IH_SEED_ADMIN_CLIENT_SECRET__", TEST_ADMIN_CLIENT_SECRET)
                .replace("__IH_SEED_PORTAL_CLIENT_SECRET__", TEST_PORTAL_CLIENT_SECRET)
                .replace("__IH_SEED_ADMIN_PASSWORD_HASH__", SEEDED_ADMIN_PASSWORD_HASH_BODY);
        if (rendered.contains("__IH_SEED_")) {
            throw new IllegalStateException("基础种子凭据占位符未完全渲染（与 db-init.sh 口径不一致）");
        }
        return new ByteArrayResource(rendered.getBytes(StandardCharsets.UTF_8));
    }

    private void seedRootDepartment() {
        JdbcClient.create(dataSource).sql("""
                        INSERT INTO ud_dept
                          (id, dept_code, name, parent_id, sort_order, archived, create_time, update_time)
                        VALUES (0, 'ROOT', '根组织', NULL, 0, 0, 1, 1)
                        """)
                .update();
    }

    private static void createDatabase(String baseUrl, String schemaName,
                                       String username, String password) {
        try (Connection connection = DriverManager.getConnection(adminUrl(baseUrl), username, password);
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE `" + schemaName
                    + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_bin");
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Unable to create MySQL test schema. Check " + URL_ENV + ", "
                            + USER_ENV + ", " + PASSWORD_ENV
                            + " and CREATE DATABASE privilege.", e);
        }
    }

    private static String normalizeBaseUrl(String rawUrl) {
        String url = rawUrl.trim();
        int queryIndex = url.indexOf('?');
        if (queryIndex >= 0) {
            url = url.substring(0, queryIndex);
        }
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        int schemeEnd = url.indexOf("://");
        if (schemeEnd < 0 || !url.startsWith("jdbc:mysql://")) {
            throw new IllegalArgumentException(URL_ENV + " must start with jdbc:mysql://");
        }
        int pathStart = url.indexOf('/', schemeEnd + 3);
        if (pathStart >= 0 && pathStart < url.length() - 1) {
            throw new IllegalArgumentException(
                    URL_ENV + " must point to the MySQL server only, without a schema");
        }
        return url;
    }

    private static String adminUrl(String baseUrl) {
        return baseUrl + "/?" + CONNECTION_PARAMETERS;
    }

    private static String jdbcUrl(String baseUrl, String schemaName) {
        return baseUrl + "/" + schemaName + "?" + CONNECTION_PARAMETERS;
    }

    private static String requireEnvironment(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing required test environment variable: " + name);
        }
        return value;
    }

    /**
     * 已创建测试 schema 的清理句柄。
     *
     * @param baseUrl   MySQL 服务器地址
     * @param schemaName schema 名称
     * @param username  用户名
     * @param password  密码
     * @author kewen
     * @since 2026-12-09
     */
    private record SchemaHandle(String baseUrl, String schemaName, String username, String password) {

        /** 尽力删除 schema，不抛异常，供 JVM 退出钩子使用。 */
        private void dropQuietly() {
            try (Connection connection = DriverManager.getConnection(
                    adminUrl(baseUrl), username, password);
                 Statement statement = connection.createStatement()) {
                statement.execute("DROP DATABASE IF EXISTS `" + schemaName + "`");
            } catch (SQLException ignored) {
                // 测试清理失败不应阻断 JVM 退出。
            }
        }
    }
}

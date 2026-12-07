package com.cu.sso.server.application;

import com.cu.sso.application.core.host.ApplicationRegistry;
import com.cu.sso.application.core.model.ApplicationInstanceView;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 通用应用注册表的 JdbcClient 实现：只查询已启用的应用，
 * 并把应用行映射为插件侧只读视图。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Repository
public class JdbcApplicationRegistry implements ApplicationRegistry {

    /** JDBC 客户端，直接执行 SQL。 */
    private final JdbcClient jdbcClient;

    public JdbcApplicationRegistry(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 按应用标识查询启用应用；空白或停用返回空。 */
    @Override
    public Optional<ApplicationInstanceView> findByApplicationId(String applicationId) {
        if (applicationId == null || applicationId.isBlank()) {
            return Optional.empty();
        }
        return jdbcClient.sql("""
                        SELECT * FROM application
                        WHERE application_id = :applicationId AND enabled = 1
                        """)
                .param("applicationId", applicationId)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    /** 按插件标识 + 应用键查询启用应用，避免不同插件复用同一 client_id 时串用。 */
    @Override
    public Optional<ApplicationInstanceView> findByPluginIdAndKey(String applicationPluginId, String applicationKey) {
        if (applicationPluginId == null || applicationPluginId.isBlank()
                || applicationKey == null || applicationKey.isBlank()) {
            return Optional.empty();
        }
        return jdbcClient.sql("""
                        SELECT * FROM application
                        WHERE application_plugin_id = :pluginId
                          AND application_key = :applicationKey
                          AND enabled = 1
                        """)
                .param("pluginId", applicationPluginId)
                .param("applicationKey", applicationKey)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    /** 返回唯一默认应用；多个默认值时按创建时间取最早的一条。 */
    @Override
    public Optional<ApplicationInstanceView> findDefault() {
        return jdbcClient.sql("""
                        SELECT * FROM application
                        WHERE is_default = 1 AND enabled = 1
                        ORDER BY created_at ASC, application_id ASC
                        LIMIT 1
                        """)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    /** 把 application 行映射为插件侧只读视图。 */
    private ApplicationInstanceView mapRow(ResultSet rs) throws SQLException {
        return new ApplicationInstanceView(
                rs.getString("application_id"),
                rs.getString("application_name"),
                rs.getString("application_plugin_id"),
                rs.getString("application_key"),
                rs.getString("application_plugin_attributes"));
    }
}

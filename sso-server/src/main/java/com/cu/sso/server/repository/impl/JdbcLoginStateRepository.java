package com.cu.sso.server.repository.impl;

import com.cu.sso.server.model.LoginStage;
import com.cu.sso.server.model.LoginState;
import com.cu.sso.server.repository.LoginStateRepository;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * 登录态仓储的 JdbcClient 实现：直接操作 login_state 表；
 * require_step1_authns、require_step2_authns 两个列表字段以 JSON 文本存储。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Repository
public class JdbcLoginStateRepository implements LoginStateRepository {

    /** JDBC 客户端，直接执行 SQL。 */
    private final JdbcClient jdbcClient;

    /** JSON 序列化器，用于列表字段与数据库文本的互转。 */
    private final ObjectMapper objectMapper;

    public JdbcLoginStateRepository(JdbcClient jdbcClient, ObjectMapper objectMapper) {
        this.jdbcClient = jdbcClient;
        this.objectMapper = objectMapper;
    }

    /** 插入完整登录态；列表字段转 JSON，布尔字段转 SQLite 的 1/0。 */
    @Override
    public void save(LoginState state) {
        jdbcClient.sql("""
                INSERT INTO login_state (login_state_id, stage, login_flow, application_plugin_instance_id, application_name,
                    bind_session_id, ud_account_uuid, require_step1_authns, step1_authn_source_uuid,
                    require_2fa, require_step2_authns, step2_authn_source_uuid,
                    require_set_password, require_set_password_reason, sp_code_payload,
                    check_application_permission, created_at, expires_at)
                VALUES (:loginStateId, :stage, :loginFlow, :applicationPluginInstanceId, :applicationName,
                    :bindSessionId, :udAccountUuid, :requireStep1Authns, :step1AuthnSourceUuid,
                    :require2Fa, :requireStep2Authns, :step2AuthnSourceUuid,
                    :requireSetPassword, :requireSetPasswordReason, :spCodePayload,
                    :checkApplicationPermission, :createdAt, :expiresAt)
                """)
                .param("loginStateId", state.getLoginStateId())
                .param("stage", state.getStage().name())
                .param("loginFlow", state.getLoginFlow())
                .param("applicationPluginInstanceId", state.getApplicationPluginInstanceId())
                .param("applicationName", state.getApplicationName())
                .param("bindSessionId", state.getBindSessionId())
                .param("udAccountUuid", state.getUdAccountUuid())
                .param("requireStep1Authns", toJson(state.getRequireStep1Authns()))
                .param("step1AuthnSourceUuid", state.getStep1AuthnSourceUuid())
                .param("require2Fa", state.isRequire2Fa() ? 1 : 0)
                .param("requireStep2Authns", toJson(state.getRequireStep2Authns()))
                .param("step2AuthnSourceUuid", state.getStep2AuthnSourceUuid())
                .param("requireSetPassword", state.isRequireSetPassword() ? 1 : 0)
                .param("requireSetPasswordReason", state.getRequireSetPasswordReason())
                .param("spCodePayload", state.getSpCodePayload())
                .param("checkApplicationPermission", state.isCheckApplicationPermission() ? 1 : 0)
                .param("createdAt", state.getCreatedAt())
                .param("expiresAt", state.getExpiresAt())
                .update();
    }

    /** 查询条件包含 expires_at > now，过期的登录态视为不存在。 */
    @Override
    public Optional<LoginState> findById(String loginStateId) {
        // 过期时间由初始化时确定，查询不会顺延有效期；等于 now 也视为已过期。
        long now = Instant.now().getEpochSecond();
        return jdbcClient.sql("SELECT * FROM login_state WHERE login_state_id = :id AND expires_at > :now")
                .param("id", loginStateId)
                .param("now", now)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    /** 更新除 created_at 外的全部可变字段。 */
    @Override
    public void update(LoginState state) {
        // 阶段、认证结果、会话绑定等字段会在各登录步骤中被修改，统一覆盖写入。
        jdbcClient.sql("""
                UPDATE login_state SET stage = :stage, login_flow = :loginFlow,
                    application_plugin_instance_id = :applicationPluginInstanceId, application_name = :applicationName,
                    bind_session_id = :bindSessionId, ud_account_uuid = :udAccountUuid,
                    require_step1_authns = :requireStep1Authns, step1_authn_source_uuid = :step1AuthnSourceUuid,
                    require_2fa = :require2Fa, require_step2_authns = :requireStep2Authns,
                    step2_authn_source_uuid = :step2AuthnSourceUuid,
                    require_set_password = :requireSetPassword, require_set_password_reason = :requireSetPasswordReason,
                    sp_code_payload = :spCodePayload, check_application_permission = :checkApplicationPermission,
                    expires_at = :expiresAt
                WHERE login_state_id = :loginStateId
                """)
                .param("stage", state.getStage().name())
                .param("loginFlow", state.getLoginFlow())
                .param("applicationPluginInstanceId", state.getApplicationPluginInstanceId())
                .param("applicationName", state.getApplicationName())
                .param("bindSessionId", state.getBindSessionId())
                .param("udAccountUuid", state.getUdAccountUuid())
                .param("requireStep1Authns", toJson(state.getRequireStep1Authns()))
                .param("step1AuthnSourceUuid", state.getStep1AuthnSourceUuid())
                .param("require2Fa", state.isRequire2Fa() ? 1 : 0)
                .param("requireStep2Authns", toJson(state.getRequireStep2Authns()))
                .param("step2AuthnSourceUuid", state.getStep2AuthnSourceUuid())
                .param("requireSetPassword", state.isRequireSetPassword() ? 1 : 0)
                .param("requireSetPasswordReason", state.getRequireSetPasswordReason())
                .param("spCodePayload", state.getSpCodePayload())
                .param("checkApplicationPermission", state.isCheckApplicationPermission() ? 1 : 0)
                .param("expiresAt", state.getExpiresAt())
                .param("loginStateId", state.getLoginStateId())
                .update();
    }

    /** 仅当登录态仍处于 expectedStage 且未过期时更新全部可变字段。 */
    @Override
    public int updateIfStage(LoginState state, LoginStage expectedStage) {
        long now = Instant.now().getEpochSecond();
        return jdbcClient.sql("""
                UPDATE login_state SET stage = :stage, login_flow = :loginFlow,
                    application_plugin_instance_id = :applicationPluginInstanceId, application_name = :applicationName,
                    bind_session_id = :bindSessionId, ud_account_uuid = :udAccountUuid,
                    require_step1_authns = :requireStep1Authns, step1_authn_source_uuid = :step1AuthnSourceUuid,
                    require_2fa = :require2Fa, require_step2_authns = :requireStep2Authns,
                    step2_authn_source_uuid = :step2AuthnSourceUuid,
                    require_set_password = :requireSetPassword, require_set_password_reason = :requireSetPasswordReason,
                    sp_code_payload = :spCodePayload, check_application_permission = :checkApplicationPermission,
                    expires_at = :expiresAt
                WHERE login_state_id = :loginStateId
                  AND stage = :expectedStage
                  AND expires_at > :now
                """)
                .param("stage", state.getStage().name())
                .param("loginFlow", state.getLoginFlow())
                .param("applicationPluginInstanceId", state.getApplicationPluginInstanceId())
                .param("applicationName", state.getApplicationName())
                .param("bindSessionId", state.getBindSessionId())
                .param("udAccountUuid", state.getUdAccountUuid())
                .param("requireStep1Authns", toJson(state.getRequireStep1Authns()))
                .param("step1AuthnSourceUuid", state.getStep1AuthnSourceUuid())
                .param("require2Fa", state.isRequire2Fa() ? 1 : 0)
                .param("requireStep2Authns", toJson(state.getRequireStep2Authns()))
                .param("step2AuthnSourceUuid", state.getStep2AuthnSourceUuid())
                .param("requireSetPassword", state.isRequireSetPassword() ? 1 : 0)
                .param("requireSetPasswordReason", state.getRequireSetPasswordReason())
                .param("spCodePayload", state.getSpCodePayload())
                .param("checkApplicationPermission", state.isCheckApplicationPermission() ? 1 : 0)
                .param("expiresAt", state.getExpiresAt())
                .param("loginStateId", state.getLoginStateId())
                .param("expectedStage", expectedStage.name())
                .param("now", now)
                .update();
    }

    /** 按 ID 物理删除登录态，不检查阶段或过期时间。 */
    @Override
    public void deleteById(String loginStateId) {
        jdbcClient.sql("DELETE FROM login_state WHERE login_state_id = :id")
                .param("id", loginStateId)
                .update();
    }

    /** 把 login_state 行映射为实体；JSON 列表字段反序列化为 List。 */
    private LoginState mapRow(ResultSet rs) throws SQLException {
        LoginState state = new LoginState();
        state.setLoginStateId(rs.getString("login_state_id"));
        state.setStage(LoginStage.valueOf(rs.getString("stage")));
        state.setLoginFlow(rs.getString("login_flow"));
        state.setApplicationPluginInstanceId(rs.getString("application_plugin_instance_id"));
        state.setApplicationName(rs.getString("application_name"));
        state.setBindSessionId(rs.getString("bind_session_id"));
        state.setUdAccountUuid(rs.getString("ud_account_uuid"));
        // 数据库中的 JSON 文本还原为列表，空值按空列表处理，避免上层反复判空。
        state.setRequireStep1Authns(fromJson(rs.getString("require_step1_authns")));
        state.setStep1AuthnSourceUuid(rs.getString("step1_authn_source_uuid"));
        state.setRequire2Fa(rs.getInt("require_2fa") == 1);
        state.setRequireStep2Authns(fromJson(rs.getString("require_step2_authns")));
        state.setStep2AuthnSourceUuid(rs.getString("step2_authn_source_uuid"));
        state.setRequireSetPassword(rs.getInt("require_set_password") == 1);
        state.setRequireSetPasswordReason(rs.getString("require_set_password_reason"));
        state.setSpCodePayload(rs.getString("sp_code_payload"));
        state.setCheckApplicationPermission(rs.getInt("check_application_permission") == 1);
        state.setCreatedAt(rs.getLong("created_at"));
        state.setExpiresAt(rs.getLong("expires_at"));
        return state;
    }

    /** 把字符串列表序列化为 JSON 文本；null 保持 null。 */
    private String toJson(List<String> list) {
        if (list == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(list);
        } catch (JacksonException e) {
            throw new RuntimeException("Failed to serialize list to JSON", e);
        }
    }

    /** 把 JSON 文本反序列化为字符串列表；null 或空白返回空列表。 */
    private List<String> fromJson(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (JacksonException e) {
            throw new RuntimeException("Failed to deserialize JSON to list", e);
        }
    }
}

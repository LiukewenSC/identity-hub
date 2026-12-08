package com.cu.sso.server.repository.impl;

import com.cu.sso.server.model.LoginSession;
import com.cu.sso.server.repository.LoginSessionRepository;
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
 * 登录会话仓储的 JdbcClient 实现：直接操作 login_session 表；
 * finish_auth_ids 列表以 JSON 文本存储。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Repository
public class JdbcLoginSessionRepository implements LoginSessionRepository {

    /** JDBC 客户端，直接执行 SQL。 */
    private final JdbcClient jdbcClient;

    /** JSON 序列化器，用于列表字段与数据库文本的互转。 */
    private final ObjectMapper objectMapper;

    public JdbcLoginSessionRepository(JdbcClient jdbcClient, ObjectMapper objectMapper) {
        this.jdbcClient = jdbcClient;
        this.objectMapper = objectMapper;
    }

    /** 插入新会话，首次登录与最近登录时间通常相同。 */
    @Override
    public void save(LoginSession session) {
        jdbcClient.sql("""
                INSERT INTO login_session (session_id, user_id, username, finish_auth_ids,
                    security_level, first_login_ip, last_login_ip, first_login_time, last_login_time,
                    touch_time, created_at, expires_at)
                VALUES (:sessionId, :userId, :username, :finishAuthIds,
                    :securityLevel, :firstLoginIp, :lastLoginIp, :firstLoginTime, :lastLoginTime,
                    :touchTime, :createdAt, :expiresAt)
                """)
                .param("sessionId", session.getSessionId())
                .param("userId", session.getUserId())
                .param("username", session.getUsername())
                .param("finishAuthIds", toJson(session.getFinishAuthIds()))
                .param("securityLevel", session.getSecurityLevel())
                .param("firstLoginIp", session.getFirstLoginIp())
                .param("lastLoginIp", session.getLastLoginIp())
                .param("firstLoginTime", session.getFirstLoginTime())
                .param("lastLoginTime", session.getLastLoginTime())
                .param("touchTime", session.getTouchTime())
                .param("createdAt", session.getCreatedAt())
                .param("expiresAt", session.getExpiresAt())
                .update();
    }

    /** 查询条件包含 expires_at > now，过期的会话视为不存在。 */
    @Override
    public Optional<LoginSession> findById(String sessionId) {
        // 过期会话即使记录仍留在表中，也会被当作不存在。
        long now = Instant.now().getEpochSecond();
        return jdbcClient.sql("SELECT * FROM login_session WHERE session_id = :id AND expires_at > :now")
                .param("id", sessionId)
                .param("now", now)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    /** 更新会话身份、认证来源、登录信息与过期时间，不修改首次登录时间和创建时间。 */
    @Override
    public void update(LoginSession session) {
        jdbcClient.sql("""
                UPDATE login_session SET user_id = :userId, username = :username,
                    finish_auth_ids = :finishAuthIds, security_level = :securityLevel,
                    first_login_ip = :firstLoginIp, last_login_ip = :lastLoginIp,
                    first_login_time = :firstLoginTime, last_login_time = :lastLoginTime,
                    touch_time = :touchTime, expires_at = :expiresAt
                WHERE session_id = :sessionId
                """)
                .param("userId", session.getUserId())
                .param("username", session.getUsername())
                .param("finishAuthIds", toJson(session.getFinishAuthIds()))
                .param("securityLevel", session.getSecurityLevel())
                .param("firstLoginIp", session.getFirstLoginIp())
                .param("lastLoginIp", session.getLastLoginIp())
                .param("firstLoginTime", session.getFirstLoginTime())
                .param("lastLoginTime", session.getLastLoginTime())
                .param("touchTime", session.getTouchTime())
                .param("expiresAt", session.getExpiresAt())
                .param("sessionId", session.getSessionId())
                .update();
    }

    /** 按 ID 删除会话，过期会话登出时即使已查不到也会执行删除。 */
    @Override
    public void deleteById(String sessionId) {
        jdbcClient.sql("DELETE FROM login_session WHERE session_id = :id")
                .param("id", sessionId)
                .update();
    }

    /** 删除某个用户的全部会话，用于禁用、锁定或归档后的即时失效。 */
    @Override
    public int deleteByUserId(long userId) {
        return jdbcClient.sql("DELETE FROM login_session WHERE user_id = :userId")
                .param("userId", userId)
                .update();
    }

    /** 仅对未过期会话生效；touch_time 取当前时间，expires_at 顺延到 newExpiresAt。 */
    @Override
    public void touch(String sessionId, long newExpiresAt) {
        long now = Instant.now().getEpochSecond();
        // WHERE 条件保证已过期会话不会被重新激活，但本方法不返回是否更新成功。
        jdbcClient.sql("""
                UPDATE login_session SET touch_time = :touchTime, expires_at = :newExpiresAt
                WHERE session_id = :sessionId AND expires_at > :now
                """)
                .param("touchTime", now)
                .param("newExpiresAt", newExpiresAt)
                .param("sessionId", sessionId)
                .param("now", now)
                .update();
    }

    /** 把 login_session 行映射为实体；JSON 列表字段反序列化为 List。 */
    private LoginSession mapRow(ResultSet rs) throws SQLException {
        LoginSession session = new LoginSession();
        session.setSessionId(rs.getString("session_id"));
        session.setUserId(rs.getObject("user_id") == null ? null : rs.getLong("user_id"));
        session.setUsername(rs.getString("username"));
        session.setFinishAuthIds(fromJson(rs.getString("finish_auth_ids")));
        session.setSecurityLevel(rs.getInt("security_level"));
        session.setFirstLoginIp(rs.getString("first_login_ip"));
        session.setLastLoginIp(rs.getString("last_login_ip"));
        session.setFirstLoginTime(rs.getLong("first_login_time"));
        session.setLastLoginTime(rs.getLong("last_login_time"));
        session.setTouchTime(rs.getLong("touch_time"));
        session.setCreatedAt(rs.getLong("created_at"));
        session.setExpiresAt(rs.getLong("expires_at"));
        return session;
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

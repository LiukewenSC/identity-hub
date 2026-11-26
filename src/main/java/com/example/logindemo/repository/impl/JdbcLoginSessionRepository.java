package com.example.logindemo.repository.impl;

import com.example.logindemo.model.LoginSession;
import com.example.logindemo.repository.LoginSessionRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Repository
public class JdbcLoginSessionRepository implements LoginSessionRepository {

    private final JdbcClient jdbcClient;
    private final ObjectMapper objectMapper;

    public JdbcLoginSessionRepository(JdbcClient jdbcClient, ObjectMapper objectMapper) {
        this.jdbcClient = jdbcClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public void save(LoginSession session) {
        jdbcClient.sql("""
                INSERT INTO login_session (session_id, ud_account_uuid, username, finish_auth_ids,
                    security_level, first_login_ip, last_login_ip, first_login_time, last_login_time,
                    touch_time, created_at, expires_at)
                VALUES (:sessionId, :udAccountUuid, :username, :finishAuthIds,
                    :securityLevel, :firstLoginIp, :lastLoginIp, :firstLoginTime, :lastLoginTime,
                    :touchTime, :createdAt, :expiresAt)
                """)
                .param("sessionId", session.getSessionId())
                .param("udAccountUuid", session.getUdAccountUuid())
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

    @Override
    public Optional<LoginSession> findById(String sessionId) {
        long now = Instant.now().getEpochSecond();
        return jdbcClient.sql("SELECT * FROM login_session WHERE session_id = :id AND expires_at > :now")
                .param("id", sessionId)
                .param("now", now)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public void update(LoginSession session) {
        jdbcClient.sql("""
                UPDATE login_session SET ud_account_uuid = :udAccountUuid, username = :username,
                    finish_auth_ids = :finishAuthIds, security_level = :securityLevel,
                    first_login_ip = :firstLoginIp, last_login_ip = :lastLoginIp,
                    first_login_time = :firstLoginTime, last_login_time = :lastLoginTime,
                    touch_time = :touchTime, expires_at = :expiresAt
                WHERE session_id = :sessionId
                """)
                .param("udAccountUuid", session.getUdAccountUuid())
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

    @Override
    public void deleteById(String sessionId) {
        jdbcClient.sql("DELETE FROM login_session WHERE session_id = :id")
                .param("id", sessionId)
                .update();
    }

    @Override
    public void touch(String sessionId, long newExpiresAt) {
        long now = Instant.now().getEpochSecond();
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

    private LoginSession mapRow(ResultSet rs) throws SQLException {
        LoginSession session = new LoginSession();
        session.setSessionId(rs.getString("session_id"));
        session.setUdAccountUuid(rs.getString("ud_account_uuid"));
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

    private String toJson(List<String> list) {
        if (list == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(list);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize list to JSON", e);
        }
    }

    private List<String> fromJson(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to deserialize JSON to list", e);
        }
    }
}

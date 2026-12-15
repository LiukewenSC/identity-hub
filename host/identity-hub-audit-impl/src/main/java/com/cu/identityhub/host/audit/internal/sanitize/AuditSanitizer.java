package com.cu.identityhub.host.audit.internal.sanitize;

import com.cu.identityhub.host.audit.AuditEventCommand;
import com.cu.identityhub.host.audit.internal.model.AuditEventPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 审计事件净化器：把调用方命令转成不可变载荷，集中处理敏感键、长度与详情大小。
 *
 * <p>净化发生在入队之前，消费端和存储层不再接触原始命令；任何净化失败都不能
 * 影响业务流程，调用方由 recorder 统一吞掉异常并告警。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
public class AuditSanitizer {

    /** 诊断日志；不输出详情内容和敏感值。 */
    private static final Logger log = LoggerFactory.getLogger(AuditSanitizer.class);

    /** User-Agent 最大长度。 */
    private static final int MAX_USER_AGENT = 512;

    /** 请求路径最大长度。 */
    private static final int MAX_PATH = 256;

    /** IP 最大长度（IPv6 最长 45）。 */
    private static final int MAX_IP = 64;

    /** 动作名最大长度。 */
    private static final int MAX_ACTION = 128;

    /** 业务标识最大长度。 */
    private static final int MAX_IDENTIFIER = 128;

    /** 展示名最大长度。 */
    private static final int MAX_NAME = 256;

    /** 结果码最大长度。 */
    private static final int MAX_RESULT_CODE = 128;

    /** 详情单值最大长度。 */
    private static final int MAX_DETAIL_VALUE = 1_024;

    /** 详情整体 JSON 最大字节数。 */
    private static final int MAX_DETAIL_JSON_BYTES = 8_192;

    /** 详情最大键数量。 */
    private static final int MAX_DETAIL_ENTRIES = 100;

    /** 详情最大嵌套深度。 */
    private static final int MAX_DETAIL_DEPTH = 3;

    /** 敏感键片段：出现即丢弃。 */
    private static final List<String> SENSITIVE_FRAGMENTS = List.of(
            "password", "passwd", "pwd", "secret", "token", "credential",
            "cookie", "authorization", "session", "verificationcode", "smscode", "emailcode");

    /** 精确敏感键：避免误伤 resultCode/errorCode 等。 */
    private static final List<String> SENSITIVE_EXACT = List.of("code");

    /** JSON 序列化器。 */
    private final ObjectMapper objectMapper;

    /**
     * 创建净化器。
     *
     * @param objectMapper JSON 序列化器
     */
    public AuditSanitizer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 把命令转换为不可变载荷。
     *
     * @param command    审计命令
     * @param eventId    事件 ID
     * @param occurredAt 事件发生时间
     * @return 净化后的载荷
     */
    public AuditEventPayload sanitize(AuditEventCommand command, long eventId, Instant occurredAt) {
        return new AuditEventPayload(
                eventId,
                occurredAt.toEpochMilli(),
                command.category(),
                truncate(command.action(), MAX_ACTION),
                command.outcome(),
                command.actorType(),
                truncate(command.actorId(), MAX_IDENTIFIER),
                truncate(command.actorName(), MAX_NAME),
                truncate(command.targetType(), MAX_IDENTIFIER),
                truncate(command.targetId(), MAX_IDENTIFIER),
                truncate(command.targetName(), MAX_NAME),
                truncate(command.applicationInstanceId(), MAX_IDENTIFIER),
                truncate(command.authnSourceInstanceId(), MAX_IDENTIFIER),
                truncate(command.loginStateId(), MAX_IDENTIFIER),
                truncate(command.traceId(), MAX_IDENTIFIER),
                truncate(command.ip(), MAX_IP),
                truncate(command.userAgent(), MAX_USER_AGENT),
                normalizePath(command.requestPath()),
                truncate(command.resultCode(), MAX_RESULT_CODE),
                sanitizeDetail(command.detail()));
    }

    /**
     * 净化详情并序列化为 JSON；序列化失败或超限时返回截断标记。
     *
     * @param detail 原始详情
     * @return 净化后的 JSON
     */
    String sanitizeDetail(Map<String, Object> detail) {
        if (detail == null || detail.isEmpty()) {
            return "{}";
        }
        Map<String, Object> sanitized = sanitizeMap(detail, 0);
        try {
            String json = objectMapper.writeValueAsString(sanitized);
            if (json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_DETAIL_JSON_BYTES) {
                log.warn("Audit detail exceeds size limit and was truncated");
                return "{\"_truncated\":true}";
            }
            return json;
        } catch (JacksonException e) {
            log.warn("Failed to serialize audit detail: exception={}", e.getClass().getSimpleName());
            return "{}";
        }
    }

    private Map<String, Object> sanitizeMap(Map<?, ?> source, int depth) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (depth > MAX_DETAIL_DEPTH) {
            result.put("_truncated", true);
            return result;
        }
        int count = 0;
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            String key = String.valueOf(entry.getKey());
            if (isSensitiveKey(key)) {
                continue;
            }
            if (count++ >= MAX_DETAIL_ENTRIES) {
                result.put("_truncated", true);
                break;
            }
            result.put(truncate(key, 64), sanitizeValue(key, entry.getValue(), depth + 1));
        }
        return result;
    }

    private Object sanitizeValue(String key, Object value, int depth) {
        if (value == null) {
            return null;
        }
        if (value instanceof String text) {
            String sanitized = truncate(text, MAX_DETAIL_VALUE);
            String normalizedKey = normalize(key);
            if (normalizedKey.contains("email")) {
                return maskEmail(sanitized);
            }
            if (normalizedKey.contains("phone") || normalizedKey.contains("mobile")) {
                return maskPhone(sanitized);
            }
            return sanitized;
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value;
        }
        if (value instanceof Map<?, ?> map) {
            return sanitizeMap(map, depth);
        }
        if (value instanceof Iterable<?> iterable) {
            List<Object> items = new ArrayList<>();
            int count = 0;
            for (Object item : iterable) {
                if (count++ >= MAX_DETAIL_ENTRIES) {
                    items.add("[TRUNCATED]");
                    break;
                }
                items.add(item == null ? null : sanitizeValue(key, item, depth + 1));
            }
            return items;
        }
        return truncate(String.valueOf(value), MAX_DETAIL_VALUE);
    }

    private boolean isSensitiveKey(String key) {
        String normalized = normalize(key);
        if (SENSITIVE_EXACT.contains(normalized)) {
            return true;
        }
        for (String fragment : SENSITIVE_FRAGMENTS) {
            if (normalized.contains(fragment)) {
                return true;
            }
        }
        return false;
    }

    private String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
    }

    private String normalizePath(String path) {
        if (path == null || path.isBlank()) {
            return path;
        }
        int query = path.indexOf('?');
        String withoutQuery = query >= 0 ? path.substring(0, query) : path;
        int fragment = withoutQuery.indexOf('#');
        if (fragment >= 0) {
            withoutQuery = withoutQuery.substring(0, fragment);
        }
        return truncate(withoutQuery, MAX_PATH);
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    private String maskEmail(String value) {
        int at = value.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        String local = value.substring(0, at);
        String domain = value.substring(at);
        return (local.length() <= 1 ? "*" : local.charAt(0) + "***") + domain;
    }

    private String maskPhone(String value) {
        String digits = value.replaceAll("\\D", "");
        if (digits.length() < 7) {
            return "***";
        }
        return digits.substring(0, 3) + "****" + digits.substring(digits.length() - 4);
    }
}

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

    /** 详情全局最大节点数：所有容器共享同一预算，防止宽幅详情绕过单容器上限。 */
    private static final int MAX_DETAIL_NODES = 200;

    /** 敏感键片段：出现即丢弃。 */
    private static final List<String> SENSITIVE_FRAGMENTS = List.of(
            "password", "passwd", "pwd", "secret", "token", "credential",
            "cookie", "authorization", "session", "verification", "verifycode", "smscode", "emailcode",
            "captcha", "otp", "totp", "passcode", "apikey", "privatekey", "secretkey", "authcode");

    /** 精确敏感键：避免误伤 resultCode/errorCode 等。 */
    private static final List<String> SENSITIVE_EXACT = List.of("code", "pin", "otp", "captcha");

    /**
     * 详情中须先摘要再落 JSON 的标识键（归一化后精确匹配）：登录态与追踪标识不在敏感键清单中，
     * 若直接丢弃会损失跨字段关联，故与列语义一致地改存摘要，凭摘要仍可关联同一登录态/轨迹。
     */
    private static final List<String> HASHED_IDENTIFIER_EXACT = List.of("loginstateid", "traceid");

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
                // 登录态/追踪标识只存 SHA-256 摘要原文不落库；查询侧用同一摘要函数匹配，过滤能力不变。
                AuditIdentifierDigest.digest(command.loginStateId()),
                AuditIdentifierDigest.digest(command.traceId()),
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
        // 遍历期用全局节点/字节预算统一收口所有容器：先全量构造再查体量会让
        // 深层或宽幅详情在请求线程上无限放大，预算必须在访问子元素之前消费。
        TraversalBudget budget = new TraversalBudget();
        Map<String, Object> sanitized = sanitizeMap(detail, 0, budget);
        if (budget.exceeded()) {
            log.warn("Audit detail exceeds size limit and was truncated");
            return "{\"_truncated\":true}";
        }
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

    private Map<String, Object> sanitizeMap(Map<?, ?> source, int depth, TraversalBudget budget) {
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
            // 标识键走摘要保留关联，不按敏感键丢弃；其余敏感键仍按既有语义整键丢弃。
            if (isSensitiveKey(key) && !isHashedIdentifierKey(key)) {
                continue;
            }
            if (count++ >= MAX_DETAIL_ENTRIES || budget.exceeded()) {
                result.put("_truncated", true);
                break;
            }
            budget.consume(key.length() + 16);
            result.put(truncate(key, 64), sanitizeValue(key, entry.getValue(), depth + 1, budget));
        }
        return result;
    }

    private Object sanitizeValue(String key, Object value, int depth, TraversalBudget budget) {
        if (value == null) {
            return null;
        }
        // 深度检查必须覆盖全部容器入口（含 Iterable/数组），否则自引用集合可无限递归。
        if (depth > MAX_DETAIL_DEPTH || budget.exceeded()) {
            return "[TRUNCATED]";
        }
        if (value instanceof String text) {
            // 标识键先对完整原文摘要再入账：摘要固定 64 字符，与列摘要一致，不先截断以免关联值漂移。
            if (isHashedIdentifierKey(key)) {
                String hashed = AuditIdentifierDigest.digest(text);
                budget.consume(hashed.length() + key.length());
                return hashed;
            }
            String sanitized = truncate(text, MAX_DETAIL_VALUE);
            budget.consume(sanitized.length() + key.length());
            return maskIfNeeded(key, sanitized);
        }
        if (value instanceof Number number) {
            budget.consume(16);
            if (isHashedIdentifierKey(key)) {
                return AuditIdentifierDigest.digest(String.valueOf(number));
            }
            String normalizedKey = normalize(key);
            if (normalizedKey.contains("phone") || normalizedKey.contains("mobile")) {
                return maskPhone(String.valueOf(number));
            }
            return value;
        }
        if (value instanceof Boolean) {
            budget.consume(8);
            return value;
        }
        if (value instanceof Map<?, ?> map) {
            return sanitizeMap(map, depth, budget);
        }
        if (value instanceof Iterable<?> iterable) {
            List<Object> items = new ArrayList<>();
            int count = 0;
            for (Object item : iterable) {
                if (count++ >= MAX_DETAIL_ENTRIES || budget.exceeded()) {
                    items.add("[TRUNCATED]");
                    break;
                }
                items.add(item == null ? null : sanitizeValue(key, item, depth + 1, budget));
            }
            return items;
        }
        if (value instanceof Object[] array) {
            List<Object> items = new ArrayList<>();
            int count = 0;
            for (Object item : array) {
                if (count++ >= MAX_DETAIL_ENTRIES || budget.exceeded()) {
                    items.add("[TRUNCATED]");
                    break;
                }
                items.add(item == null ? null : sanitizeValue(key, item, depth + 1, budget));
            }
            return items;
        }
        if (isHashedIdentifierKey(key)) {
            String hashed = AuditIdentifierDigest.digest(String.valueOf(value));
            budget.consume(hashed.length());
            return hashed;
        }
        String text = truncate(String.valueOf(value), MAX_DETAIL_VALUE);
        budget.consume(text.length());
        return maskIfNeeded(key, text);
    }

    /**
     * 判断详情键是否为须摘要保留的登录态/追踪标识键（归一化后精确匹配，覆盖下划线/连字符写法）。
     *
     * @param key 详情键原文
     * @return 归一化后命中标识键清单时为 true
     */
    private boolean isHashedIdentifierKey(String key) {
        return HASHED_IDENTIFIER_EXACT.contains(normalize(key));
    }

    private String maskIfNeeded(String key, String text) {
        String normalizedKey = normalize(key);
        if (normalizedKey.contains("email")) {
            return maskEmail(text);
        }
        if (normalizedKey.contains("phone") || normalizedKey.contains("mobile")) {
            return maskPhone(text);
        }
        return text;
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
        // 去掉下划线/连字符之外的标点同样要剥离，否则 pass.word 之类键可绕过片段匹配。
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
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

    /**
     * 详情遍历预算：跨全部容器累计节点与估算字节，任一超限即停止继续下潜。
     *
     * @author kewen
     * @since 2026-12-15
     */
    private static final class TraversalBudget {

        /** 已消费节点数。 */
        private int nodes;

        /** 已消费估算字节数。 */
        private int estimatedBytes;

        /** 是否已超限。 */
        private boolean exceeded;

        /**
         * 消费一个节点及其估算字节。
         *
         * @param bytes 本节点估算字节数
         */
        private void consume(int bytes) {
            nodes++;
            estimatedBytes += Math.max(0, bytes);
            if (nodes > MAX_DETAIL_NODES || estimatedBytes > MAX_DETAIL_JSON_BYTES) {
                exceeded = true;
            }
        }

        /**
         * 是否已超限。
         *
         * @return 超限时为 true
         */
        private boolean exceeded() {
            return exceeded;
        }
    }
}

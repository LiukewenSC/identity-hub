package com.cu.identityhub.plugin.notification.serverchan;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ServerChan 通知插件从通知源实例 attributes 中解析出的配置。
 *
 * <p>SendKey 严格区分大小写，插件从其中的数字段提取 uid 并推导专属推送入口，
 * 避免管理员单独填写 uid 或域名造成 host_mismatch。解析失败只抛出契约异常，
 * 不回显 SendKey 或配置内容。</p>
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class ServerChanConfig {

    /** 配置解析器；只读取插件已知字段，忽略宿主保留的未知字段。 */
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /** SCMax SendKey：scx-&lt;uid&gt;-&lt;24 位 base62&gt;，严格区分大小写。 */
    private static final Pattern SEND_KEY_PATTERN =
            Pattern.compile("^scx-([0-9]+)-([A-Za-z0-9]{24})$");

    /** 专属入口模板；域名中的 uid 必须来自 SendKey，避免 host_mismatch。 */
    private static final String ENDPOINT_TEMPLATE = "https://%s.max.ft07.com/v1/send";

    /** 未配置超时时的默认值。 */
    private static final int DEFAULT_TIMEOUT_MILLIS = 5000;

    /** 连接与请求超时的下限，避免配置过短导致正常网络抖动也失败。 */
    private static final int MIN_TIMEOUT_MILLIS = 1000;

    /** 连接与请求超时的上限，避免外部故障长时间占用通知线程。 */
    private static final int MAX_TIMEOUT_MILLIS = 60000;

    /** SCMax SendKey，只在 Authorization 头中使用，不进入 URL 或日志。 */
    private final String sendKey;

    /** 从 SendKey 提取的纯数字用户标识，用于拼接专属推送域名。 */
    private final String uid;

    /** 实例级标签，随该实例的每条推送发送。 */
    private final List<String> tags;

    /** 连接与请求超时，单位毫秒。 */
    private final int timeoutMillis;

    private ServerChanConfig(String sendKey, String uid, List<String> tags, int timeoutMillis) {
        this.sendKey = sendKey;
        this.uid = uid;
        this.tags = tags;
        this.timeoutMillis = timeoutMillis;
    }

    /**
     * 解析并校验 ServerChan 实例配置。
     *
     * @param json 实例 attributes 中的 JSON 配置
     * @return 校验后的不可变配置
     * @throws NotificationPluginException 配置缺失、SendKey 格式非法或超时越界时抛出
     */
    public static ServerChanConfig fromJson(String json) {
        try {
            JsonNode node = OBJECT_MAPPER.readTree(json);
            if (node == null || !node.isObject()) {
                throw invalidConfig();
            }

            String sendKey = requiredText(node, "sendKey");
            Matcher matcher = SEND_KEY_PATTERN.matcher(sendKey);
            if (!matcher.matches()) {
                throw invalidConfig();
            }

            List<String> tags = optionalStringList(node, "tags");
            int timeoutMillis = optionalInt(node, "timeoutMillis",
                    DEFAULT_TIMEOUT_MILLIS, MIN_TIMEOUT_MILLIS, MAX_TIMEOUT_MILLIS);
            return new ServerChanConfig(sendKey, matcher.group(1), tags, timeoutMillis);
        } catch (NotificationPluginException e) {
            throw e;
        } catch (Exception e) {
            throw invalidConfig();
        }
    }

    /**
     * 专属推送入口，由 SendKey 中的 uid 推导。
     *
     * @return SCMax 新版推送接口地址
     */
    public URI endpoint() {
        return URI.create(ENDPOINT_TEMPLATE.formatted(uid));
    }

    public String getSendKey() {
        return sendKey;
    }

    public String getUid() {
        return uid;
    }

    public List<String> getTags() {
        return tags;
    }

    public int getTimeoutMillis() {
        return timeoutMillis;
    }

    /** 只接受非空 JSON 字符串；统一 trim 后再校验格式，避免粘贴带入首尾空白。 */
    private static String requiredText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isString() || value.asString().isBlank()) {
            throw invalidConfig();
        }
        return value.asString().trim();
    }

    /** tags 允许省略；一旦提供，每个元素必须是去空白后非空的字符串。 */
    private static List<String> optionalStringList(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return List.of();
        }
        if (!value.isArray()) {
            throw invalidConfig();
        }
        List<String> items = new ArrayList<>();
        for (JsonNode item : value) {
            if (!item.isString() || item.asString().isBlank()) {
                throw invalidConfig();
            }
            items.add(item.asString().trim());
        }
        return List.copyOf(items);
    }

    /** 可选数字字段必须落在业务区间内；越界或类型不符都按配置错误处理。 */
    private static int optionalInt(JsonNode node, String field, int defaultValue, int min, int max) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return defaultValue;
        }
        if (!value.isNumber()) {
            throw invalidConfig();
        }
        int parsed = value.asInt();
        if (parsed < min || parsed > max) {
            throw invalidConfig();
        }
        return parsed;
    }

    private static NotificationPluginException invalidConfig() {
        return NotificationPluginException.invalidConfig(NotificationPluginErrors.INVALID_CONFIG);
    }
}

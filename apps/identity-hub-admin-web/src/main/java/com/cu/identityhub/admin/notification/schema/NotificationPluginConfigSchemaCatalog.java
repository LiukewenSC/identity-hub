package com.cu.identityhub.admin.notification.schema;

import com.cu.identityhub.plugin.notification.core.NotificationPlugin;
import com.cu.identityhub.plugin.notification.core.NotificationPluginRegistry;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchema;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchemaDescriptor;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchemaParser;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchemaStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 启动时加载并校验所有已注册通知插件的配置 schema，缓存加载结果供管理面查询。
 * schema 缺失或非法只标记状态，不阻断应用启动和通知发送。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Component
public class NotificationPluginConfigSchemaCatalog {

    private static final Logger log = LoggerFactory.getLogger(NotificationPluginConfigSchemaCatalog.class);

    private final Map<String, PluginConfigSchemaDescriptor> descriptors;

    /**
     * 启动时一次性加载所有已注册通知插件的 schema。
     *
     * @param pluginRegistry 通知插件注册表
     * @param objectMapper   JSON 处理器
     */
    public NotificationPluginConfigSchemaCatalog(NotificationPluginRegistry pluginRegistry,
                                                 ObjectMapper objectMapper) {
        Map<String, PluginConfigSchemaDescriptor> loaded = new LinkedHashMap<>();
        for (NotificationPlugin plugin : pluginRegistry.getAllPlugins()) {
            loaded.put(plugin.notificationPluginId(), load(plugin, objectMapper));
        }
        this.descriptors = Map.copyOf(loaded);
    }

    /**
     * 按插件标识取 schema 加载结果；插件未注册时返回 MISSING。
     *
     * @param notificationPluginId 插件标识
     * @return schema 加载结果
     */
    public PluginConfigSchemaDescriptor find(String notificationPluginId) {
        return descriptors.getOrDefault(notificationPluginId,
                new PluginConfigSchemaDescriptor(PluginConfigSchemaStatus.MISSING, null, "plugin not loaded"));
    }

    public Map<String, PluginConfigSchemaDescriptor> all() {
        return descriptors;
    }

    /** 使用插件自己的 ClassLoader 读取资源，确保可执行 JAR 内的嵌套资源也能找到。 */
    private PluginConfigSchemaDescriptor load(NotificationPlugin plugin, ObjectMapper objectMapper) {
        String location = plugin.configSchemaLocation();
        if (location == null || location.isBlank()) {
            log.warn("Notification plugin {} does not declare a config schema location",
                    plugin.notificationPluginId());
            return new PluginConfigSchemaDescriptor(PluginConfigSchemaStatus.MISSING, null,
                    "schema location is blank");
        }

        ClassPathResource resource = new ClassPathResource(location, plugin.getClass().getClassLoader());
        if (!resource.exists()) {
            log.warn("Config schema resource not found for notification plugin {}: {}",
                    plugin.notificationPluginId(), location);
            return new PluginConfigSchemaDescriptor(PluginConfigSchemaStatus.MISSING, null,
                    "schema resource not found: " + location);
        }

        try (InputStream inputStream = resource.getInputStream()) {
            JsonNode root = objectMapper.readTree(inputStream);
            PluginConfigSchema schema = PluginConfigSchemaParser.parse(root, plugin.notificationPluginId());
            return new PluginConfigSchemaDescriptor(PluginConfigSchemaStatus.OK, schema, null);
        } catch (Exception e) {
            log.warn("Invalid config schema for notification plugin {}: {}",
                    plugin.notificationPluginId(), e.getMessage());
            return new PluginConfigSchemaDescriptor(PluginConfigSchemaStatus.INVALID, null, e.getMessage());
        }
    }
}

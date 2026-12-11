package com.cu.identityhub.admin.authentication.schema;

import com.cu.identityhub.plugin.authentication.core.AuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.PluginRegistry;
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
 * 启动时加载并校验所有已注册插件的配置 schema，缓存加载结果供管理面查询。
 * schema 缺失或非法只标记状态，不阻断应用启动和公开登录。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Component
public class PluginConfigSchemaCatalog {

    private static final Logger log = LoggerFactory.getLogger(PluginConfigSchemaCatalog.class);

    private final Map<String, PluginConfigSchemaDescriptor> descriptors;

    /**
     * 启动时一次性加载所有已注册插件的 schema。
     * 某个插件 schema 缺失或非法只记录状态与告警，不影响其他插件、应用启动和公开登录。
     */
    public PluginConfigSchemaCatalog(PluginRegistry pluginRegistry, ObjectMapper objectMapper) {
        Map<String, PluginConfigSchemaDescriptor> loaded = new LinkedHashMap<>();
        for (AuthenticationPlugin plugin : pluginRegistry.getAllPlugins()) {
            loaded.put(plugin.authenticationPluginId(), load(plugin, objectMapper));
        }
        this.descriptors = Map.copyOf(loaded);
    }

    /** 按插件标识取 schema 加载结果；插件未注册时返回 MISSING。 */
    public PluginConfigSchemaDescriptor find(String authenticationPluginId) {
        return descriptors.getOrDefault(authenticationPluginId,
                new PluginConfigSchemaDescriptor(PluginConfigSchemaStatus.MISSING, null, "plugin not loaded"));
    }

    public Map<String, PluginConfigSchemaDescriptor> all() {
        return descriptors;
    }

    /**
     * 使用插件自己的 ClassLoader 读取资源，确保 Spring Boot 可执行 JAR 内的嵌套资源也能找到。
     * 不使用 classpath*: 扫描，避免 fat JAR 下资源枚举不稳定。
     */
    private PluginConfigSchemaDescriptor load(AuthenticationPlugin plugin, ObjectMapper objectMapper) {
        String location = plugin.configSchemaLocation();
        if (location == null || location.isBlank()) {
            log.warn("Authentication plugin {} does not declare a config schema location",
                    plugin.authenticationPluginId());
            return new PluginConfigSchemaDescriptor(PluginConfigSchemaStatus.MISSING, null,
                    "schema location is blank");
        }

        ClassPathResource resource = new ClassPathResource(location, plugin.getClass().getClassLoader());
        if (!resource.exists()) {
            log.warn("Config schema resource not found for plugin {}: {}",
                    plugin.authenticationPluginId(), location);
            return new PluginConfigSchemaDescriptor(PluginConfigSchemaStatus.MISSING, null,
                    "schema resource not found: " + location);
        }

        try (InputStream inputStream = resource.getInputStream()) {
            JsonNode root = objectMapper.readTree(inputStream);
            PluginConfigSchema schema = PluginConfigSchemaParser.parse(root, plugin.authenticationPluginId());
            return new PluginConfigSchemaDescriptor(PluginConfigSchemaStatus.OK, schema, null);
        } catch (Exception e) {
            log.warn("Invalid config schema for plugin {}: {}", plugin.authenticationPluginId(), e.getMessage());
            return new PluginConfigSchemaDescriptor(PluginConfigSchemaStatus.INVALID, null, e.getMessage());
        }
    }
}

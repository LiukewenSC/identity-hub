package com.cu.sso.server.application.state;

import com.cu.sso.application.core.host.ApplicationPluginStateStore;
import com.cu.sso.server.application.repository.PluginStateRepository;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 应用插件持久状态存储的宿主实现：校验键长度后委托给插件状态仓储，
 * 状态值对宿主保持不透明。
 *
 * @author kewen
 * @since 2026-12-09
 */
@Component
public class MybatisApplicationPluginStateStore implements ApplicationPluginStateStore {

    /** plugin_id 列长度。 */
    private static final int PLUGIN_ID_MAX_LENGTH = 64;

    /** state_scope 列长度。 */
    private static final int SCOPE_MAX_LENGTH = 64;

    /** state_key 列长度。 */
    private static final int STATE_KEY_MAX_LENGTH = 128;

    /** 插件状态仓储。 */
    private final PluginStateRepository repository;

    public MybatisApplicationPluginStateStore(PluginStateRepository repository) {
        this.repository = repository;
    }

    /** 读取状态值；键不合法时直接拒绝，避免数据库截断或空键查询。 */
    @Override
    public Optional<String> get(String pluginId, String scope, String stateKey) {
        validateKey(pluginId, scope, stateKey);
        return repository.findValue(pluginId, scope, stateKey);
    }

    /** 写入或替换状态值；状态值允许空字符串，但不允许 null。 */
    @Override
    public void put(String pluginId, String scope, String stateKey, String value) {
        validateKey(pluginId, scope, stateKey);
        requireValue(value);
        repository.upsert(pluginId, scope, stateKey, value);
    }

    /** 仅当状态键不存在时写入；状态值允许空字符串，但不允许 null。 */
    @Override
    public boolean putIfAbsent(String pluginId, String scope, String stateKey, String value) {
        validateKey(pluginId, scope, stateKey);
        requireValue(value);
        return repository.insertIfAbsent(pluginId, scope, stateKey, value);
    }

    private void validateKey(String pluginId, String scope, String stateKey) {
        requireText("pluginId", pluginId, PLUGIN_ID_MAX_LENGTH);
        requireText("scope", scope, SCOPE_MAX_LENGTH);
        requireText("stateKey", stateKey, STATE_KEY_MAX_LENGTH);
    }

    private String requireText(String field, String value, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + ": REQUIRED");
        }
        if (value.length() > maxLength) {
            throw new IllegalArgumentException(field + ": TOO_LONG");
        }
        return value;
    }

    private void requireValue(String value) {
        if (value == null) {
            throw new IllegalArgumentException("value: REQUIRED");
        }
    }
}

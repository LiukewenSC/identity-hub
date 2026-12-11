package com.cu.identityhub.host.application.internal.state;

import com.cu.identityhub.plugin.application.core.host.ApplicationPluginStateService;
import com.cu.identityhub.host.application.internal.repository.PluginStateRepository;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 应用插件持久状态服务的宿主实现：校验键长度后委托给插件状态仓储，
 * 状态值对宿主保持不透明。
 *
 * @author kewen
 * @since 2026-12-09
 */
@Component
public class MybatisApplicationPluginStateService implements ApplicationPluginStateService {

    /** plugin_id 列长度。 */
    private static final int PLUGIN_ID_MAX_LENGTH = 64;

    /** state_scope 列长度。 */
    private static final int SCOPE_MAX_LENGTH = 64;

    /** state_key 列长度。 */
    private static final int STATE_KEY_MAX_LENGTH = 128;

    /** 插件状态仓储。 */
    private final PluginStateRepository repository;

    public MybatisApplicationPluginStateService(PluginStateRepository repository) {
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

    /** 仅当当前值等于期望值时替换，供多实例并发更新使用。 */
    @Override
    public boolean compareAndSet(String pluginId, String scope, String stateKey,
                                 String expectedValue, String newValue) {
        validateKey(pluginId, scope, stateKey);
        requireValue(expectedValue);
        requireValue(newValue);
        // 用 state_value 本身做乐观锁：调用方基于读到的值构造新值，防止覆盖其他实例已经提交的 key set。
        return repository.compareAndSet(pluginId, scope, stateKey, expectedValue, newValue);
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

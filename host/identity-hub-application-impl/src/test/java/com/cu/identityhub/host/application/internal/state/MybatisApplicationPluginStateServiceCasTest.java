package com.cu.identityhub.host.application.internal.state;

import com.cu.identityhub.host.application.internal.repository.PluginStateRepository;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证插件状态存储的 CAS 语义：成功替换、期望值过期不覆盖、缺失键与参数校验。
 *
 * @author kewen
 * @since 2026-12-10
 */
class MybatisApplicationPluginStateServiceCasTest {

    @Test
    void compareAndSetReplacesOnlyExpectedValue() {
        InMemoryPluginStateRepository repository = new InMemoryPluginStateRepository();
        MybatisApplicationPluginStateService store = new MybatisApplicationPluginStateService(repository);
        store.put("oidc", "global", "key", "first");

        assertThat(store.compareAndSet("oidc", "global", "key", "first", "second")).isTrue();
        assertThat(store.get("oidc", "global", "key")).contains("second");

        assertThat(store.compareAndSet("oidc", "global", "key", "first", "third")).isFalse();
        assertThat(store.get("oidc", "global", "key")).contains("second");
    }

    @Test
    void compareAndSetMissingKeyReturnsFalse() {
        MybatisApplicationPluginStateService store = new MybatisApplicationPluginStateService(
                new InMemoryPluginStateRepository());

        assertThat(store.compareAndSet("oidc", "global", "missing", "first", "second")).isFalse();
        assertThat(store.get("oidc", "global", "missing")).isEmpty();
    }

    @Test
    void compareAndSetRejectsNullValues() {
        MybatisApplicationPluginStateService store = new MybatisApplicationPluginStateService(
                new InMemoryPluginStateRepository());

        assertThatThrownBy(() -> store.compareAndSet("oidc", "global", "key", null, "second"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("value: REQUIRED");
        assertThatThrownBy(() -> store.compareAndSet("oidc", "global", "key", "first", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("value: REQUIRED");
    }

    private static final class InMemoryPluginStateRepository implements PluginStateRepository {

        private final Map<String, String> values = new ConcurrentHashMap<>();

        @Override
        public Optional<String> findValue(String pluginId, String scope, String stateKey) {
            return Optional.ofNullable(values.get(key(pluginId, scope, stateKey)));
        }

        @Override
        public void upsert(String pluginId, String scope, String stateKey, String value) {
            values.put(key(pluginId, scope, stateKey), value);
        }

        @Override
        public boolean insertIfAbsent(String pluginId, String scope, String stateKey, String value) {
            return values.putIfAbsent(key(pluginId, scope, stateKey), value) == null;
        }

        @Override
        public boolean compareAndSet(String pluginId, String scope, String stateKey,
                                     String expectedValue, String newValue) {
            return values.replace(key(pluginId, scope, stateKey), expectedValue, newValue);
        }

        private String key(String pluginId, String scope, String stateKey) {
            return pluginId + '\u0000' + scope + '\u0000' + stateKey;
        }
    }
}

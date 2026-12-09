package com.cu.sso.server.application.state;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.cu.sso.core.id.SnowflakeIdGenerator;
import com.cu.sso.server.application.repository.MybatisPluginStateRepository;
import com.cu.sso.server.application.repository.mybatis.mapper.PluginStateMapper;
import com.cu.sso.server.support.MybatisTestSupport;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证插件持久状态的读取、替换、首次写入竞争和隔离边界。
 *
 * @author kewen
 * @since 2026-12-09
 */
class MybatisApplicationPluginStateStoreTest {

    private static final SnowflakeIdGenerator ID_GENERATOR = new SnowflakeIdGenerator(1, 1);

    @Test
    void readsMissingValueAsEmpty() {
        MybatisApplicationPluginStateStore store = store();

        assertThat(store.get("saml", "global", "saml-idp-signing")).isEmpty();
    }

    @Test
    void writesReadsAndReplacesOpaqueValue() {
        MybatisApplicationPluginStateStore store = store();
        String value = "{\"privateKey\":\"secret\",\"certificate\":\"cert\"}";

        store.put("saml", "global", "saml-idp-signing", value);

        assertThat(store.get("saml", "global", "saml-idp-signing")).contains(value);

        store.put("saml", "global", "saml-idp-signing", "replaced");

        assertThat(store.get("saml", "global", "saml-idp-signing")).contains("replaced");
    }

    @Test
    void putIfAbsentKeepsFirstValue() {
        MybatisApplicationPluginStateStore store = store();

        assertThat(store.putIfAbsent("saml", "global", "saml-idp-signing", "first")).isTrue();
        assertThat(store.putIfAbsent("saml", "global", "saml-idp-signing", "second")).isFalse();

        assertThat(store.get("saml", "global", "saml-idp-signing")).contains("first");
    }

    @Test
    void isolatesValuesByPluginAndScope() {
        MybatisApplicationPluginStateStore store = store();

        store.put("saml", "global", "shared-key", "saml-global");
        store.put("oidc", "global", "shared-key", "oidc-global");
        store.put("saml", "tenant:10001", "shared-key", "saml-tenant");

        assertThat(store.get("saml", "global", "shared-key")).contains("saml-global");
        assertThat(store.get("oidc", "global", "shared-key")).contains("oidc-global");
        assertThat(store.get("saml", "tenant:10001", "shared-key")).contains("saml-tenant");
        assertThat(store.get("saml", "tenant:10001", "missing")).isEmpty();
    }

    @Test
    void rejectsBlankKeyAndNullValue() {
        MybatisApplicationPluginStateStore store = store();

        assertThatThrownBy(() -> store.get("", "global", "key"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("pluginId: REQUIRED");
        assertThatThrownBy(() -> store.put("saml", "global", "key", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("value: REQUIRED");
    }

    private MybatisApplicationPluginStateStore store() {
        MybatisTestSupport.Context context = MybatisTestSupport.mysql(PluginStateMapper.class);
        IdentifierGenerator generator = entity -> ID_GENERATOR.nextId();
        return new MybatisApplicationPluginStateStore(
                new MybatisPluginStateRepository(context.mapper(PluginStateMapper.class), generator));
    }
}

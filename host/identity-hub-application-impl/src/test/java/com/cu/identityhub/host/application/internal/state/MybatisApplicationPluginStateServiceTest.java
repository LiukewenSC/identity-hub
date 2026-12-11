package com.cu.identityhub.host.application.internal.state;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.host.application.internal.repository.MybatisPluginStateRepository;
import com.cu.identityhub.host.application.internal.repository.mybatis.mapper.PluginStateMapper;
import com.cu.identityhub.test.support.MybatisTestSupport;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证插件持久状态的读取、替换、首次写入竞争和隔离边界。
 *
 * @author kewen
 * @since 2026-12-09
 */
class MybatisApplicationPluginStateServiceTest {

    private static final SnowflakeIdGenerator ID_GENERATOR = new SnowflakeIdGenerator(1, 1);

    @Test
    void readsMissingValueAsEmpty() {
        MybatisApplicationPluginStateService store = store();

        assertThat(store.get("saml", "global", "saml-idp-signing")).isEmpty();
    }

    @Test
    void writesReadsAndReplacesOpaqueValue() {
        MybatisApplicationPluginStateService store = store();
        String value = "{\"privateKey\":\"secret\",\"certificate\":\"cert\"}";

        store.put("saml", "global", "saml-idp-signing", value);

        assertThat(store.get("saml", "global", "saml-idp-signing")).contains(value);

        store.put("saml", "global", "saml-idp-signing", "replaced");

        assertThat(store.get("saml", "global", "saml-idp-signing")).contains("replaced");
    }

    @Test
    void putIfAbsentKeepsFirstValue() {
        MybatisApplicationPluginStateService store = store();

        assertThat(store.putIfAbsent("saml", "global", "saml-idp-signing", "first")).isTrue();
        assertThat(store.putIfAbsent("saml", "global", "saml-idp-signing", "second")).isFalse();

        assertThat(store.get("saml", "global", "saml-idp-signing")).contains("first");
    }

    @Test
    void compareAndSetReplacesOnlyExpectedValue() {
        MybatisApplicationPluginStateService store = store();
        store.put("saml", "global", "saml-idp-signing", "first");

        assertThat(store.compareAndSet("saml", "global", "saml-idp-signing", "first", "second")).isTrue();
        assertThat(store.get("saml", "global", "saml-idp-signing")).contains("second");

        assertThat(store.compareAndSet("saml", "global", "saml-idp-signing", "first", "third")).isFalse();
        assertThat(store.get("saml", "global", "saml-idp-signing")).contains("second");
        assertThat(store.compareAndSet("saml", "global", "missing", "first", "third")).isFalse();
    }

    @Test
    void isolatesValuesByPluginAndScope() {
        MybatisApplicationPluginStateService store = store();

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
        MybatisApplicationPluginStateService store = store();

        assertThatThrownBy(() -> store.get("", "global", "key"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("pluginId: REQUIRED");
        assertThatThrownBy(() -> store.put("saml", "global", "key", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("value: REQUIRED");
    }

    private MybatisApplicationPluginStateService store() {
        MybatisTestSupport.Context context = MybatisTestSupport.mysql(PluginStateMapper.class);
        IdentifierGenerator generator = entity -> ID_GENERATOR.nextId();
        return new MybatisApplicationPluginStateService(
                new MybatisPluginStateRepository(context.mapper(PluginStateMapper.class), generator));
    }
}

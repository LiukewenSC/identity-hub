package com.cu.identityhub.kernel;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.KeyValue;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.kernel.login.domain.LoginState;
import com.cu.identityhub.kernel.login.domain.LoginStateContext;
import com.cu.identityhub.kernel.login.store.LoginStateStore;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 测试辅助：从缓存 Store 加载登录态与 revision，并提供自建应用夹具（演示种子已删除后登录集成测试不再依赖默认应用）。
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class TestLoginStates {

    /** 夹具应用业务标识。 */
    public static final String FIXTURE_APPLICATION_ID = "demo-app";

    /** 夹具应用插件私有配置 JSON。 */
    private static final String FIXTURE_ATTRIBUTES =
            "{\"clientSecret\":\"demo_secret\",\"redirectUris\":[\"/sp/callback\"],\"scopes\":[\"openid\"]}";

    private TestLoginStates() {
    }

    public static LoginState state(LoginStateStore store, String loginStateId) {
        return store.findById(loginStateId).orElseThrow().value();
    }

    public static LoginStateContext context(LoginStateStore store, String loginStateId) {
        CacheEntry<LoginState> entry = store.findById(loginStateId).orElseThrow();
        return new LoginStateContext(entry.value(), entry.revision());
    }

    /** 自建夹具应用视图（OAuth2 demo 应用形态）。 */
    public static ApplicationPluginInstanceView fixtureApplication() {
        return new ApplicationPluginInstanceView(
                FIXTURE_APPLICATION_ID, "demo_app", "oauth2", "Demo SP Application", FIXTURE_ATTRIBUTES);
    }

    /** 与夹具应用匹配的已解析授权请求。 */
    public static ParsedAuthorizationRequest fixtureAuthorizeRequest() {
        return new ParsedAuthorizationRequest("/sp/callback", "GET", List.of(
                new KeyValue("client_id", "demo_app"),
                new KeyValue("redirect_uri", "/sp/callback"),
                new KeyValue("response_type", "code"),
                new KeyValue("state", "fixture-state"),
                new KeyValue("scope", "openid")));
    }

    /** 向测试 schema 插入夹具应用行（幂等），供 fetch_result 按应用插件签发凭据时回查。 */
    public static void insertFixtureApplication(JdbcClient jdbcClient) {
        jdbcClient.sql("""
                        INSERT IGNORE INTO application_plugin_instance
                          (id, application_plugin_instance_id, application_plugin_id,
                           application_plugin_instance_key, name, enabled,
                           application_plugin_attributes, create_time, update_time)
                        VALUES (99001, :instanceId, 'oauth2', 'demo_app', 'Demo SP Application', 1,
                                :attributes, 1700000000000, 1700000000000)
                        """)
                .param("instanceId", FIXTURE_APPLICATION_ID)
                .param("attributes", FIXTURE_ATTRIBUTES)
                .update();
        // 准入失败关闭：夹具登录用户为种子管理员（E0001），须显式授权否则 fetch_result 被拒。
        jdbcClient.sql("""
                        INSERT IGNORE INTO application_access_grant
                          (id, application_plugin_instance_id, subject, create_time, update_time)
                        VALUES (99002, :instanceId, 'USER:E0001', 1700000000000, 1700000000000)
                        """)
                .param("instanceId", FIXTURE_APPLICATION_ID)
                .update();
    }
}

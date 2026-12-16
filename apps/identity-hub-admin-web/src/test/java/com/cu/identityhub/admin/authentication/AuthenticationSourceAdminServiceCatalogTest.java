package com.cu.identityhub.admin.authentication;

import com.cu.identityhub.admin.authentication.dto.PluginCatalogItemResp;
import com.cu.identityhub.admin.authentication.schema.PluginConfigSchemaCatalog;
import com.cu.identityhub.admin.pluginconfig.PluginConfigAttributesCodec;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchemaDescriptor;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchemaStatus;
import com.cu.identityhub.host.authentication.AuthenticationSourceManagementService;
import com.cu.identityhub.plugin.authentication.core.AuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.PluginRegistry;
import com.cu.identityhub.plugin.authentication.core.model.AuthType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证插件目录如实暴露插件自身声明的两步支持能力，管理面不解释也不改写该声明。
 *
 * @author kewen
 * @since 2026-12-12
 */
class AuthenticationSourceAdminServiceCatalogTest {

    @Test
    void catalogExposesSecondStepSupportDeclaration() {
        AuthenticationPlugin smsPlugin = plugin("system_plugin_sms_code", "SMS Login", true);
        AuthenticationPlugin passwordPlugin = plugin("system_plugin_password", "Password", false);
        PluginRegistry pluginRegistry = mock(PluginRegistry.class);
        when(pluginRegistry.getAllPlugins()).thenReturn(List.of(smsPlugin, passwordPlugin));
        PluginConfigSchemaCatalog schemaCatalog = mock(PluginConfigSchemaCatalog.class);
        when(schemaCatalog.find(anyString())).thenReturn(
                new PluginConfigSchemaDescriptor(PluginConfigSchemaStatus.MISSING, null, "missing"));

        AuthenticationSourceAdminService service = new AuthenticationSourceAdminService(
                mock(AuthenticationSourceManagementService.class),
                pluginRegistry,
                schemaCatalog,
                mock(PluginConfigAttributesCodec.class),
                mock(com.cu.identityhub.host.file.FileStorageService.class));

        Map<String, PluginCatalogItemResp> byPluginId = service.listPlugins().stream()
                .collect(java.util.stream.Collectors.toMap(PluginCatalogItemResp::authenticationPluginId, item -> item));

        assertThat(byPluginId.get("system_plugin_sms_code").supportSecondAuth()).isTrue();
        assertThat(byPluginId.get("system_plugin_password").supportSecondAuth()).isFalse();
        assertThat(byPluginId.values()).allSatisfy(item -> assertThat(item.supportFirstAuth()).isTrue());
    }

    private AuthenticationPlugin plugin(String pluginId, String displayName, boolean supportSecond) {
        AuthenticationPlugin plugin = mock(AuthenticationPlugin.class);
        when(plugin.authenticationPluginId()).thenReturn(pluginId);
        when(plugin.displayName()).thenReturn(displayName);
        when(plugin.authType()).thenReturn(AuthType.INLINE);
        when(plugin.supportFirstAuth()).thenReturn(true);
        when(plugin.supportSecondAuth()).thenReturn(supportSecond);
        return plugin;
    }
}

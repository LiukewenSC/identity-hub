package com.cu.identityhub.admin.application;

import com.cu.identityhub.admin.application.dto.CreateApplicationPluginInstanceReq;
import com.cu.identityhub.admin.application.dto.ApplicationPluginInstanceDetailResp;
import com.cu.identityhub.admin.application.schema.ApplicationPluginConfigSchemaCatalog;
import com.cu.identityhub.admin.pluginconfig.PluginConfigAttributesCodec;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchema;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchemaDescriptor;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchemaStatus;
import com.cu.identityhub.host.application.ApplicationInstanceManagementService;
import com.cu.identityhub.host.application.CreateApplicationInstanceCommand;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证管理面创建应用实例时第二步开关的缺省与显式传值映射：
 * 漏传必须按不要求处理，避免存量调用方把应用误设为要求第二步而锁死登录。
 *
 * @author kewen
 * @since 2026-12-12
 */
class ApplicationPluginInstanceAdminServiceSecondAuthTest {

    /** 应用域管理服务替身。 */
    private final ApplicationInstanceManagementService managementService = mock(ApplicationInstanceManagementService.class);
    /** 被测管理服务。 */
    private ApplicationPluginInstanceAdminService service;

    @BeforeEach
    void setUp() {
        ApplicationPluginRegistry pluginRegistry = mock(ApplicationPluginRegistry.class);
        ApplicationPlugin plugin = mock(ApplicationPlugin.class);
        when(plugin.applicationPluginId()).thenReturn("oidc");
        when(plugin.displayName()).thenReturn("OIDC");
        when(pluginRegistry.findByApplicationPluginId("oidc")).thenReturn(Optional.of(plugin));

        PluginConfigSchema schema = mock(PluginConfigSchema.class);
        ApplicationPluginConfigSchemaCatalog schemaCatalog = mock(ApplicationPluginConfigSchemaCatalog.class);
        when(schemaCatalog.find(anyString())).thenReturn(
                new PluginConfigSchemaDescriptor(PluginConfigSchemaStatus.OK, schema, null));

        PluginConfigAttributesCodec configCodec = mock(PluginConfigAttributesCodec.class);
        ObjectNode attributes = JsonNodeFactory.instance.objectNode();
        when(configCodec.buildForCreate(any(), any(), any())).thenReturn(attributes);
        when(configCodec.serialize(any())).thenReturn("{}");
        when(configCodec.visibleValues(any(), anyString())).thenReturn(Map.of());
        when(configCodec.secretStates(any(), anyString())).thenReturn(Map.of());

        when(managementService.create(any())).thenAnswer(invocation -> {
            CreateApplicationInstanceCommand command = invocation.getArgument(0);
            ApplicationPluginInstanceBo bo = new ApplicationPluginInstanceBo();
            bo.setApplicationPluginInstanceId(command.applicationPluginInstanceId());
            bo.setApplicationPluginId(command.applicationPluginId());
            bo.setApplicationPluginInstanceKey(command.applicationPluginInstanceKey());
            bo.setName(command.name());
            bo.setEnabled(command.enabled());
            bo.setRequireSecondAuth(command.requireSecondAuth());
            bo.setApplicationPluginAttributes(command.applicationPluginAttributes());
            return bo;
        });

        service = new ApplicationPluginInstanceAdminService(
                managementService, pluginRegistry, schemaCatalog, configCodec,
                mock(com.cu.identityhub.host.file.FileStorageService.class));
    }

    @Test
    void createWithoutRequireSecondAuthDefaultsToOff() {
        ApplicationPluginInstanceDetailResp detail = service.create(request(null));

        ArgumentCaptor<CreateApplicationInstanceCommand> captor = ArgumentCaptor.forClass(CreateApplicationInstanceCommand.class);
        verify(managementService).create(captor.capture());
        assertThat(captor.getValue().requireSecondAuth()).isFalse();
        assertThat(detail.requireSecondAuth()).isFalse();
    }

    @Test
    void createWithRequireSecondAuthOnPersistsAndEchoes() {
        ApplicationPluginInstanceDetailResp detail = service.create(request(Boolean.TRUE));

        ArgumentCaptor<CreateApplicationInstanceCommand> captor = ArgumentCaptor.forClass(CreateApplicationInstanceCommand.class);
        verify(managementService).create(captor.capture());
        assertThat(captor.getValue().requireSecondAuth()).isTrue();
        assertThat(detail.requireSecondAuth()).isTrue();
    }

    private CreateApplicationPluginInstanceReq request(Boolean requireSecondAuth) {
        return new CreateApplicationPluginInstanceReq(
                "corp-app", "oidc", "client_a", "Corp", true, requireSecondAuth, null, null, Map.of());
    }
}

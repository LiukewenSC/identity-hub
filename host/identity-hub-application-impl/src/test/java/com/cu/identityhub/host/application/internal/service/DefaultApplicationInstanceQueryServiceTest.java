package com.cu.identityhub.host.application.internal.service;

import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.internal.repository.ApplicationPluginInstanceRepository;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 应用实例公开查询服务单测：只返回启用实例由查询服务保证。
 *
 * @author kewen
 * @since 2026-12-11
 */
class DefaultApplicationInstanceQueryServiceTest {

    @Test
    void listEnabledFiltersDisabledInstances() {
        ApplicationPluginInstanceRepository repository = mock(ApplicationPluginInstanceRepository.class);
        ApplicationPluginInstanceBo enabled = instance("corp-app", true);
        ApplicationPluginInstanceBo disabled = instance("retired-app", false);
        when(repository.findAllIncludingDisabled()).thenReturn(List.of(enabled, disabled));

        DefaultApplicationInstanceQueryService service = new DefaultApplicationInstanceQueryService(repository);

        assertThat(service.listEnabled()).containsExactly(enabled);
    }

    private ApplicationPluginInstanceBo instance(String instanceId, boolean enabled) {
        ApplicationPluginInstanceBo bo = new ApplicationPluginInstanceBo();
        bo.setApplicationPluginInstanceId(instanceId);
        bo.setApplicationPluginId("oauth2");
        bo.setApplicationPluginInstanceKey(instanceId);
        bo.setName(instanceId);
        bo.setEnabled(enabled);
        bo.setApplicationPluginAttributes("{}");
        return bo;
    }
}

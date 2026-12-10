package com.cu.sso.notification.runtime.service;

import com.cu.sso.notification.core.model.NotificationPluginInstanceView;
import com.cu.sso.notification.runtime.domain.NotificationPluginInstance;
import com.cu.sso.notification.runtime.repository.NotificationPluginInstanceRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * 验证启用实例解析器只返回启用实例并正确映射为插件侧视图。
 *
 * @author kewen
 * @since 2026-12-10
 */
class NotificationInstanceResolverTest {

    private final NotificationPluginInstanceRepository repository =
            Mockito.mock(NotificationPluginInstanceRepository.class);

    private final DefaultNotificationInstanceResolver resolver =
            new DefaultNotificationInstanceResolver(repository);

    @Test
    void mapsEnabledInstanceToView() {
        when(repository.findEnabledByPluginId("system_notify_email"))
                .thenReturn(Optional.of(instance("email-primary", "system_notify_email")));

        NotificationPluginInstanceView view = resolver.findEnabled("system_notify_email").orElseThrow();

        assertThat(view.getNotificationPluginInstanceId()).isEqualTo("email-primary");
        assertThat(view.getNotificationPluginId()).isEqualTo("system_notify_email");
        assertThat(view.getName()).isEqualTo("Email Primary");
        assertThat(view.getAttributes()).contains("smtpHost");
    }

    @Test
    void returnsEmptyWhenNoEnabledInstance() {
        when(repository.findEnabledByPluginId("missing")).thenReturn(Optional.empty());

        assertThat(resolver.findEnabled("missing")).isEmpty();
    }

    private NotificationPluginInstance instance(String instanceId, String pluginId) {
        NotificationPluginInstance instance = new NotificationPluginInstance();
        instance.setNotificationPluginInstanceId(instanceId);
        instance.setNotificationPluginId(pluginId);
        instance.setName("Email Primary");
        instance.setEnabled(true);
        instance.setNotificationPluginAttributes("{\"smtpHost\":\"smtp.example.com\"}");
        return instance;
    }
}

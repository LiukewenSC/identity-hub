package com.cu.identityhub.host.notification.internal.service;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.notification.CreateNotificationInstanceCommand;
import com.cu.identityhub.host.notification.internal.repository.NotificationPluginInstanceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

/**
 * 通知源实例创建的唯一键映射：先查后插竞态下冲突映射既有已存在业务错误，不再泄漏为 500。
 *
 * @author kewen
 * @since 2026-12-16
 */
class DefaultNotificationInstanceManagementServiceTest {

    private final NotificationPluginInstanceRepository repository =
            mock(NotificationPluginInstanceRepository.class);
    private final DefaultNotificationInstanceManagementService service =
            new DefaultNotificationInstanceManagementService(repository);

    @Test
    void createDuplicateKeyOnInsertMapsToAlreadyExists() {
        doThrow(new DuplicateKeyException("duplicate")).when(repository).insert(any());

        assertThatThrownBy(() -> service.create(new CreateNotificationInstanceCommand(
                "email-primary", "system_notify_email", "Email", "{}")))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> {
                    assertThat(((BusinessException) error).getCode())
                            .isEqualTo("NOTIFICATION_SOURCE_ALREADY_EXISTS");
                    assertThat(error.getMessage()).contains("notificationPluginInstanceId: ALREADY_EXISTS");
                });
    }
}

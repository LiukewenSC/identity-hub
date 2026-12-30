package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.host.userdirectory.CreateDepartmentCommand;
import com.cu.identityhub.host.userdirectory.DepartmentDetail;
import com.cu.identityhub.host.userdirectory.DepartmentErrors;
import com.cu.identityhub.host.userdirectory.UserDirectoryException;
import com.cu.identityhub.host.userdirectory.internal.repository.OrganizationRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 部门创建的唯一键映射：锁根复检后插入仍命中唯一键时映射既有已存在业务错误，不再泄漏为 500。
 *
 * @author kewen
 * @since 2026-12-16
 */
class DefaultOrganizationManagementDuplicateKeyTest {

    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);

    @Test
    void createDuplicateKeyOnInsertMapsToAlreadyExists() {
        PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(mock(TransactionStatus.class));
        when(organizationRepository.lockRootDepartmentRow()).thenReturn(0L);
        when(organizationRepository.findDetail(0L)).thenReturn(Optional.of(
                new DepartmentDetail(0L, "ROOT", "根部门", null, 0, false, 0, 0, 0, 1, 1, java.util.Map.of())));
        doThrow(new DuplicateKeyException("duplicate"))
                .when(organizationRepository).createDepartment(any(), anyLong());
        DefaultOrganizationManagement management =
                new DefaultOrganizationManagement(organizationRepository, transactionManager, com.cu.identityhub.test.support.NoopDictionaryValueService.INSTANCE);

        assertThatThrownBy(() -> management.createDepartment(
                new CreateDepartmentCommand("D001", "研发部", 0L, 1, null)))
                .isInstanceOf(UserDirectoryException.class)
                .satisfies(error -> {
                    UserDirectoryException exception = (UserDirectoryException) error;
                    assertThat(exception.getCode()).isEqualTo(DepartmentErrors.DEPARTMENT_ALREADY_EXISTS.code());
                    assertThat(exception.getField()).isEqualTo("deptCode");
                    assertThat(exception.getMessage()).contains("department code already exists");
                });
    }
}

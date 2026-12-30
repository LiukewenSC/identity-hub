package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.host.userdirectory.CreateDepartmentCommand;
import com.cu.identityhub.host.userdirectory.DepartmentErrors;
import com.cu.identityhub.host.userdirectory.UserDirectoryException;
import com.cu.identityhub.host.userdirectory.internal.repository.OrganizationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 验证部门编码写侧按授权主体语法校验：语法非法在碰仓储前以本域字段错误拒绝。
 *
 * @author kewen
 * @since 2026-12-16
 */
class DefaultOrganizationManagementCodeValidationTest {

    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
    private final DefaultOrganizationManagement management = new DefaultOrganizationManagement(
            organizationRepository, mock(PlatformTransactionManager.class), com.cu.identityhub.test.support.NoopDictionaryValueService.INSTANCE);

    @Test
    void rejectsDeptCodeWithColonBeforeAnyRepositoryCall() {
        assertThatThrownBy(() -> management.createDepartment(new CreateDepartmentCommand("D:001", "研发部", 0L, 1, null)))
                .isInstanceOf(UserDirectoryException.class)
                .satisfies(error -> {
                    UserDirectoryException exception = (UserDirectoryException) error;
                    assertThat(exception.getCode()).isEqualTo(DepartmentErrors.INVALID_DEPARTMENT_FIELD.code());
                    assertThat(exception.getField()).isEqualTo("deptCode");
                    assertThat(exception.getMessage()).contains("deptCode: INVALID_CODE");
                });
        verifyNoInteractions(organizationRepository);
    }

    @Test
    void rejectsDeptCodeWithTrailingDot() {
        assertThatThrownBy(() -> management.createDepartment(new CreateDepartmentCommand("D001.", "研发部", 0L, 1, null)))
                .isInstanceOf(UserDirectoryException.class)
                .satisfies(error -> assertThat(((UserDirectoryException) error).getField())
                        .isEqualTo("deptCode"));
        verifyNoInteractions(organizationRepository);
    }
}

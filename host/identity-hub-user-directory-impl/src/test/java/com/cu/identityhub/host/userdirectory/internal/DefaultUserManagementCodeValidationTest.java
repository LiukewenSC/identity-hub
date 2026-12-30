package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.userdirectory.CreateUserCommand;
import com.cu.identityhub.host.userdirectory.PasswordCredentialManager;
import com.cu.identityhub.host.userdirectory.UserDirectoryException;
import com.cu.identityhub.host.userdirectory.UserErrors;
import com.cu.identityhub.host.userdirectory.internal.repository.OrganizationRepository;
import com.cu.identityhub.host.userdirectory.internal.repository.UserManagementRepository;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 验证工号写侧按授权主体语法校验：语法非法在碰仓储前以本域字段错误拒绝。
 *
 * @author kewen
 * @since 2026-12-16
 */
class DefaultUserManagementCodeValidationTest {

    private final UserManagementRepository userRepository = mock(UserManagementRepository.class);
    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
    private final DefaultUserManagement management = new DefaultUserManagement(
            userRepository, organizationRepository, mock(PasswordCredentialManager.class),
            mock(PlatformTransactionManager.class), mock(FileStorageService.class), com.cu.identityhub.test.support.NoopDictionaryValueService.INSTANCE);

    @Test
    void rejectsEmployeeNoWithColonBeforeAnyRepositoryCall() {
        assertThatThrownBy(() -> management.createUser(command("E:0001")))
                .isInstanceOf(UserDirectoryException.class)
                .satisfies(error -> {
                    UserDirectoryException exception = (UserDirectoryException) error;
                    assertThat(exception.getCode()).isEqualTo(UserErrors.INVALID_USER_FIELD.code());
                    assertThat(exception.getField()).isEqualTo("employeeNo");
                    assertThat(exception.getMessage()).contains("employeeNo: INVALID_CODE");
                });
        verifyNoInteractions(userRepository, organizationRepository);
    }

    @Test
    void rejectsEmployeeNoWithLeadingDash() {
        assertThatThrownBy(() -> management.createUser(command("-E0001")))
                .isInstanceOf(UserDirectoryException.class)
                .satisfies(error -> assertThat(((UserDirectoryException) error).getField())
                        .isEqualTo("employeeNo"));
        verifyNoInteractions(userRepository, organizationRepository);
    }

    private CreateUserCommand command(String employeeNo) {
        return new CreateUserCommand(employeeNo, "user1", "User One", null, null, null,
                1, true, null, 100L, List.of(), null);
    }
}

package com.cu.identityhub.kernel.login.service;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.userdirectory.PasswordCredentialManager;
import com.cu.identityhub.host.userdirectory.PasswordVerificationResult;
import com.cu.identityhub.host.userdirectory.UserDetail;
import com.cu.identityhub.host.userdirectory.UserManagement;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证门户自助设密的验旧密口径：无密码免验、错旧密拒绝、过期旧密放行。
 *
 * @author kewen
 * @since 2026-12-12
 */
class PortalPasswordServiceTest {

    private final UserManagement userManagement = mock(UserManagement.class);

    private final PasswordCredentialManager credentialManager = mock(PasswordCredentialManager.class);

    private final PortalPasswordService service = new PortalPasswordService(userManagement, credentialManager);

    @Test
    void userWithoutPasswordSetsDirectlyWithoutVerifyingOld() {
        when(userManagement.getUser(7L)).thenReturn(detail(false));

        service.setOrChangePassword(7L, null, "newpass12");

        verify(credentialManager, never()).verifyPassword(7L, null);
        verify(credentialManager).setPassword(7L, "newpass12");
    }

    @Test
    void wrongOldPasswordIsRejectedWithoutWriting() {
        when(userManagement.getUser(7L)).thenReturn(detail(true));
        when(credentialManager.verifyPassword(7L, "wrong-old")).thenReturn(PasswordVerificationResult.MISMATCHED);

        assertThatThrownBy(() -> service.setOrChangePassword(7L, "wrong-old", "newpass12"))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("USER_ERROR_PASSWORD");
        verify(credentialManager, never()).setPassword(7L, "newpass12");
    }

    @Test
    void expiredOldPasswordStillProvesKnowledgeAndAllowsChange() {
        when(userManagement.getUser(7L)).thenReturn(detail(true));
        when(credentialManager.verifyPassword(7L, "expired-old"))
                .thenReturn(PasswordVerificationResult.PASSWORD_EXPIRED);

        service.setOrChangePassword(7L, "expired-old", "newpass12");

        verify(credentialManager).setPassword(7L, "newpass12");
    }

    private UserDetail detail(boolean passwordConfigured) {
        return new UserDetail(7L, "E0007", "portal-user", "Portal User", null, "Portal User",
                "portal@example.com", null, null, true, false, false, List.of(),
                passwordConfigured, true, null, null, 1L, 1L, null, java.util.Map.of());
    }
}

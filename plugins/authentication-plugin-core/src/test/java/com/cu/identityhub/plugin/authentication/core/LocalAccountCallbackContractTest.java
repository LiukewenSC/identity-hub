package com.cu.identityhub.plugin.authentication.core;

import com.cu.identityhub.plugin.authentication.core.host.LocalAccountLookup;
import com.cu.identityhub.plugin.authentication.core.host.PasswordVerifier;
import com.cu.identityhub.plugin.authentication.core.model.LocalAccountView;
import com.cu.identityhub.plugin.authentication.core.model.PasswordVerificationOutcome;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 本地账号回调契约测试：回调类型为中立契约且视图不含口令材料字段。
 *
 * @author kewen
 * @since 2026-12-11
 */
class LocalAccountCallbackContractTest {

    @Test
    void accountViewCarriesIdentityAndStatusWithoutPasswordMaterial() {
        LocalAccountView view = new LocalAccountView(10L, "E0001", "user1", "User One",
                "u@example.com", "13800000000", true, false, false, false);
        assertEquals(10L, view.userId());
        assertEquals("E0001", view.employeeNo());
        assertTrue(view.enabled());
        List<String> components = Arrays.stream(LocalAccountView.class.getRecordComponents())
                .map(component -> component.getName())
                .toList();
        assertFalse(components.contains("password"));
        assertFalse(components.contains("passwordHash"));
        assertFalse(components.contains("credential"));
    }

    @Test
    void callbackTypesAreHostInterfaces() {
        assertTrue(LocalAccountLookup.class.isInterface());
        assertTrue(PasswordVerifier.class.isInterface());
        assertTrue(com.cu.identityhub.plugin.authentication.core.host.AuthenticationFailureRecorder.class.isInterface());
        assertEquals(4, PasswordVerificationOutcome.values().length);
    }
}

package com.cu.identityhub.kernel.login.service;

import com.cu.identityhub.kernel.login.domain.LoginSession;
import com.cu.identityhub.kernel.login.domain.LoginStage;
import com.cu.identityhub.kernel.login.domain.LoginState;
import com.cu.identityhub.kernel.login.store.LoginSessionStore;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证建立登录会话时通过用户目录补齐用户名。
 *
 * @author kewen
 * @since 2026-12-06
 */
class LoginFlowEngineTest {

    @Test
    void createsSessionWithUsernameFromUserDirectory() {
        LoginSessionStore sessionStore = mock(LoginSessionStore.class);
        UserDirectory userDirectory = mock(UserDirectory.class);
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("X-Forwarded-For")).thenReturn(null);
        when(request.getRemoteAddr()).thenReturn("127.0.0.1");
        when(userDirectory.findById(1L)).thenReturn(Optional.of(
                new UserView(1L, "E0001", "admin", "Administrator",
                        "admin@example.com", "13800000001", true, false, false)));

        LoginState state = new LoginState();
        state.setLoginStateId("LS_test");
        state.setStage(LoginStage.WAIT_STEP1_AUTHN);
        state.setUserId(1L);
        state.setExpiresAt(Long.MAX_VALUE);
        LoginFlowEngine engine = new LoginFlowEngine(state, sessionStore, userDirectory, request, 7200);

        LoginStage stage = engine.next(LoginStage.WAIT_STEP1_AUTHN);

        assertThat(stage).isEqualTo(LoginStage.LOGIN_COMPLETE);
        ArgumentCaptor<LoginSession> captor = ArgumentCaptor.forClass(LoginSession.class);
        verify(sessionStore).save(captor.capture());
        LoginSession session = captor.getValue();
        assertThat(session.getUsername()).isEqualTo("admin");
        assertThat(session.getUserId()).isEqualTo(1L);
        assertThat(engine.getSessionIdToWrite()).isEqualTo(session.getSessionId());
    }
}

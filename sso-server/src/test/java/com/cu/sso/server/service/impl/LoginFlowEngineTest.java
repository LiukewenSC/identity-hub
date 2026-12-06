package com.cu.sso.server.service.impl;

import com.cu.sso.server.model.LoginSession;
import com.cu.sso.server.model.LoginStage;
import com.cu.sso.server.model.LoginState;
import com.cu.sso.server.repository.LoginSessionRepository;
import com.cu.sso.user.directory.UserAccountView;
import com.cu.sso.user.directory.UserDirectory;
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
        LoginSessionRepository sessionRepository = mock(LoginSessionRepository.class);
        UserDirectory userDirectory = mock(UserDirectory.class);
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("X-Forwarded-For")).thenReturn(null);
        when(request.getRemoteAddr()).thenReturn("127.0.0.1");
        when(userDirectory.findByUuid("usr_admin_001")).thenReturn(Optional.of(
                new UserAccountView("usr_admin_001", "admin", "Administrator",
                        "admin@example.com", "13800000001", true, false, false)));

        LoginState state = new LoginState();
        state.setLoginStateId("LS_test");
        state.setStage(LoginStage.WAIT_STEP1_AUTHN);
        state.setUdAccountUuid("usr_admin_001");
        state.setExpiresAt(Long.MAX_VALUE);
        LoginFlowEngine engine = new LoginFlowEngine(state, sessionRepository, userDirectory, request, 7200);

        LoginStage stage = engine.next(LoginStage.WAIT_STEP1_AUTHN);

        assertThat(stage).isEqualTo(LoginStage.LOGIN_COMPLETE);
        ArgumentCaptor<LoginSession> captor = ArgumentCaptor.forClass(LoginSession.class);
        verify(sessionRepository).save(captor.capture());
        LoginSession session = captor.getValue();
        assertThat(session.getUsername()).isEqualTo("admin");
        assertThat(session.getUdAccountUuid()).isEqualTo("usr_admin_001");
        assertThat(engine.getSessionIdToWrite()).isEqualTo(session.getSessionId());
    }
}

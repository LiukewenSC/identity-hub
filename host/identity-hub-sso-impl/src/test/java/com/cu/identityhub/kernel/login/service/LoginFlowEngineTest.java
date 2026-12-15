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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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
                        "admin@example.com", "13800000001", true, false, false, null)));

        LoginState state = new LoginState();
        state.setLoginStateId("LS_test");
        state.setStage(LoginStage.WAIT_STEP1_AUTHN);
        state.setUserId(1L);
        state.setStep1AuthnSourceId("password");
        state.setExpiresAt(Long.MAX_VALUE);
        LoginFlowEngine engine = new LoginFlowEngine(state, sessionStore, userDirectory, request, 7200);

        LoginStage stage = engine.next(LoginStage.WAIT_STEP1_AUTHN);

        assertThat(stage).isEqualTo(LoginStage.LOGIN_COMPLETE);
        ArgumentCaptor<LoginSession> captor = ArgumentCaptor.forClass(LoginSession.class);
        verify(sessionStore).save(captor.capture());
        LoginSession session = captor.getValue();
        assertThat(session.getUsername()).isEqualTo("admin");
        assertThat(session.getUserId()).isEqualTo(1L);
        // 会话来源必须在落库时写清两步归属，后续 SSO 复用判定只看已存会话、无法回溯登录态。
        assertThat(session.getFirstAuthnSourceId()).isEqualTo("password");
        assertThat(session.getSecondAuthnSourceId()).isNull();
        assertThat(engine.getSessionIdToWrite()).isEqualTo(session.getSessionId());
    }

    @Test
    void stopsAtSecondStepWhenRequiredAndNoBoundSessionCompletedIt() {
        LoginSessionStore sessionStore = mock(LoginSessionStore.class);
        UserDirectory userDirectory = mock(UserDirectory.class);
        HttpServletRequest request = mock(HttpServletRequest.class);

        LoginState state = new LoginState();
        state.setLoginStateId("LS_test");
        state.setStage(LoginStage.WAIT_STEP1_AUTHN);
        state.setUserId(1L);
        state.setRequireSecondAuth(true);
        state.setStep1AuthnSourceId("password");
        state.setExpiresAt(Long.MAX_VALUE);
        LoginFlowEngine engine = new LoginFlowEngine(state, sessionStore, userDirectory, request, 7200);

        LoginStage stage = engine.next(LoginStage.WAIT_STEP1_AUTHN);

        assertThat(stage).isEqualTo(LoginStage.WAIT_STEP2_AUTHN);
        assertThat(state.isRequire2Fa()).isTrue();
        // 停留在第二步意味着尚未登录完成，绝不能提前建立会话或写会话 Cookie。
        verify(sessionStore, never()).save(any(LoginSession.class));
        assertThat(engine.getSessionIdToWrite()).isNull();
    }

    @Test
    void skipsSecondStepWhenBoundSessionAlreadyCompletedIt() {
        LoginSessionStore sessionStore = mock(LoginSessionStore.class);
        UserDirectory userDirectory = mock(UserDirectory.class);
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("X-Forwarded-For")).thenReturn(null);
        when(request.getRemoteAddr()).thenReturn("127.0.0.1");
        when(userDirectory.findById(1L)).thenReturn(Optional.of(
                new UserView(1L, "E0001", "admin", "Administrator",
                        "admin@example.com", "13800000001", true, false, false, null)));
        LoginSession bound = new LoginSession();
        bound.setSessionId("SS_old");
        bound.setUserId(1L);
        bound.setFirstAuthnSourceId("password");
        bound.setSecondAuthnSourceId("sms-code");
        bound.setFinishAuthIds(new java.util.ArrayList<>(java.util.List.of("password", "sms-code")));
        when(sessionStore.findById("SS_old")).thenReturn(Optional.of(bound));

        LoginState state = new LoginState();
        state.setLoginStateId("LS_test");
        state.setStage(LoginStage.WAIT_STEP1_AUTHN);
        state.setUserId(1L);
        state.setRequireSecondAuth(true);
        state.setBindSessionId("SS_old");
        state.setExpiresAt(Long.MAX_VALUE);
        LoginFlowEngine engine = new LoginFlowEngine(state, sessionStore, userDirectory, request, 7200);

        LoginStage stage = engine.next(LoginStage.WAIT_STEP1_AUTHN);

        assertThat(stage).isEqualTo(LoginStage.LOGIN_COMPLETE);
        ArgumentCaptor<LoginSession> captor = ArgumentCaptor.forClass(LoginSession.class);
        verify(sessionStore).update(captor.capture());
        // 已完成第二步的会话直接放行时不得冲掉原第二步来源，否则后续复用判定会误判未完成。
        assertThat(captor.getValue().getSecondAuthnSourceId()).isEqualTo("sms-code");
    }

    @Test
    void backfillsSecondSourceOnBoundSessionWhenStepUpCompletes() {
        LoginSessionStore sessionStore = mock(LoginSessionStore.class);
        UserDirectory userDirectory = mock(UserDirectory.class);
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("X-Forwarded-For")).thenReturn(null);
        when(request.getRemoteAddr()).thenReturn("127.0.0.1");
        when(userDirectory.findById(1L)).thenReturn(Optional.of(
                new UserView(1L, "E0001", "admin", "Administrator",
                        "admin@example.com", "13800000001", true, false, false, null)));
        LoginSession bound = new LoginSession();
        bound.setSessionId("SS_old");
        bound.setUserId(1L);
        bound.setFirstAuthnSourceId("password");
        bound.setFinishAuthIds(new java.util.ArrayList<>(java.util.List.of("password")));
        when(sessionStore.findById("SS_old")).thenReturn(Optional.of(bound));

        LoginState state = new LoginState();
        state.setLoginStateId("LS_test");
        state.setStage(LoginStage.WAIT_STEP2_AUTHN);
        state.setUserId(1L);
        state.setRequireSecondAuth(true);
        state.setBindSessionId("SS_old");
        state.setStep2AuthnSourceId("sms-code");
        state.setExpiresAt(Long.MAX_VALUE);
        LoginFlowEngine engine = new LoginFlowEngine(state, sessionStore, userDirectory, request, 7200);

        LoginStage stage = engine.next(LoginStage.WAIT_STEP2_AUTHN);

        assertThat(stage).isEqualTo(LoginStage.LOGIN_COMPLETE);
        ArgumentCaptor<LoginSession> captor = ArgumentCaptor.forClass(LoginSession.class);
        verify(sessionStore).update(captor.capture());
        // step-up 补完后必须回写来源，否则同一会话访问下一个要求应用时还会重复补第二步。
        assertThat(captor.getValue().getSecondAuthnSourceId()).isEqualTo("sms-code");
        assertThat(captor.getValue().getFirstAuthnSourceId()).isEqualTo("password");
        assertThat(captor.getValue().getFinishAuthIds()).containsExactly("password", "sms-code");
    }
}

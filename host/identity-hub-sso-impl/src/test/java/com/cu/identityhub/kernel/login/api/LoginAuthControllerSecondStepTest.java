package com.cu.identityhub.kernel.login.api;

import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.kernel.login.api.dto.BeginAuthResp;
import com.cu.identityhub.kernel.login.api.dto.FinishAuthResp;
import com.cu.identityhub.kernel.login.api.dto.ListAuthResp;
import com.cu.identityhub.kernel.login.domain.LoginState;
import com.cu.identityhub.kernel.login.domain.LoginStateContext;
import com.cu.identityhub.kernel.login.domain.LoginStage;
import com.cu.identityhub.kernel.login.domain.LoginSteps;
import com.cu.identityhub.kernel.login.service.BeginAuthResult;
import com.cu.identityhub.kernel.login.service.FinishAuthResult;
import com.cu.identityhub.kernel.login.service.ListAuthResult;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.kernel.web.filter.CachedBodyRequestWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证第二步登录端点只做请求映射：阶段守卫与状态推进由服务层负责，控制器不承载业务判定。
 *
 * @author kewen
 * @since 2026-12-12
 */
class LoginAuthControllerSecondStepTest {

    /** 被测控制器。 */
    private final LoginService loginService = mock(LoginService.class);
    /** 被测控制器实例。 */
    private final LoginAuthController controller = new LoginAuthController(loginService, new ObjectMapper());

    @Test
    void listSecondAuthnsDelegatesToService() {
        LoginStateContext context = context();
        when(loginService.listSecondAuthns(context))
                .thenReturn(new ListAuthResult(5, List.of()));

        ApiResult<ListAuthResp> result = controller.listSecondAuthns(context);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getData().items()).isEmpty();
        verify(loginService).listSecondAuthns(context);
    }

    @Test
    void beginSecondAuthDelegatesToService() {
        LoginStateContext context = context();
        when(loginService.beginSecondAuth(context, "email-code", null))
                .thenReturn(new BeginAuthResult("/frontend/login/#/email-code?traceId=t1", "t1"));

        ApiResult<BeginAuthResp> result = controller.beginSecondAuth(context, "email-code", null);

        assertThat(result.getData().traceId()).isEqualTo("t1");
        verify(loginService).beginSecondAuth(context, "email-code", null);
    }

    @Test
    void finishSecondAuthExtractsTraceIdFromBodyAndDelegates() throws Exception {
        LoginStateContext context = context();
        LoginSteps steps = new LoginSteps();
        steps.setStage(LoginStage.LOGIN_COMPLETE);
        when(loginService.finishSecondAuth(eq(context), eq("trace-9"), any(), any()))
                .thenReturn(new FinishAuthResult(steps, false, false, null));

        MockHttpServletRequest raw = new MockHttpServletRequest();
        raw.setContent("{\"traceId\":\"trace-9\"}".getBytes(StandardCharsets.UTF_8));
        CachedBodyRequestWrapper request = new CachedBodyRequestWrapper(raw);

        ApiResult<FinishAuthResp> result = controller.finishSecondAuth(
                context, request, new MockHttpServletResponse());

        assertThat(result.getData().currentSteps().getStage()).isEqualTo(LoginStage.LOGIN_COMPLETE);
        verify(loginService).finishSecondAuth(eq(context), eq("trace-9"), any(), any());
    }

    private LoginStateContext context() {
        LoginState state = new LoginState();
        state.setLoginStateId("LS_test");
        state.setStage(LoginStage.WAIT_STEP2_AUTHN);
        return new LoginStateContext(state, "rev-1");
    }
}

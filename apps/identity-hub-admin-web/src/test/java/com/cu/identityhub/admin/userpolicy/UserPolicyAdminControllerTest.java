package com.cu.identityhub.admin.userpolicy;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.userdirectory.UpdateUserPolicyCommand;
import com.cu.identityhub.host.userdirectory.UserDirectoryErrors;
import com.cu.identityhub.host.userdirectory.UserPolicy;
import com.cu.identityhub.host.userdirectory.UserPolicyService;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证策略配置接口只做映射、整组校验拒绝透传与合法更新回显。
 *
 * @author kewen
 * @since 2026-12-12
 */
class UserPolicyAdminControllerTest {

    private final UserPolicyService userPolicyService = mock(UserPolicyService.class);

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(
                        new UserPolicyAdminController(new UserPolicyAdminService(userPolicyService)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void getsCurrentPolicy() throws Exception {
        when(userPolicyService.getPolicy()).thenReturn(new UserPolicy(".{6,}", 90, 10, 5, 30));

        mvc.perform(get("/api/admin/v1/user-policy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.passwordRegex").value(".{6,}"))
                .andExpect(jsonPath("$.data.lockMaxFailures").value(5));
    }

    @Test
    void updatesPolicyAndReturnsPersistedValues() throws Exception {
        when(userPolicyService.updatePolicy(any(UpdateUserPolicyCommand.class)))
                .thenReturn(new UserPolicy("^(?=.*[A-Za-z])(?=.*\\d).{8,}$", 90, 10, 5, 30));

        mvc.perform(put("/api/admin/v1/user-policy")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"passwordRegex\":\"^(?=.*[A-Za-z])(?=.*\\\\d).{8,}$\","
                                + "\"passwordValidityDays\":90,\"lockWindowMinutes\":10,"
                                + "\"lockMaxFailures\":5,\"lockDurationMinutes\":30}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.passwordValidityDays").value(90));

        ArgumentCaptor<UpdateUserPolicyCommand> captor = ArgumentCaptor.forClass(UpdateUserPolicyCommand.class);
        verify(userPolicyService).updatePolicy(captor.capture());
        assertThat(captor.getValue().lockDurationMinutes()).isEqualTo(30);
    }

    @Test
    void invalidPolicyIsRejectedByDomainServiceWithoutSuccessResponse() throws Exception {
        when(userPolicyService.updatePolicy(any(UpdateUserPolicyCommand.class)))
                .thenThrow(new BusinessException(UserDirectoryErrors.INVALID_FIELD,
                        "passwordRegex: INVALID_PATTERN"));

        mvc.perform(put("/api/admin/v1/user-policy")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"passwordRegex\":\"([\",\"passwordValidityDays\":90,"
                                + "\"lockWindowMinutes\":10,\"lockMaxFailures\":5,\"lockDurationMinutes\":30}"))
                .andExpect(status().isBadRequest())
                // 响应只回公共消息，字段级 detail（INVALID_PATTERN）只进服务端日志；错误码仍可供前端判断。
                .andExpect(jsonPath("$.code").value("INVALID_FIELD"))
                .andExpect(jsonPath("$.message").value("Invalid field"));
    }
}

package com.cu.identityhub.admin.audit;

import com.cu.identityhub.admin.audit.dto.AuditEventDetailResp;
import com.cu.identityhub.admin.audit.dto.AuditEventPageResp;
import com.cu.identityhub.admin.audit.dto.AuditEventSummaryResp;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditOutcome;
import com.cu.identityhub.host.audit.AuditQuery;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证审计查询接口的类别绑定、分页参数与详情响应。
 *
 * @author kewen
 * @since 2026-12-14
 */
class AuditEventAdminControllerTest {

    @Test
    void bindsCommaSeparatedCategoriesAndMapsPage() throws Exception {
        AuditEventAdminService service = mock(AuditEventAdminService.class);
        AuditEventSummaryResp item = new AuditEventSummaryResp(1001L, Instant.parse("2026-12-14T00:00:00Z"),
                AuditCategory.AUTHN, "authn.login.completed", AuditOutcome.SUCCESS,
                null, "7", "管理员", "USER", "7", null, "app-1", "authn-1",
                "LS_1", "TRACE-1", "10.0.0.1", null);
        when(service.page(any())).thenReturn(new AuditEventPageResp(List.of(item), 1, 1, 20));
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new AuditEventAdminController(service)).build();

        mockMvc.perform(get("/api/admin/v1/audit/events")
                        .param("category", "AUTHN,SESSION")
                        .param("actorId", "7")
                        .param("detailKeyword", "密码过期")
                        .param("page", "1")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].action").value("authn.login.completed"));

        ArgumentCaptor<AuditQuery> captor = ArgumentCaptor.forClass(AuditQuery.class);
        verify(service).page(captor.capture());
        assertThat(captor.getValue().categories())
                .containsExactlyInAnyOrder(AuditCategory.AUTHN, AuditCategory.SESSION);
        assertThat(captor.getValue().actorId()).isEqualTo("7");
        assertThat(captor.getValue().detailKeyword()).isEqualTo("密码过期");
        assertThat(captor.getValue().page()).isEqualTo(1);
        assertThat(captor.getValue().size()).isEqualTo(20);
    }

    @Test
    void rejectsTooShortDetailKeywordThroughRealQueryService() {
        // 走真实 DefaultAuditQueryService（仓储以 mock 替身）：非法详情关键词必须在服务层被拒绝，
        // 管理端不复制校验逻辑，只透传参数。
        var repository = mock(com.cu.identityhub.host.audit.internal.repository.AuditRepository.class);
        var adminService = new AuditEventAdminService(
                new com.cu.identityhub.host.audit.internal.query.DefaultAuditQueryService(repository));

        assertThatThrownBy(() -> adminService.page(
                AuditQuery.builder().detailKeyword("a").page(1, 20).build()))
                .isInstanceOf(com.cu.identityhub.core.exception.BusinessException.class)
                .extracting("code").isEqualTo("INVALID_DETAIL_KEYWORD");
    }

    @Test
    void returnsDetail() throws Exception {
        AuditEventAdminService service = mock(AuditEventAdminService.class);
        when(service.get(1001L)).thenReturn(new AuditEventDetailResp(1001L,
                Instant.parse("2026-12-14T00:00:00Z"), AuditCategory.ADMIN_OP,
                "admin.user.updated", AuditOutcome.SUCCESS, null, "7", "管理员",
                "USER", "42", null, null, null, null, null, "10.0.0.1",
                "JUnit", "/api/admin/v1/users/42", null, "{\"note\":\"ok\"}"));
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new AuditEventAdminController(service)).build();

        mockMvc.perform(get("/api/admin/v1/audit/events/1001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.action").value("admin.user.updated"))
                .andExpect(jsonPath("$.data.detailJson").value("{\"note\":\"ok\"}"));
    }
}

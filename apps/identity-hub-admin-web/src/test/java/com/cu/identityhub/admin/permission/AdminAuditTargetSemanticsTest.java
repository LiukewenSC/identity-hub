package com.cu.identityhub.admin.permission;

import com.cu.identityhub.core.exception.ErrorDefinition;
import com.cu.identityhub.host.audit.AuditEventCommand;
import com.cu.identityhub.host.audit.AuditOutcome;
import com.cu.identityhub.host.audit.AuditRecorder;
import com.cu.identityhub.host.audit.internal.web.AuditResultCodeExceptionResolver;
import com.cu.identityhub.host.audit.internal.web.AuditWebInterceptor;
import com.cu.identityhub.host.permission.FunctionService;
import com.cu.identityhub.host.permission.GrantService;
import com.cu.identityhub.host.permission.MenuService;
import com.cu.identityhub.host.permission.PermissionEvaluationService;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.admin.security.AdminSessionFilter;
import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import com.cu.identityhub.kernel.web.filter.FilterTestSupport;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.context.annotation.AnnotatedBeanDefinitionReader;
import org.springframework.web.context.support.GenericWebApplicationContext;
import org.springframework.web.servlet.config.annotation.DelegatingWebMvcConfiguration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP 层验证管理审计目标语义：创建类目标为空、更新类目标为对象自身、失败精确结果码。
 *
 * <p>用真实 Web 装配（EnableWebMvc 默认解析器链 + 管理端会话过滤器 + 全局异常处理）
 * 还原生产分派链，审计解析器由 DispatcherServlet 的 Bean 发现机制排序在前。
 * 装配一律编程式注册，禁止嵌套 @Configuration：测试包会被其他 @SpringBootTest
 * 组件扫描误扫入上下文造成 Bean 重复。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
class AdminAuditTargetSemanticsTest {

    private RoleService roleService;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        RecordingRecorder.commands.clear();
        InternalAppLoginClient loginClient = mock(InternalAppLoginClient.class);
        InternalAppSession session = new InternalAppSession();
        session.setSub("E0001");
        when(loginClient.validateSession(eq(InternalAppEnd.ADMIN), anyString()))
                .thenAnswer(invocation -> "good-session".equals(invocation.getArgument(1))
                        ? Optional.of(session)
                        : Optional.empty());

        GenericWebApplicationContext wac = new GenericWebApplicationContext();
        wac.setServletContext(new MockServletContext());
        new AnnotatedBeanDefinitionReader(wac).register(DelegatingWebMvcConfiguration.class);
        wac.registerBean(RoleService.class, () -> mock(RoleService.class));
        wac.registerBean(PermissionSystemAdminController.class, () -> new PermissionSystemAdminController(
                mock(PermissionSystemAdminService.class), wac.getBean(RoleService.class),
                mock(FunctionService.class), mock(GrantService.class),
                mock(MenuService.class), mock(PermissionEvaluationService.class)));
        wac.registerBean(GlobalExceptionHandler.class, GlobalExceptionHandler::new);
        wac.registerBean(AuditWebInterceptor.class, () -> new AuditWebInterceptor(new RecordingRecorder()));
        wac.registerBean(AuditResultCodeExceptionResolver.class, AuditResultCodeExceptionResolver::new);
        wac.registerBean(WebMvcConfigurer.class, () -> new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(wac.getBean(AuditWebInterceptor.class));
            }
        });
        wac.refresh();
        roleService = wac.getBean(RoleService.class);

        mvc = MockMvcBuilders.webAppContextSetup(wac)
                .addFilter(FilterTestSupport.bridge(), "/*")
                .addFilter(new AdminSessionFilter(loginClient), "/*")
                .build();
    }

    @Test
    void creatingRoleLeavesTargetIdEmpty() throws Exception {
        when(roleService.create(eq(1L), any()))
                .thenReturn(new RoleView(20L, 1L, "x", "X", null, true, 1, 1));

        mvc.perform(post("/api/admin/v1/permission-systems/1/roles")
                        .cookie(new Cookie("ih_admin_session", "good-session"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"x\",\"name\":\"X\"}"))
                .andExpect(status().isOk());

        assertThat(RecordingRecorder.commands).hasSize(1);
        AuditEventCommand command = RecordingRecorder.commands.get(0);
        assertThat(command.action()).isEqualTo("admin.role.created");
        assertThat(command.targetType()).isEqualTo("ROLE");
        assertThat(command.targetId()).isNull();
        assertThat(command.outcome()).isEqualTo(AuditOutcome.SUCCESS);
        assertThat(command.actorId()).isEqualTo("E0001");
    }

    @Test
    void updatingRoleUsesOwnIdAsTarget() throws Exception {
        when(roleService.update(eq(1L), eq(20L), any()))
                .thenReturn(new RoleView(20L, 1L, "x", "Y", null, true, 1, 1));

        mvc.perform(put("/api/admin/v1/permission-systems/1/roles/20")
                        .cookie(new Cookie("ih_admin_session", "good-session"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Y\"}"))
                .andExpect(status().isOk());

        assertThat(RecordingRecorder.commands).hasSize(1);
        assertThat(RecordingRecorder.commands.get(0).targetId()).isEqualTo("20");
    }

    @Test
    void failingUpdateRecordsPreciseResultCode() throws Exception {
        when(roleService.update(eq(1L), eq(20L), any())).thenThrow(new PermissionException(
                new ErrorDefinition("ROLE_NOT_FOUND", "Role not found"), "roleId", "roleId: NOT_FOUND"));

        mvc.perform(put("/api/admin/v1/permission-systems/1/roles/20")
                        .cookie(new Cookie("ih_admin_session", "good-session"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Y\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ROLE_NOT_FOUND"));

        assertThat(RecordingRecorder.commands).hasSize(1);
        AuditEventCommand command = RecordingRecorder.commands.get(0);
        assertThat(command.outcome()).isEqualTo(AuditOutcome.FAILURE);
        assertThat(command.resultCode()).isEqualTo("ROLE_NOT_FOUND");
        assertThat(command.targetId()).isEqualTo("20");
    }

    /**
     * 记录型审计入口（静态收集，供装配 Bean 与断言共享）。
     *
     * @author kewen
     * @since 2026-12-15
     */
    private static final class RecordingRecorder implements AuditRecorder {

        private static final List<AuditEventCommand> commands = new ArrayList<>();

        @Override
        public void record(AuditEventCommand command) {
            commands.add(command);
        }
    }
}

package com.cu.identityhub.host.audit.internal.web;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.host.audit.AuditActor;
import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditEventCommand;
import com.cu.identityhub.host.audit.AuditOutcome;
import com.cu.identityhub.host.audit.AuditRecorder;
import com.cu.identityhub.host.audit.AuditRequestAttributes;
import com.cu.identityhub.host.audit.Audited;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证管理操作 Web 审计拦截器的快照、成功/失败结果与异步分派幂等。
 *
 * @author kewen
 * @since 2026-12-15
 */
class AuditWebInterceptorTest {

    private final RecordingRecorder recorder = new RecordingRecorder();

    private final AuditWebInterceptor interceptor = new AuditWebInterceptor(recorder);

    @Test
    void recordsSuccessWithActorAndPathVariableTarget() throws Exception {
        MockHttpServletRequest request = request();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("id", "42"));
        HandlerMethod handler = handler("lock");

        interceptor.preHandle(request, response, handler);
        interceptor.afterCompletion(request, response, handler, null);

        assertThat(recorder.commands).hasSize(1);
        AuditEventCommand command = recorder.commands.get(0);
        assertThat(command.category()).isEqualTo(AuditCategory.ADMIN_OP);
        assertThat(command.action()).isEqualTo("admin.user.lock");
        assertThat(command.outcome()).isEqualTo(AuditOutcome.SUCCESS);
        assertThat(command.actorType()).isEqualTo(AuditActorType.ADMIN);
        assertThat(command.actorId()).isEqualTo("7");
        assertThat(command.actorName()).isEqualTo("管理员");
        assertThat(command.targetType()).isEqualTo("USER");
        assertThat(command.targetId()).isEqualTo("42");
        assertThat(command.ip()).isEqualTo("10.1.2.3");
        assertThat(command.userAgent()).isEqualTo("JUnit");
        assertThat(command.requestPath()).isEqualTo("/api/admin/v1/users/42/locked");
        assertThat(command.resultCode()).isNull();
    }

    @Test
    void recordsFailureFromGlobalExceptionResultCode() throws Exception {
        MockHttpServletRequest request = request();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.setAttribute(AuditRequestAttributes.RESULT_CODE, "USER_IS_LOCKED");
        HandlerMethod handler = handler("lock");

        interceptor.preHandle(request, response, handler);
        interceptor.afterCompletion(request, response, handler, null);

        assertThat(recorder.commands).hasSize(1);
        assertThat(recorder.commands.get(0).outcome()).isEqualTo(AuditOutcome.FAILURE);
        assertThat(recorder.commands.get(0).resultCode()).isEqualTo("USER_IS_LOCKED");
    }

    @Test
    void recordsFailureFromEscapedException() throws Exception {
        MockHttpServletRequest request = request();
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = handler("lock");

        interceptor.preHandle(request, response, handler);
        interceptor.afterCompletion(request, response, handler,
                new BusinessException(CommonErrors.BAD_REQUEST));

        assertThat(recorder.commands).hasSize(1);
        assertThat(recorder.commands.get(0).outcome()).isEqualTo(AuditOutcome.FAILURE);
        assertThat(recorder.commands.get(0).resultCode()).isEqualTo("BAD_REQUEST");
    }

    @Test
    void asyncDispatchDoesNotDuplicatePendingSnapshot() throws Exception {
        MockHttpServletRequest request = request();
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = handler("lock");

        interceptor.preHandle(request, response, handler);
        interceptor.preHandle(request, response, handler);
        interceptor.afterCompletion(request, response, handler, null);

        assertThat(recorder.commands).hasSize(1);
    }

    @Test
    void queryParameterDoesNotPolluteTargetId() throws Exception {
        MockHttpServletRequest request = request();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.addParameter("id", "999");
        HandlerMethod handler = handler("lock");

        interceptor.preHandle(request, response, handler);
        interceptor.afterCompletion(request, response, handler, null);

        assertThat(recorder.commands).hasSize(1);
        assertThat(recorder.commands.get(0).targetId()).isNull();
    }

    @Test
    void nonStringResultCodeAttributeIsIgnored() throws Exception {
        MockHttpServletRequest request = request();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.setAttribute(AuditRequestAttributes.RESULT_CODE, 123);
        HandlerMethod handler = handler("lock");

        interceptor.preHandle(request, response, handler);
        interceptor.afterCompletion(request, response, handler, null);

        assertThat(recorder.commands).hasSize(1);
        assertThat(recorder.commands.get(0).outcome()).isEqualTo(AuditOutcome.SUCCESS);
        assertThat(recorder.commands.get(0).resultCode()).isNull();
    }

    @Test
    void explicitEmptyTargetIdParamMeansNoTarget() throws Exception {
        MockHttpServletRequest request = request();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("id", "42"));
        HandlerMethod handler = handler("create");

        interceptor.preHandle(request, response, handler);
        interceptor.afterCompletion(request, response, handler, null);

        assertThat(recorder.commands).hasSize(1);
        assertThat(recorder.commands.get(0).targetId()).isNull();
    }

    @Test
    void ignoresMethodsWithoutAnnotation() throws Exception {
        MockHttpServletRequest request = request();
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = handler("plain");

        interceptor.preHandle(request, response, handler);
        interceptor.afterCompletion(request, response, handler, null);

        assertThat(recorder.commands).isEmpty();
    }

    @Test
    void usesSystemActorWithoutAdminSessionAttribute() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("PATCH", "/api/admin/v1/users/42/locked");
        request.setRemoteAddr("10.1.2.3");
        request.addHeader("User-Agent", "JUnit");
        request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("id", "42"));
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = handler("lock");

        interceptor.preHandle(request, response, handler);
        interceptor.afterCompletion(request, response, handler, null);

        assertThat(recorder.commands).hasSize(1);
        assertThat(recorder.commands.get(0).actorType()).isEqualTo(AuditActorType.SYSTEM);
        assertThat(recorder.commands.get(0).actorId()).isNull();
    }

    private MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest("PATCH", "/api/admin/v1/users/42/locked");
        request.setRemoteAddr("10.1.2.3");
        request.addHeader("User-Agent", "JUnit");
        request.setAttribute(AuditRequestAttributes.ACTOR,
                new AuditActor(AuditActorType.ADMIN, "7", "管理员"));
        return request;
    }

    private HandlerMethod handler(String methodName) throws NoSuchMethodException {
        return new HandlerMethod(new TestController(),
                TestController.class.getMethod(methodName, long.class));
    }

    /**
     * 记录型审计入口。
     *
     * @author kewen
     * @since 2026-12-15
     */
    private static final class RecordingRecorder implements AuditRecorder {

        private final List<AuditEventCommand> commands = new ArrayList<>();

        @Override
        public void record(AuditEventCommand command) {
            commands.add(command);
        }
    }

    /**
     * 注解样例控制器。
     *
     * @author kewen
     * @since 2026-12-15
     */
    private static final class TestController {

        /**
         * 审计样例方法。
         *
         * @param id 目标标识
         * @return 固定结果
         */
        @Audited(action = "admin.user.lock", targetType = "USER")
        public String lock(long id) {
            return "ok";
        }

        /**
         * 显式无目标样例方法。
         *
         * @param id 路径标识（不应被当作目标）
         * @return 固定结果
         */
        @Audited(action = "admin.user.created", targetType = "USER", targetIdParam = "")
        public String create(long id) {
            return "ok";
        }

        /**
         * 未标注方法。
         *
         * @param id 无关参数
         * @return 固定结果
         */
        public String plain(long id) {
            return "ok";
        }
    }
}

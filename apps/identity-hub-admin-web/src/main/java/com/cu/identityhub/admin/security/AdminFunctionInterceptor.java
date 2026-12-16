package com.cu.identityhub.admin.security;

import com.cu.identityhub.admin.application.ApplicationAccessAdminController;
import com.cu.identityhub.admin.application.ApplicationPluginInstanceAdminController;
import com.cu.identityhub.admin.permission.PermissionSystemAdminController;
import com.cu.identityhub.admin.user.UserAdminController;
import com.cu.identityhub.core.exception.AuthorizationException;
import com.cu.identityhub.host.application.domain.SystemApplicationConstant;
import com.cu.identityhub.host.permission.PermissionEvaluationService;
import com.cu.identityhub.host.permission.PermissionSubject;
import com.cu.identityhub.host.permission.PermissionSubjectCodec;
import com.cu.identityhub.host.permission.PermissionSubjectType;
import com.cu.identityhub.host.permission.PermissionSystemErrors;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.userdirectory.UserDetail;
import com.cu.identityhub.host.userdirectory.UserManagement;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 管理端功能判定拦截器：在会话过滤器之后按 `@AdminFunction` 标注校验当前登录人的内置系统功能授权。
 *
 * <p>未标注接口失败关闭（会话与当前用户自身端点白名单除外）；准入维护接口按目标实例是否为系统应用
 * 切换到系统应用准入功能；权限管理写操作作用于内置系统时额外要求持有系统管理员角色，
 * 防止权限系统管理员经内置系统自提权；平台管理员持有者的口令重置与凭据启停同样仅限持有者操作，
 * 防止人力资源管理员重置口令后以平台管理员身份登录接管；持有者的登录标识（用户名/邮箱/手机号）
 * 的实际变更同样仅限持有者操作，防止改绑到操作者控制的邮箱/手机号后以重置找回接管。
 * 判定统一复用权限判定服务，不做 URL 或路径推断。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
@Component
public class AdminFunctionInterceptor implements HandlerInterceptor {

    /** 拦截诊断日志；只记录异常类型，不记录请求明细。 */
    private static final Logger log = LoggerFactory.getLogger(AdminFunctionInterceptor.class);

    /** 只读操作集合：内置目标保护仅作用于写操作，read/preview 不在拦截范围。 */
    private static final Set<String> READ_OPERATIONS = Set.of("read", "preview");

    /** 系统应用准入功能 code（种子仅平台管理员持有）。 */
    private static final String SYSTEM_ACCESS_FUNCTION = "system-application-access";

    /** 权限系统管理服务（内置系统解析）。 */
    private final PermissionSystemService systemService;

    /** 权限判定服务。 */
    private final PermissionEvaluationService evaluation;

    /** 用户管理读服务（比对持有者登录标识变更前后的值）。 */
    private final UserManagement userManagement;

    /** JSON 解析器（读取更新请求的登录标识字段）。 */
    private final ObjectMapper objectMapper;

    /**
     * 构造功能判定拦截器。
     *
     * @param systemService  权限系统管理服务
     * @param evaluation     权限判定服务
     * @param userManagement 用户管理服务
     * @param objectMapper   JSON 解析器
     */
    public AdminFunctionInterceptor(PermissionSystemService systemService,
                                    PermissionEvaluationService evaluation,
                                    UserManagement userManagement,
                                    ObjectMapper objectMapper) {
        this.systemService = systemService;
        this.evaluation = evaluation;
        this.userManagement = userManagement;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        AdminFunction annotation = AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getMethod(), AdminFunction.class);
        if (annotation == null) {
            // 会话与当前用户自身端点整类豁免；其余未标注接口一律失败关闭。
            if (AdminAuthController.class.isAssignableFrom(handlerMethod.getBeanType())) {
                return true;
            }
            throw forbidden("unmapped admin endpoint");
        }
        InternalAppSession session = (InternalAppSession) request.getAttribute(
                AdminSessionFilter.SESSION_ATTRIBUTE);
        if (session == null) {
            throw forbidden("admin session required");
        }
        PermissionSystemView builtin = builtinOrForbidden();
        String functionCode = resolveFunction(request, handlerMethod, annotation.function(), annotation.operation());
        if (!hasOperation(builtin, session, functionCode, annotation.operation())) {
            throw forbidden(functionCode + "." + annotation.operation() + " required");
        }
        assertBuiltinTargetWritable(request, handlerMethod, builtin, session, annotation.operation());
        assertHolderCredentialOperable(request, handlerMethod, builtin, session, annotation.operation());
        assertHolderLoginIdentifierOperable(request, handlerMethod, builtin, session, annotation.operation());
        return true;
    }

    /**
     * 解析内置权限系统；解析失败按失败关闭处理，绝不放行无判定依据的请求。
     *
     * @return 内置权限系统视图
     */
    private PermissionSystemView builtinOrForbidden() {
        try {
            return systemService.findBuiltin();
        } catch (RuntimeException ex) {
            // 失败关闭不变；只记异常类型便于定位 DB 故障，不记录可能含请求明细的异常消息。
            log.warn("Builtin permission system unavailable: exception={}", ex.getClass().getSimpleName());
            throw forbidden("builtin permission system unavailable");
        }
    }

    /**
     * 同一端点同时服务普通应用与系统应用时，目标为系统应用改判系统应用准入功能，
     * 无论从哪个页面发起，判定对象都由被操作实例决定，不由前端入参决定。
     * 实例管理控制器的写路径不切换：其声明功能到域层仍会被系统应用保护拒绝，错误语义不变；
     * 仅其读路径（详情）此前按普通应用实例功能判定，可绕过系统应用分工，故一并切换。
     *
     * @param request     当前请求
     * @param handler     处理方法
     * @param declared    方法标注声明的功能 code
     * @param operation   本次操作码
     * @return 实际判定功能 code
     */
    private String resolveFunction(HttpServletRequest request, HandlerMethod handler, String declared, String operation) {
        boolean accessController = ApplicationAccessAdminController.class.isAssignableFrom(handler.getBeanType());
        boolean instanceController =
                ApplicationPluginInstanceAdminController.class.isAssignableFrom(handler.getBeanType());
        if (!accessController && !instanceController) {
            return declared;
        }
        if (instanceController && !accessController && !"read".equals(operation)) {
            return declared;
        }
        Object instanceId = pathVariables(request).get("instanceId");
        return instanceId != null && SystemApplicationConstant.isSystem(String.valueOf(instanceId))
                ? SYSTEM_ACCESS_FUNCTION
                : declared;
    }

    /**
     * 内置目标写保护：权限管理端点以内置系统为目标的写操作仅系统管理员持有者可执行。
     *
     * @param request     当前请求
     * @param handler     处理方法
     * @param builtin     内置权限系统
     * @param session     当前登录会话
     * @param operation   本次操作码
     */
    private void assertBuiltinTargetWritable(HttpServletRequest request, HandlerMethod handler,
                                             PermissionSystemView builtin, InternalAppSession session,
                                             String operation) {
        if (!PermissionSystemAdminController.class.isAssignableFrom(handler.getBeanType())
                || READ_OPERATIONS.contains(operation)) {
            return;
        }
        Object systemId = pathVariables(request).get("systemId");
        if (systemId == null) {
            return;
        }
        long targetId;
        try {
            targetId = Long.parseLong(String.valueOf(systemId));
        } catch (NumberFormatException ex) {
            return;
        }
        if (targetId != builtin.id()) {
            return;
        }
        if (!isPlatformAdmin(builtin, session)) {
            throw forbidden("builtin permission system is platform-admin only");
        }
    }

    /**
     * 平台持有者凭据保护：重置密码与凭据启停作用于平台管理员持有者时，操作者必须本人为持有者，
     * 否则持有相应用户操作的人力资源管理员可重置其口令并以该身份登录，绕过全部内置分工隔离。
     * 持有者判定与装载口径一致（有效用户且角色关系存在），不以"最后一名"为界——只要目标是任意持有者即受保护。
     *
     * @param request     当前请求
     * @param handler     处理方法
     * @param builtin     内置权限系统
     * @param session     当前登录会话
     * @param operation   本次操作码
     */
    private void assertHolderCredentialOperable(HttpServletRequest request, HandlerMethod handler,
                                                PermissionSystemView builtin, InternalAppSession session,
                                                String operation) {
        if (!UserAdminController.class.isAssignableFrom(handler.getBeanType())
                || !("reset-password".equals(operation) || "credential-enable".equals(operation))) {
            return;
        }
        Object userId = pathVariables(request).get("id");
        if (userId == null) {
            return;
        }
        long targetId;
        try {
            targetId = Long.parseLong(String.valueOf(userId));
        } catch (NumberFormatException ex) {
            return;
        }
        String expected = platformAdminSubject(builtin);
        if (subjectsOf(builtin, session).contains(expected)) {
            return;
        }
        if (evaluation.listSubjectsByUserId(builtin.id(), targetId).contains(expected)) {
            throw forbidden("platform admin holder credential requires platform admin");
        }
    }

    /**
     * 平台持有者登录标识保护：user.update 实际改变持有者的用户名/邮箱/手机号时，
     * 操作者必须本人为持有者。邮箱与手机号是找回口令的通道、用户名是登录标识，
     * 非持有者改绑到自己控制的值即可接管持有者账号，与重置口令同构；
     * 判定口径与凭据保护一致（有效持有者即受保护，不以最后一名人为界）。
     * 只有与库内现值真正不同的字段才算变更：前端全量回填未变化的联系方式不拦，
     * 避免人力资源管理员连带修改持有者的普通资料也被误拒。
     *
     * @param request     当前请求
     * @param handler     处理方法
     * @param builtin     内置权限系统
     * @param session     当前登录会话
     * @param operation   本次操作码
     */
    private void assertHolderLoginIdentifierOperable(HttpServletRequest request, HandlerMethod handler,
                                                     PermissionSystemView builtin, InternalAppSession session,
                                                     String operation) {
        if (!UserAdminController.class.isAssignableFrom(handler.getBeanType())
                || !"update".equals(operation)) {
            return;
        }
        String contentType = request.getContentType();
        if (contentType == null || !contentType.toLowerCase().contains("json")) {
            // 头像上传同为 update 操作但走 multipart，无登录标识字段，不在本次判定范围。
            return;
        }
        Object userId = pathVariables(request).get("id");
        if (userId == null) {
            return;
        }
        long targetId;
        try {
            targetId = Long.parseLong(String.valueOf(userId));
        } catch (NumberFormatException ex) {
            return;
        }
        String expected = platformAdminSubject(builtin);
        if (subjectsOf(builtin, session).contains(expected)) {
            return;
        }
        if (!evaluation.listSubjectsByUserId(builtin.id(), targetId).contains(expected)) {
            return;
        }
        JsonNode body = readJsonBody(request);
        if (body == null || !body.isObject()) {
            // 非 JSON 对象由控制器参数绑定自行拒绝，本守卫不重复解释畸形请求。
            return;
        }
        UserDetail current;
        try {
            current = userManagement.getUser(targetId);
        } catch (RuntimeException ex) {
            // 目标读取失败时后续更新必然同样失败，守卫不改变既有错误语义。
            log.warn("Holder login identifier check skipped: exception={}", ex.getClass().getSimpleName());
            return;
        }
        if (loginIdentifierChanged(body, "username", current.username())
                || loginIdentifierChanged(body, "email", current.email())
                || loginIdentifierChanged(body, "phone", current.phone())) {
            throw forbidden("platform admin holder login identifier requires platform admin");
        }
    }

    /**
     * 判断请求体字段是否相对现值发生了实际变更：字段缺失视为不变更，
     * 显式 null 视为清空（与现值不同即变更），与其余非字符串值交由参数绑定拒绝。
     *
     * @param body     请求 JSON 对象
     * @param field    字段名（username/email/phone）
     * @param existing 库内现值
     * @return 与现值不同返回 true
     */
    private boolean loginIdentifierChanged(JsonNode body, String field, String existing) {
        JsonNode node = body.get(field);
        if (node == null) {
            return false;
        }
        if (node.isNull()) {
            return existing != null;
        }
        return node.isString() && !Objects.equals(existing, node.asString());
    }

    /**
     * 读取请求 JSON body；请求已由缓存体过滤器包装可重复读，解析失败返回 null。
     *
     * @param request 当前请求
     * @return 解析后的 JSON 节点，失败时为空
     */
    private JsonNode readJsonBody(HttpServletRequest request) {
        try {
            byte[] bytes = request.getInputStream().readAllBytes();
            if (bytes.length == 0) {
                return null;
            }
            return objectMapper.readTree(new String(bytes, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException ex) {
            log.warn("Holder login identifier body unreadable: exception={}", ex.getClass().getSimpleName());
            return null;
        }
    }

    /**
     * 判断当前用户是否持有内置系统管理员角色（以判定服务装载的主体集合为准）。
     *
     * @param builtin 内置权限系统
     * @param session 当前登录会话
     * @return 持有系统管理员角色时返回 true
     */
    private boolean isPlatformAdmin(PermissionSystemView builtin, InternalAppSession session) {
        return subjectsOf(builtin, session).contains(platformAdminSubject(builtin));
    }

    /** 平台管理员角色主体表达式（内置系统代码段 + ROLE + 角色 code）。 */
    private String platformAdminSubject(PermissionSystemView builtin) {
        return PermissionSubjectCodec.format(new PermissionSubject(
                builtin.code(), PermissionSubjectType.ROLE,
                List.of(SystemApplicationConstant.PLATFORM_ADMIN_ROLE_CODE)));
    }

    /** 装载当前会话登录人的主体集合：优先用户主键，会话未带主键时按登录主体标识兜底。 */
    private List<String> subjectsOf(PermissionSystemView builtin, InternalAppSession session) {
        List<String> subjects = session.getUserId() != null
                ? evaluation.listSubjectsByUserId(builtin.id(), session.getUserId())
                : evaluation.listSubjects(builtin.id(), session.getSub());
        return subjects == null ? List.of() : subjects;
    }

    /**
     * 按会话身份判定功能操作：优先用户主键，会话未带主键时按登录主体标识兜底。
     *
     * @param builtin  内置权限系统
     * @param session  当前登录会话
     * @param function 功能 code
     * @param operation 操作码
     * @return 持有该操作时返回 true
     */
    private boolean hasOperation(PermissionSystemView builtin, InternalAppSession session,
                                 String function, String operation) {
        return session.getUserId() != null
                ? evaluation.hasOperationByUserId(builtin.id(), session.getUserId(), function, operation)
                : evaluation.hasOperation(builtin.id(), session.getSub(), function, operation);
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> pathVariables(HttpServletRequest request) {
        Object value = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        return value instanceof Map ? (Map<String, String>) value : Map.of();
    }

    private AuthorizationException forbidden(String detail) {
        return new AuthorizationException(PermissionSystemErrors.ADMIN_FUNCTION_FORBIDDEN, detail);
    }
}

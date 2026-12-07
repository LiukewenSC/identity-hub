package com.cu.sso.server.application;

import com.cu.sso.application.core.ApplicationPlugin;
import com.cu.sso.application.core.ApplicationPluginRegistry;
import com.cu.sso.application.core.host.ApplicationRegistry;
import com.cu.sso.application.core.model.ApplicationAuthorizeRequest;
import com.cu.sso.application.core.model.ApplicationInstanceView;
import com.cu.sso.application.core.model.ApplicationSessionView;
import com.cu.sso.application.core.model.CrossSiteRedirectDirective;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.model.LoginStage;
import com.cu.sso.server.model.LoginState;
import com.cu.sso.server.repository.LoginStateRepository;
import com.cu.sso.server.service.LoginInitResult;
import com.cu.sso.server.service.LoginService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 通用应用授权编排：按插件标识分发授权请求，创建登录态，
 * 并在已有登录会话时直接调用插件生成 CSRD。
 *
 * <p>本类只认识应用插件契约，不认识 client_id、response_type、nonce 等协议字段。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
@Service
public class ApplicationAuthorizationService {

    /** 应用插件注册表。 */
    private final ApplicationPluginRegistry applicationPluginRegistry;

    /** 通用应用注册表。 */
    private final ApplicationRegistry applicationRegistry;

    /** 登录流程服务。 */
    private final LoginService loginService;

    /** 登录态仓储。 */
    private final LoginStateRepository loginStateRepository;

    /** 登录会话视图工厂。 */
    private final ApplicationSessionViewFactory sessionViewFactory;

    /** CSRD 响应写入器。 */
    private final CrossSiteRedirectDirectiveWriter csrdWriter;

    public ApplicationAuthorizationService(ApplicationPluginRegistry applicationPluginRegistry,
                                           ApplicationRegistry applicationRegistry,
                                           LoginService loginService,
                                           LoginStateRepository loginStateRepository,
                                           ApplicationSessionViewFactory sessionViewFactory,
                                           CrossSiteRedirectDirectiveWriter csrdWriter) {
        this.applicationPluginRegistry = applicationPluginRegistry;
        this.applicationRegistry = applicationRegistry;
        this.loginService = loginService;
        this.loginStateRepository = loginStateRepository;
        this.sessionViewFactory = sessionViewFactory;
        this.csrdWriter = csrdWriter;
    }

    /**
     * 处理一次应用授权请求：插件解析应用与参数，宿主创建登录态；
     * 若状态机已推进到 LOGIN_COMPLETE，则直接生成 CSRD 并把登录态置为 FINISHED。
     */
    @Transactional
    public void authorize(String applicationPluginId,
                          HttpServletRequest request,
                          HttpServletResponse response) throws IOException {
        Map<String, String> parameters = requestParameters(request);

        ApplicationPlugin plugin = applicationPluginRegistry.findByApplicationPluginId(applicationPluginId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_PLUGIN_NOT_FOUND,
                        "Application plugin not found: " + applicationPluginId));

        ApplicationInstanceView application = plugin.resolveApplication(applicationRegistry, parameters)
                .orElseThrow(() -> new BusinessException(ErrorCode.APP_NOT_FOUND,
                        "Application not found for plugin: " + applicationPluginId));

        ApplicationAuthorizeRequest authorizeRequest = plugin.parseAuthorizationRequest(application, parameters);
        LoginInitResult initResult = loginService.initLoginState(application, authorizeRequest, request, response);

        if (!LoginStage.isComplete(initResult.getCurrentSteps().getStage())) {
            response.sendRedirect("/frontend/login/#/login?loginStateId=" + initResult.getLoginStateId());
            return;
        }

        LoginState loginState = loginStateRepository.findById(initResult.getLoginStateId())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_LOGIN_STATE));
        // 重新加载应用，确保登录过程中应用未被停用或删除。
        ApplicationInstanceView currentApplication = applicationRegistry
                .findByApplicationId(loginState.getApplicationId())
                .orElseThrow(() -> new BusinessException(ErrorCode.APP_NOT_FOUND));

        ApplicationSessionView sessionView = sessionViewFactory.from(loginState, currentApplication);
        CrossSiteRedirectDirective csrd = plugin.finishAuthorization(sessionView);
        loginState.setStage(LoginStage.FINISHED);
        loginStateRepository.update(loginState);
        csrdWriter.write(response, csrd);
    }

    /** 读取 query 与 form 参数，同名参数取第一个值。 */
    private Map<String, String> requestParameters(HttpServletRequest request) {
        Map<String, String> parameters = new LinkedHashMap<>();
        for (Map.Entry<String, String[]> entry : request.getParameterMap().entrySet()) {
            String[] values = entry.getValue();
            if (values != null && values.length > 0 && values[0] != null) {
                parameters.put(entry.getKey(), values[0]);
            }
        }
        return parameters;
    }
}

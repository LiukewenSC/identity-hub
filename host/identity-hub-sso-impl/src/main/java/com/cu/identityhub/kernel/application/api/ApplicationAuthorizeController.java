package com.cu.identityhub.kernel.application.api;

import com.cu.identityhub.kernel.application.service.ApplicationAuthorizationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * 通用应用授权入口：按路径中的 applicationPluginId 分发到对应应用插件。
 *
 * @author kewen
 * @since 2026-12-07
 */
@RestController
public class ApplicationAuthorizeController {

    /** 通用应用授权服务。 */
    private final ApplicationAuthorizationService applicationAuthorizationService;

    public ApplicationAuthorizeController(ApplicationAuthorizationService applicationAuthorizationService) {
        this.applicationAuthorizationService = applicationAuthorizationService;
    }

    /**
     * 支持 GET 与 POST，以覆盖 OAuth2/OIDC 与未来 SAML 的授权入口。
     *
     * @throws IOException 写回重定向或自动提交表单失败时抛出
     */
    @RequestMapping(value = "/application/{applicationPluginId}/authorize",
            method = {RequestMethod.GET, RequestMethod.POST})
    public void authorize(@PathVariable String applicationPluginId,
                          HttpServletRequest request,
                          HttpServletResponse response) throws IOException {
        applicationAuthorizationService.authorize(applicationPluginId, request, response);
    }
}

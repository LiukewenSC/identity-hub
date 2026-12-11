package com.cu.identityhub.kernel.application.api;

import com.cu.identityhub.kernel.application.service.ApplicationLogoutService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * 通用应用登出入口：按路径中的 applicationPluginId 分发到对应应用插件校验，
 * 会话终止、确认页与回跳写出由编排服务统一执行（与通用授权入口对称）。
 *
 * @author kewen
 * @since 2026-12-12
 */
@RestController
public class ApplicationLogoutController {

    /** 通用应用登出服务。 */
    private final ApplicationLogoutService applicationLogoutService;

    /**
     * 构造登出控制器。
     *
     * @param applicationLogoutService 通用应用登出服务
     */
    public ApplicationLogoutController(ApplicationLogoutService applicationLogoutService) {
        this.applicationLogoutService = applicationLogoutService;
    }

    /**
     * 支持 GET 与 POST，与登出规范要求入口同时接受两种携带方式保持一致；
     * 具体按哪种绑定解码由目标插件按请求方法自行判断。
     *
     * @param applicationPluginId 路径中的插件标识
     * @param request             HTTP 请求
     * @param response            HTTP 响应
     * @throws IOException 写回确认页、重定向或已登出页失败时抛出
     */
    @RequestMapping(value = "/application/{applicationPluginId}/logout",
            method = {RequestMethod.GET, RequestMethod.POST})
    public void logout(@PathVariable String applicationPluginId,
                       HttpServletRequest request,
                       HttpServletResponse response) throws IOException {
        applicationLogoutService.logout(applicationPluginId, request, response);
    }
}

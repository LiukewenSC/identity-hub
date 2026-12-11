package com.cu.identityhub.kernel.login.api;

import com.cu.identityhub.kernel.login.api.dto.FetchResultResp;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.kernel.login.domain.LoginStage;
import com.cu.identityhub.kernel.login.domain.LoginStateContext;
import com.cu.identityhub.kernel.login.web.LoginStateParam;
import com.cu.identityhub.kernel.login.service.LoginService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.cu.identityhub.kernel.login.error.LoginErrors;

/**
 * 登录结果端点：登录完成后取出跨站跳转指令（CSRD）。
 *
 * @author kewen
 * @since 2026-09-25
 */
@RestController
@RequestMapping("/api/open/v2.0/public/login")
public class LoginResultController {

    /** 登录流程服务。 */
    private final LoginService loginService;

    public LoginResultController(LoginService loginService) {
        this.loginService = loginService;
    }

    /**
     * 获取登录结果：仅 LOGIN_COMPLETE 阶段可用；返回 CSRD 并把登录态置为 FINISHED。
     *
     * @throws BusinessException 登录态尚未完成或已被消费时抛出
     */
    @PostMapping("/fetch_result")
    public ApiResult<FetchResultResp> fetchResult(
            @LoginStateParam LoginStateContext context,
            HttpServletRequest request, HttpServletResponse response) {
        // 控制器先做阶段防御，服务层仍会重复校验，保证其他调用入口也不能提前消费结果。
        if (context.state().getStage() != LoginStage.LOGIN_COMPLETE) {
            throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED, "fetch_result requires LOGIN_COMPLETE");
        }
        // 生成 CSRD 会写入一次性授权码，服务内部通过登录态 CAS 标记为 FINISHED。
        return ApiResult.ok(loginService.fetchResult(context, request, response));
    }
}

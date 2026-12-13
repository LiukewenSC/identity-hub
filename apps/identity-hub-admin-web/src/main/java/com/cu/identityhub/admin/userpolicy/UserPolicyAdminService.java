package com.cu.identityhub.admin.userpolicy;

import com.cu.identityhub.admin.userpolicy.dto.UpdateUserPolicyReq;
import com.cu.identityhub.admin.userpolicy.dto.UserPolicyResp;
import com.cu.identityhub.host.userdirectory.UpdateUserPolicyCommand;
import com.cu.identityhub.host.userdirectory.UserPolicyService;
import org.springframework.stereotype.Service;

/**
 * 用户策略管理面服务：只做 HTTP 映射，策略校验与写入由用户目录域服务承载。
 *
 * @author kewen
 * @since 2026-12-12
 */
@Service
public class UserPolicyAdminService {

    /** 用户策略服务（域接口）。 */
    private final UserPolicyService userPolicyService;

    public UserPolicyAdminService(UserPolicyService userPolicyService) {
        this.userPolicyService = userPolicyService;
    }

    /**
     * 读取当前生效策略。
     *
     * @return 策略响应
     */
    public UserPolicyResp getPolicy() {
        return UserPolicyResp.from(userPolicyService.getPolicy());
    }

    /**
     * 整组更新策略。
     *
     * @param request 更新请求
     * @return 更新后的策略响应
     */
    public UserPolicyResp updatePolicy(UpdateUserPolicyReq request) {
        return UserPolicyResp.from(userPolicyService.updatePolicy(new UpdateUserPolicyCommand(
                request.passwordRegex(), request.passwordValidityDays(), request.lockWindowMinutes(),
                request.lockMaxFailures(), request.lockDurationMinutes())));
    }
}

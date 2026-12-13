package com.cu.identityhub.kernel.login.service;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.userdirectory.PasswordCredentialManager;
import com.cu.identityhub.host.userdirectory.PasswordVerificationResult;
import com.cu.identityhub.host.userdirectory.UserDetail;
import com.cu.identityhub.host.userdirectory.UserErrors;
import com.cu.identityhub.host.userdirectory.UserManagement;
import org.springframework.stereotype.Service;

/**
 * 门户自助设密/改密服务：仅供已建立登录会话的用户调用。
 * 无密码时免验旧密直接设密；已有密码时必须验旧密，其中
 * "口令正确但已过期"同样视为旧密正确——过期改变的是准入而非口令知识归属。
 * 新密码的强度与过期计算统一走密码凭据管理器的策略收口。
 *
 * @author kewen
 * @since 2026-12-12
 */
@Service
public class PortalPasswordService {

    /** 用户管理接口，提供密码是否已配置的只读判定。 */
    private final UserManagement userManagement;

    /** 密码凭据管理器，承担验旧密与写入新密码。 */
    private final PasswordCredentialManager passwordCredentialManager;

    public PortalPasswordService(UserManagement userManagement,
                                 PasswordCredentialManager passwordCredentialManager) {
        this.userManagement = userManagement;
        this.passwordCredentialManager = passwordCredentialManager;
    }

    /**
     * 自助设置或修改当前登录用户的密码。
     *
     * @param userId      当前会话所属用户数字 ID
     * @param oldPassword 旧密码；用户尚无密码时忽略
     * @param newPassword 新密码明文，仅本次调用内存中存在
     * @throws BusinessException 已有密码时旧密码不正确或不存在
     */
    public void setOrChangePassword(long userId, String oldPassword, String newPassword) {
        UserDetail detail = userManagement.getUser(userId);
        if (detail.passwordConfigured()) {
            PasswordVerificationResult oldResult = passwordCredentialManager.verifyPassword(userId, oldPassword);
            if (oldResult != PasswordVerificationResult.MATCHED
                    && oldResult != PasswordVerificationResult.PASSWORD_EXPIRED) {
                throw new BusinessException(UserErrors.USER_ERROR_PASSWORD);
            }
        }
        passwordCredentialManager.setPassword(userId, newPassword);
    }
}

package com.cu.identityhub.plugin.application.core.host;

import com.cu.identityhub.plugin.application.core.model.ApplicationUserView;

import java.util.Optional;

/**
 * 宿主提供的用户声明查询能力：应用插件在 token/userinfo 阶段按用户数字 ID
 * 取得生成声明所需的工号、用户名和部门编码。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface ApplicationUserDirectory {

    /** 按用户数字 ID 查询账号；不存在返回空。 */
    Optional<ApplicationUserView> findByUserId(long userId);
}

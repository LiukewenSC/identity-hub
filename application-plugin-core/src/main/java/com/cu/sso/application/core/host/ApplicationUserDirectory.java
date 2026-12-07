package com.cu.sso.application.core.host;

import com.cu.sso.application.core.model.ApplicationUserView;
import java.util.Optional;

/**
 * 宿主提供的用户声明查询能力：应用插件在 token/userinfo 阶段按用户 UUID
 * 取得生成声明所需的账号字段。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface ApplicationUserDirectory {

    /** 按用户 UUID 查询账号；不存在返回空。 */
    Optional<ApplicationUserView> findByUuid(String uuid);
}

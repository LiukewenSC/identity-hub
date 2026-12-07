package com.cu.sso.application.core.host;

import com.cu.sso.application.core.model.ApplicationInstanceView;
import java.util.Optional;

/**
 * 宿主提供的应用查询能力：插件通过该接口按插件标识与应用键解析目标应用。
 * 只返回已启用的应用；未命中返回空，宿主不得回退到默认应用。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface ApplicationRegistry {

    /** 按应用标识查询启用的应用。 */
    Optional<ApplicationInstanceView> findByApplicationId(String applicationId);

    /** 按插件标识与应用键查询启用的应用。 */
    Optional<ApplicationInstanceView> findByPluginIdAndKey(String applicationPluginId, String applicationKey);

    /** 返回当前默认应用；不存在或已停用时返回空。 */
    Optional<ApplicationInstanceView> findDefault();
}

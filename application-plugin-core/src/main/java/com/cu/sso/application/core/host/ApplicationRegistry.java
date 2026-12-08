package com.cu.sso.application.core.host;

import com.cu.sso.application.core.model.ApplicationPluginInstanceView;
import java.util.Optional;

/**
 * 宿主提供的应用插件实例查询能力：插件通过该接口按插件标识与实例键解析目标应用。
 * 只返回已启用的实例；未命中返回空，宿主不得回退到默认应用。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface ApplicationRegistry {

    /** 按应用插件实例业务标识查询启用的实例。 */
    Optional<ApplicationPluginInstanceView> findByApplicationPluginInstanceId(String applicationPluginInstanceId);

    /** 按插件标识与实例键查询启用的实例。 */
    Optional<ApplicationPluginInstanceView> findByApplicationPluginIdAndKey(String applicationPluginId,
                                                                              String applicationPluginInstanceKey);

    /** 返回当前默认应用；不存在或已停用时返回空。 */
    Optional<ApplicationPluginInstanceView> findDefault();
}

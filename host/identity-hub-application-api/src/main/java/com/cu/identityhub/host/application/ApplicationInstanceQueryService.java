package com.cu.identityhub.host.application;

import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import java.util.List;
import java.util.Optional;

/**
 * 应用实例公开查询能力：只返回启用实例，供授权解析与门户列表使用。
 *
 * @author kewen
 * @since 2026-12-11
 */
public interface ApplicationInstanceQueryService {

    /** 按实例业务标识查询启用实例。 */
    Optional<ApplicationPluginInstanceBo> findEnabledByInstanceId(String applicationPluginInstanceId);

    /** 按插件标识与实例键查询启用实例。 */
    Optional<ApplicationPluginInstanceBo> findEnabledByPluginIdAndKey(String applicationPluginId,
                                                                      String applicationPluginInstanceKey);

    /** 返回全部启用实例。 */
    List<ApplicationPluginInstanceBo> listEnabled();
}

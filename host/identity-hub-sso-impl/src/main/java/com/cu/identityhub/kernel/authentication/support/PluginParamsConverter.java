package com.cu.identityhub.kernel.authentication.support;

import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.kernel.authentication.domain.AuthTrace;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;

/**
 * 宿主实体到插件契约视图的转换：插件侧只看见视图类型，
 * 被刻意排除的字段（轨迹状态与身份回填、实例的 user_field_mapping 等）在此收口。
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class PluginParamsConverter {

    private PluginParamsConverter() {
    }

    /** 把认证源实例实体映射为插件可见的实例视图。 */
    public static AuthenticationPluginInstanceView toAuthenticationPluginInstanceView(AuthenticationPluginInstanceBo auth) {
        return new AuthenticationPluginInstanceView(auth.getAuthenticationPluginInstanceId(), auth.getAuthenticationPluginId(),
                auth.getName(), auth.getAuthPluginAttributes());
    }

    /** 把认证轨迹实体映射为插件可见的只读视图。 */
    public static AuthTraceView toTraceView(AuthTrace trace) {
        // 预期身份只在第二步轨迹上存在并原样投影：第一步轨迹该值为 null，
        // 插件因此无法把第一步视图误当第二步使用；结果类字段仍不投影，保持既有隔离。
        return new AuthTraceView(trace.getTraceId(), trace.getLoginStateId(),
                trace.getAuthenticationPluginInstanceId(), trace.getRedirectUri(),
                trace.getCreatedAt(), trace.getExpiresAt(), trace.getExpectedUserId());
    }
}

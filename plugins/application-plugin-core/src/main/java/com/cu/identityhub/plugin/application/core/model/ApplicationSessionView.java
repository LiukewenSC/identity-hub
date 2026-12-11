package com.cu.identityhub.plugin.application.core.model;

import java.util.List;

/**
 * 登录完成时交给应用插件的只读会话视图：包含应用插件实例、登录用户数字 ID 和工号、
 * 宿主登录会话标识，以及插件解析阶段产出的授权请求材料（组合携带，不再平铺重复字段）。
 *
 * @param applicationPluginInstance 本次登录所属应用插件实例
 * @param loginStateId              宿主登录态标识
 * @param userId                    登录用户数字 ID，仅用于宿主内部关联
 * @param employeeNo                登录用户工号，用于对外声明
 * @param bindSessionId             宿主登录会话标识
 * @param authorization             插件解析阶段产出的授权请求材料，可空（直接登录无 SP 载荷时为空）
 * @author kewen
 * @since 2026-12-07
 */
public record ApplicationSessionView(
        ApplicationPluginInstanceView applicationPluginInstance,
        String loginStateId,
        long userId,
        String employeeNo,
        String bindSessionId,
        ParsedAuthorizationRequest authorization) {

    /**
     * 回跳地址（委托组合的授权材料；无授权材料时为空）。
     *
     * @return SP 回跳地址
     */
    public String redirectUri() {
        return authorization == null ? null : authorization.redirectUri();
    }

    /**
     * 回跳 HTTP 方法（委托组合的授权材料；无授权材料时为空）。
     *
     * @return 回跳 HTTP 方法
     */
    public String httpMethod() {
        return authorization == null ? null : authorization.httpMethod();
    }

    /**
     * 完整授权参数（委托组合的授权材料；无授权材料时为空列表）。
     *
     * @return 授权参数列表
     */
    public List<KeyValue> parameters() {
        return authorization == null ? List.of() : authorization.parameters();
    }

    /**
     * 返回指定参数名的第一个值；不存在时返回 null。
     *
     * @param key 参数名
     * @return 参数值
     */
    public String parameter(String key) {
        for (KeyValue parameter : parameters()) {
            if (key.equals(parameter.key())) {
                return parameter.value();
            }
        }
        return null;
    }
}

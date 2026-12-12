package com.cu.identityhub.plugin.authentication.core.model;

/**
 * 认证轨迹的不可变只读视图。
 * 视图不提供 status 与 username、userId、displayName、openId、authSuccess
 * 回填字段，轨迹状态变更必须经宿主回填。插件借此视图只能读取
 * 自身轨迹标识与宿主传入的校验上下文，无法读取或修改上一条认证结果。
 *
 * @param traceId                        一次性认证轨迹 ID
 * @param loginStateId                   轨迹归属的登录态 ID
 * @param authenticationPluginInstanceId 轨迹的认证源实例业务标识
 * @param redirectUri                    发起认证时携带的回调地址
 * @param createdAt                      轨迹创建时间，epoch 秒
 * @param expiresAt                      轨迹过期时间，epoch 秒
 * @param expectedUserId                 第二步轨迹的预期用户数字 ID；第一步轨迹恒为 null。
 *                                       该值只是宿主声明的待校验对象，不是已证明身份，
 *                                       插件仍须以本次凭据校验结果产生认证身份。
 * @author kewen
 * @since 2026-12-06
 */
public record AuthTraceView(
        String traceId,
        String loginStateId,
        String authenticationPluginInstanceId,
        String redirectUri,
        long createdAt,
        long expiresAt,
        Long expectedUserId) {

    /**
     * 未携带预期身份的轨迹视图（第一步轨迹）。
     * 保留旧签名是因为既有大量构造点都是第一步轨迹，其预期身份天然不存在；
     * 用单独构造器表达"未声明第二步预期"比改动所有调用点更能避免误传身份。
     *
     * @param traceId                        一次性认证轨迹 ID
     * @param loginStateId                   轨迹归属的登录态 ID
     * @param authenticationPluginInstanceId 轨迹的认证源实例业务标识
     * @param redirectUri                    发起认证时携带的回调地址
     * @param createdAt                      轨迹创建时间，epoch 秒
     * @param expiresAt                      轨迹过期时间，epoch 秒
     */
    public AuthTraceView(String traceId, String loginStateId, String authenticationPluginInstanceId,
                         String redirectUri, long createdAt, long expiresAt) {
        this(traceId, loginStateId, authenticationPluginInstanceId, redirectUri, createdAt, expiresAt, null);
    }
}

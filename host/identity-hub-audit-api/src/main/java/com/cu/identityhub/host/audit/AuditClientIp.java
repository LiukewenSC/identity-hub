package com.cu.identityhub.host.audit;

/**
 * 客户端 IP 解析纯函数：审计与登录链共用，保证同一请求审计 IP 与会话 IP 口径一致。
 *
 * <p>前提：服务恒部署在可信反向代理之后，{@code X-Forwarded-For} 首段即原始客户端；
 * 直连公网暴露时首段可被伪造，须另行评估可信代理名单。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
public final class AuditClientIp {

    private AuditClientIp() {
    }

    /**
     * 解析客户端 IP：优先转发头首段，否则回退远端地址。
     *
     * @param forwardedFor X-Forwarded-For 头原文，可为空
     * @param remoteAddr   直连远端地址，可为空
     * @return 客户端 IP，两者皆空时为空
     */
    public static String resolve(String forwardedFor, String remoteAddr) {
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            // 首段为空或为占位符 unknown 时顺位取下一段，避免空串/占位符原样落库。
            for (String segment : forwardedFor.split(",")) {
                String candidate = segment.trim();
                if (!candidate.isEmpty() && !"unknown".equalsIgnoreCase(candidate)) {
                    return candidate;
                }
            }
        }
        return remoteAddr;
    }
}

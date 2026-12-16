package com.cu.identityhub.host.audit.internal.sanitize;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 审计标识摘要与掩码工具：登录态、追踪标识原文只在内存中短暂出现，落库与查询匹配统一使用摘要，
 * 对外视图统一使用掩码，原文不进入存储、响应或序列化结果。
 *
 * <p>摘要与掩码只此一份实现，净化器、查询服务与仓储视图映射共用，避免写入侧与查询侧口径漂移导致
 * 按原文精确查询失效。</p>
 *
 * @author kewen
 * @since 2026-12-16
 */
public final class AuditIdentifierDigest {

    /** 掩码省略号。 */
    private static final String ELLIPSIS = "…";

    /** 短值全掩码：存储值长度不超过 12 时不保留任何可识别片段。 */
    private static final String FULL_MASK = "***";

    /** 掩码保留的前缀长度。 */
    private static final int MASK_PREFIX_LENGTH = 8;

    /** 掩码保留的后缀长度。 */
    private static final int MASK_SUFFIX_LENGTH = 4;

    /** 可保留前缀与后缀的最小存储长度：前缀、省略号与后缀均不重叠时最短为 13。 */
    private static final int MASK_MIN_LENGTH = MASK_PREFIX_LENGTH + 1 + MASK_SUFFIX_LENGTH;

    private AuditIdentifierDigest() {
    }

    /**
     * 计算标识的 SHA-256 十六进制摘要（64 个小写十六进制字符）。
     *
     * <p>摘要基于修剪后的原文计算，与净化器原有的修剪口径一致；{@code null} 原样返回，
     * 空白字符串修剪后返回空串，使查询侧对空白输入维持「不启用该过滤」的既有语义，
     * 不会把空白误摘要成一个可匹配的过滤值。</p>
     *
     * @param value 原始标识，可为空
     * @return 64 位十六进制摘要；为空时返回 {@code null}，空白时返回空串
     * @throws IllegalStateException JDK 缺失 SHA-256 算法时抛出（按必备算法故障处理）
     */
    public static String digest(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return trimmed;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(trimmed.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 是 JDK 必备算法，不可能缺失；走到这里按基础设施故障处理。
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /**
     * 把已存储的标识摘要掩码为「前 8 位 + … + 后 4 位」。
     *
     * <p>存储值长度不超过 12 时一律返回 {@code "***"}：此时保留前 8 后 4 会让前缀与后缀重叠并泄露
     * 几乎全部短值，故短值不保留任何片段。{@code null} 原样返回，表示该字段原本缺失。
     * 掩码结果长度为 13，再次掩码结果不变（幂等），因此视图层重复掩码不会改变展示口径。</p>
     *
     * @param storedValue 已存储的标识值（摘要或历史短值），可为空
     * @return 掩码值；为空时返回 {@code null}
     */
    public static String mask(String storedValue) {
        if (storedValue == null) {
            return null;
        }
        if (storedValue.length() < MASK_MIN_LENGTH) {
            return FULL_MASK;
        }
        return storedValue.substring(0, MASK_PREFIX_LENGTH) + ELLIPSIS
                + storedValue.substring(storedValue.length() - MASK_SUFFIX_LENGTH);
    }
}

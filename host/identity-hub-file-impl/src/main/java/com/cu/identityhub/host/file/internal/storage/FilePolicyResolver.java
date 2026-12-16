package com.cu.identityhub.host.file.internal.storage;

import com.cu.identityhub.host.file.internal.config.FileProperties;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * 业务策略解析器：配置优先、内置默认兜底，两边都缺则拒绝写入。
 *
 * <p>配置与内置按字段合并：配置只写了上限时类型集合仍回退内置默认，反之亦然，
 * 避免运维只调一个数值就把另一种业务类型误伤成全拒。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
public class FilePolicyResolver {

    /** 内置位图默认上限：5 MiB。 */
    private static final long DEFAULT_IMAGE_MAX_SIZE_BYTES = 5L * 1024 * 1024;

    /** 内置位图默认允许类型。 */
    private static final Set<String> DEFAULT_IMAGE_CONTENT_TYPES =
            Set.of("image/png", "image/jpeg", "image/webp");

    /** 文件存储配置。 */
    private final FileProperties properties;

    /**
     * 构造策略解析器。
     *
     * @param properties 文件存储配置
     */
    public FilePolicyResolver(FileProperties properties) {
        this.properties = properties;
    }

    /**
     * 解析业务类型对应的策略（配置字段覆盖内置默认字段，逐字段回退）。
     *
     * @param bizType 业务类型，可为空
     * @return 合并后的策略；业务类型为空、或既无配置上限又无内置默认时返回空
     */
    public Optional<FilePolicy> resolve(String bizType) {
        if (bizType == null || bizType.isBlank()) {
            return Optional.empty();
        }
        FileProperties.Policy configured = properties.getPolicies().get(bizType);
        boolean hasBuiltin = isBuiltinBizType(bizType);

        long maxSizeBytes = configured != null && configured.getMaxSizeBytes() > 0
                ? configured.getMaxSizeBytes()
                : hasBuiltin ? DEFAULT_IMAGE_MAX_SIZE_BYTES : 0;
        if (maxSizeBytes <= 0) {
            return Optional.empty();
        }
        Set<String> allowedContentTypes;
        if (configured != null && configured.getAllowedContentTypes() != null
                && !configured.getAllowedContentTypes().isEmpty()) {
            allowedContentTypes = new LinkedHashSet<>(configured.getAllowedContentTypes());
        } else {
            // 无内置默认且未配置类型时为空集：写入会被类型策略全拒，符合 fail-closed。
            allowedContentTypes = hasBuiltin ? DEFAULT_IMAGE_CONTENT_TYPES : Set.of();
        }
        return Optional.of(new FilePolicy(maxSizeBytes, allowedContentTypes));
    }

    /**
     * 首期内置默认覆盖的业务类型（字面量归各自业务域常量，此处仅按字符串匹配）；
     * 新增业务类型加一条 policies 配置即可，不需要改文件域代码。
     */
    private boolean isBuiltinBizType(String bizType) {
        return "user-avatar".equals(bizType) || "application-icon".equals(bizType)
                || "authentication-icon".equals(bizType);
    }
}

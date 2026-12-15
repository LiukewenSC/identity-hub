package com.cu.identityhub.host.file.internal.storage;

import java.util.Set;

/**
 * 单个业务类型的文件策略：生效的大小上限与允许的内容类型集合。
 *
 * @param maxSizeBytes        单文件大小上限（字节）
 * @param allowedContentTypes 允许的嗅探后内容类型集合
 * @author kewen
 * @since 2026-12-15
 */
public record FilePolicy(long maxSizeBytes, Set<String> allowedContentTypes) {
}

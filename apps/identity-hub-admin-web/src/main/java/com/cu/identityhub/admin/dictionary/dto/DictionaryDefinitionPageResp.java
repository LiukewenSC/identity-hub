package com.cu.identityhub.admin.dictionary.dto;

import java.util.List;

/**
 * 数据字典定义分页响应。
 *
 * @param items 当前页定义
 * @param total 匹配总数
 * @param page  当前页码
 * @param size  每页大小
 * @author kewen
 * @since 2026-12-30
 */
public record DictionaryDefinitionPageResp(List<DictionaryDefinitionItemResp> items, int total, int page, int size) {
}

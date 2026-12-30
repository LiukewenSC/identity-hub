package com.cu.identityhub.host.dictionary;

import java.util.List;

/**
 * 数据字典定义分页视图：按定义主键升序稳定分页。
 *
 * @param items 当前页定义
 * @param total 匹配总数
 * @param page  当前页码，从 1 开始
 * @param size  每页大小
 * @author kewen
 * @since 2026-12-30
 */
public record DictionaryDefinitionPage(List<DictionaryDefinitionView> items, int total, int page, int size) {
}

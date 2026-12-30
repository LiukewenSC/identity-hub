package com.cu.identityhub.host.dictionary;

/**
 * 数据字典定义分页查询条件：类型可选，分页参数为空或越界时由服务规范化为受控值。
 *
 * @param type 目标类型过滤，为空查询全部类型
 * @param page 页码，从 1 开始
 * @param size 每页大小
 * @author kewen
 * @since 2026-12-30
 */
public record DictionaryDefinitionQuery(String type, Integer page, Integer size) {
}

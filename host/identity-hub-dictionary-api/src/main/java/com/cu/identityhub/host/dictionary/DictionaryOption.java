package com.cu.identityhub.host.dictionary;

/**
 * 数据字典列表选项值对象：value 为提交存储值，label 为展示标签，顺序由定义保持。
 *
 * @param value 选项值，非空且定义内唯一
 * @param label 选项展示标签
 * @author kewen
 * @since 2026-12-30
 */
public record DictionaryOption(String value, String label) {
}

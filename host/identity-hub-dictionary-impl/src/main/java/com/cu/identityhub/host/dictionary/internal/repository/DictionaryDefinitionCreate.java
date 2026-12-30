package com.cu.identityhub.host.dictionary.internal.repository;

import com.cu.identityhub.host.dictionary.DictionaryOption;

import java.util.List;

/**
 * 数据字典定义插入参数：默认值为服务层已按加密标记处理后的存储值。
 *
 * @param type         目标类型
 * @param code         定义编码
 * @param name         名称
 * @param valueType    值类型
 * @param maxLength    TEXT 最大长度
 * @param maxValue     NUMBER 最大值
 * @param options      LIST 选项
 * @param encrypted    是否加密落库
 * @param defaultValue 存储默认值
 * @param remark       备注
 * @author kewen
 * @since 2026-12-30
 */
public record DictionaryDefinitionCreate(
        String type,
        String code,
        String name,
        String valueType,
        Integer maxLength,
        String maxValue,
        List<DictionaryOption> options,
        boolean encrypted,
        String defaultValue,
        String remark) {
}

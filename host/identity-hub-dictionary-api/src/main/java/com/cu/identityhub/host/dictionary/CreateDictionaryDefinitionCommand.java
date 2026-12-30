package com.cu.identityhub.host.dictionary;

import java.util.List;

/**
 * 新增数据字典定义命令：定义建档字段与类型专属配置，默认值以明文提交、由服务校验并加密落库。
 *
 * @param type         目标类型
 * @param code         定义编码
 * @param name         展示名称
 * @param valueType    值类型，为空默认 TEXT
 * @param maxLength    TEXT 最大明文长度
 * @param maxValue     NUMBER 最大十进制值
 * @param options      LIST 选项
 * @param encrypted    是否加密落库，缺省 false
 * @param defaultValue 明文默认值，可为空
 * @param remark       备注
 * @author kewen
 * @since 2026-12-30
 */
public record CreateDictionaryDefinitionCommand(
        String type,
        String code,
        String name,
        String valueType,
        Integer maxLength,
        String maxValue,
        List<DictionaryOption> options,
        Boolean encrypted,
        String defaultValue,
        String remark) {
}

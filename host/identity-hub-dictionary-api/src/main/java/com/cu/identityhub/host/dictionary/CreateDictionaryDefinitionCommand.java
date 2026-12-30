package com.cu.identityhub.host.dictionary;

import java.util.List;

/**
 * 新增数据字典定义命令：定义建档字段与类型专属配置，默认值以明文提交、仅在存储加密时加密落库。
 *
 * @param type             目标类型
 * @param code             定义编码
 * @param name             展示名称
 * @param valueType        值类型，为空默认 TEXT
 * @param maxLength        TEXT 最大明文长度
 * @param maxValue         NUMBER 最大十进制值
 * @param options          LIST 选项
 * @param storageEncrypted 是否加密落库，缺省 false
 * @param displayEncrypted 是否展示加密，缺省 false，由类型策略决定是否允许
 * @param maskConfig       展示脱敏规则配置，开启展示加密时必填
 * @param defaultValue     明文默认值，可为空
 * @param remark           备注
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
        Boolean storageEncrypted,
        Boolean displayEncrypted,
        DictionaryMaskConfig maskConfig,
        String defaultValue,
        String remark) {
}

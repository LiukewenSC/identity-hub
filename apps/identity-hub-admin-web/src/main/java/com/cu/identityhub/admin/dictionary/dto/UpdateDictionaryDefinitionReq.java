package com.cu.identityhub.admin.dictionary.dto;

import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryOption;

import java.util.List;

/**
 * 修改数据字典定义请求：不包含不可变字段，id 由路径提供。
 *
 * @param name             展示名称，为空保留；非 null 空白拒绝
 * @param remark           备注，null 保留，空字符串清除
 * @param maxLength        TEXT 最大明文长度，null 保留
 * @param maxValue         NUMBER 最大十进制值，null 保留
 * @param options          LIST 选项，null 保留
 * @param displayEncrypted 是否展示加密，null 保留；关闭时清空规则配置
 * @param maskConfig       展示脱敏规则配置，null 且保持开启时保留原规则
 * @param defaultValue     明文默认值，null 保留，空字符串清除
 * @author kewen
 * @since 2026-12-30
 */
public record UpdateDictionaryDefinitionReq(
        String name,
        String remark,
        Integer maxLength,
        String maxValue,
        List<DictionaryOption> options,
        Boolean displayEncrypted,
        DictionaryMaskConfig maskConfig,
        String defaultValue) {
}

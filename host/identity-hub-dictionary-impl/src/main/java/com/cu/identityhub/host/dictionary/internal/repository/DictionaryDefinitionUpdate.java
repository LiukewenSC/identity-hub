package com.cu.identityhub.host.dictionary.internal.repository;

import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryOption;

import java.util.List;

/**
 * 数据字典定义更新参数：只含可编辑字段，默认值为服务层已按存储加密标记处理后的存储值。
 *
 * @param name             名称
 * @param remark           备注
 * @param maxLength        TEXT 最大长度
 * @param maxValue         NUMBER 最大值
 * @param options          LIST 选项
 * @param displayEncrypted 是否展示加密
 * @param maskConfig       展示脱敏规则配置，未开启为空
 * @param defaultValue     存储默认值
 * @author kewen
 * @since 2026-12-30
 */
public record DictionaryDefinitionUpdate(
        String name,
        String remark,
        Integer maxLength,
        String maxValue,
        List<DictionaryOption> options,
        boolean displayEncrypted,
        DictionaryMaskConfig maskConfig,
        String defaultValue) {
}

package com.cu.identityhub.admin.dictionary.dto;

import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryOption;

import java.util.List;

/**
 * 新增数据字典定义请求。
 *
 * @param type             目标类型
 * @param code             字典编码
 * @param name             展示名称
 * @param valueType        值类型，为空默认 TEXT
 * @param maxLength        TEXT 最大明文长度
 * @param maxValue         NUMBER 最大十进制值
 * @param options          LIST 选项
 * @param storageEncrypted 是否加密落库，缺省 false
 * @param displayEncrypted 是否展示加密，缺省 false
 * @param maskConfig       展示脱敏规则配置，开启展示加密时必填
 * @param defaultValue     明文默认值，可为空
 * @param remark           备注
 * @author kewen
 * @since 2026-12-30
 */
public record CreateDictionaryDefinitionReq(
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

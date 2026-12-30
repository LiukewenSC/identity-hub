package com.cu.identityhub.admin.dictionary.dto;

import com.cu.identityhub.core.json.JsonLongString;
import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryOption;

import java.util.List;

/**
 * 数据字典定义列表项响应：默认值为可读明文，存储加密仅表示落库形态，展示加密仅影响普通读取的展示形态。
 *
 * @param id               定义主键
 * @param type             目标类型
 * @param code             字典编码
 * @param name             展示名称
 * @param valueType        值类型
 * @param maxLength        TEXT 最大明文长度
 * @param maxValue         NUMBER 最大十进制值
 * @param options          LIST 选项，其它类型为空
 * @param storageEncrypted 是否加密落库
 * @param displayEncrypted 是否展示加密
 * @param maskConfig       展示脱敏规则配置，未开启展示加密为空
 * @param defaultValue     明文默认值，未配置为空
 * @param remark           备注
 * @param createdAt        创建时间，毫秒
 * @param updatedAt        更新时间，毫秒
 * @author kewen
 * @since 2026-12-30
 */
public record DictionaryDefinitionItemResp(
        @JsonLongString long id,
        String type,
        String code,
        String name,
        String valueType,
        Integer maxLength,
        String maxValue,
        List<DictionaryOption> options,
        boolean storageEncrypted,
        boolean displayEncrypted,
        DictionaryMaskConfig maskConfig,
        String defaultValue,
        String remark,
        long createdAt,
        long updatedAt) {
}

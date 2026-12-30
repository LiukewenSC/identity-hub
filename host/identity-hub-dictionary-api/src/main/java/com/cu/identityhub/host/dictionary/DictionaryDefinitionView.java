package com.cu.identityhub.host.dictionary;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.List;

/**
 * 数据字典定义视图：默认值始终为可读明文；存储加密只影响落库形态，展示加密只影响普通读取的展示形态。
 *
 * @param id               定义主键，JSON 以字符串传输
 * @param type             目标类型，如 USER / DEPT / ROLE
 * @param code             定义编码，同类型内全局唯一且不可变
 * @param name             展示名称
 * @param valueType        值类型 TEXT / NUMBER / LIST / BOOLEAN
 * @param maxLength        TEXT 最大明文长度，其它类型为空
 * @param maxValue         NUMBER 规范化最大十进制值，其它类型为空
 * @param options          LIST 选项列表，其它类型为空
 * @param storageEncrypted 是否加密落库
 * @param displayEncrypted 是否展示加密
 * @param maskConfig       展示脱敏规则配置，未开启展示加密为空
 * @param defaultValue     明文默认值，未配置为空
 * @param remark           备注
 * @param createdAt        创建时间，epoch 毫秒
 * @param updatedAt        更新时间，epoch 毫秒
 * @author kewen
 * @since 2026-12-30
 */
public record DictionaryDefinitionView(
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

package com.cu.identityhub.host.dictionary;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 数据字典场景的稳定错误定义。
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class DictionaryErrors {

    /** 字典定义不存在。 */
    public static final ErrorDefinition DEFINITION_NOT_FOUND =
            new ErrorDefinition("DICTIONARY_DEFINITION_NOT_FOUND", "Dictionary definition not found");
    /** 同类型下字典编码已存在。 */
    public static final ErrorDefinition DEFINITION_ALREADY_EXISTS =
            new ErrorDefinition("DICTIONARY_DEFINITION_ALREADY_EXISTS", "Dictionary code already exists");
    /** 字典类型未被任何值存储策略支持。 */
    public static final ErrorDefinition TYPE_UNSUPPORTED =
            new ErrorDefinition("DICTIONARY_TYPE_UNSUPPORTED", "Dictionary type is not supported");
    /** 字典定义字段校验失败。 */
    public static final ErrorDefinition INVALID_FIELD =
            new ErrorDefinition("DICTIONARY_FIELD_INVALID", "Invalid dictionary field");
    /** 字典值编码不存在、跨类型或值不符合定义约束。 */
    public static final ErrorDefinition VALUE_INVALID =
            new ErrorDefinition("DICTIONARY_VALUE_INVALID", "Invalid dictionary value");
    /** 落库加解密失败、密钥缺失或密文不可解密。 */
    public static final ErrorDefinition CIPHER_FAILED =
            new ErrorDefinition("DICTIONARY_CIPHER_FAILED", "Dictionary encryption operation failed");
    /** 展示加密类型、规则配置或规则类型不合法。 */
    public static final ErrorDefinition DISPLAY_CONFIG_INVALID =
            new ErrorDefinition("DICTIONARY_DISPLAY_CONFIG_INVALID", "Invalid dictionary display configuration");
    /** 脱敏规则配置损坏或脱敏执行失败。 */
    public static final ErrorDefinition MASK_FAILED =
            new ErrorDefinition("DICTIONARY_MASK_FAILED", "Dictionary masking operation failed");

    private DictionaryErrors() {
    }
}

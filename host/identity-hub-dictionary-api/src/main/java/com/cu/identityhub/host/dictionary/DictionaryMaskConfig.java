package com.cu.identityhub.host.dictionary;

/**
 * 展示脱敏规则配置：类型归一化为大写，CUSTOM 规则使用 prefix/suffix 指定保留首尾字符数。
 *
 * <p>约束：CUSTOM 的 prefix/suffix 必填、非负且两者之和大于 0；其它内置规则不允许携带
 * prefix/suffix；宿主可扩展自定义规则类型并按自己的规则解释参数。</p>
 *
 * @param type   规则类型 PHONE/EMAIL/NAME/ID_CARD/CUSTOM 或宿主扩展类型
 * @param prefix 保留首字符数，仅 CUSTOM 使用
 * @param suffix 保留尾字符数，仅 CUSTOM 使用
 * @author kewen
 * @since 2026-12-31
 */
public record DictionaryMaskConfig(String type, Integer prefix, Integer suffix) {
}

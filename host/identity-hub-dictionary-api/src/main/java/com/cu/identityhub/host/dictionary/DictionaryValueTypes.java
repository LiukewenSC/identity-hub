package com.cu.identityhub.host.dictionary;

/**
 * 数据字典值类型常量：定义配置与值校验规则均按该值类型分支。
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class DictionaryValueTypes {

    /** 文本类型：可限制最大明文长度。 */
    public static final String TEXT = "TEXT";

    /** 数字类型：普通十进制字符串，可限制最大值。 */
    public static final String NUMBER = "NUMBER";

    /** 单选列表类型：保存选项 value，展示使用 label。 */
    public static final String LIST = "LIST";

    /** 布尔类型：仅 true / false。 */
    public static final String BOOLEAN = "BOOLEAN";

    private DictionaryValueTypes() {
    }
}

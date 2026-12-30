package com.cu.identityhub.host.dictionary.internal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * dict_define 表的 MyBatis-Plus 实体，只在数据字典域持久化层内使用。
 *
 * @author kewen
 * @since 2026-12-30
 */
@TableName("dict_define")
public class DictDefineEntity {

    /** 定义雪花主键。 */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /** 目标类型（USER/DEPT/ROLE 或自定义策略类型）。 */
    private String type;

    /** 同类型内唯一的字典编码。 */
    private String code;

    /** 展示名称。 */
    private String name;

    /** 值类型。 */
    private String valueType;

    /** TEXT 最大明文长度。 */
    private Integer maxLength;

    /** NUMBER 规范化最大十进制值。 */
    private String maxValue;

    /** LIST 选项 JSON。 */
    private String listOptions;

    /** 是否加密落库。 */
    private Boolean storageEncrypted;

    /** 是否展示加密。 */
    private Boolean displayEncrypted;

    /** 展示脱敏规则 JSON。 */
    private String maskConfig;

    /** 默认值，存储加密定义存密文。 */
    private String defaultValue;

    /** 备注。 */
    private String remark;

    /** 创建时间，epoch 毫秒。 */
    private long createTime;

    /** 更新时间，epoch 毫秒。 */
    private long updateTime;

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 设置主键。 */
    public void setId(Long id) {
        this.id = id;
    }

    /** 返回目标类型。 */
    public String getType() {
        return type;
    }

    /** 设置目标类型。 */
    public void setType(String type) {
        this.type = type;
    }

    /** 返回字典编码。 */
    public String getCode() {
        return code;
    }

    /** 设置字典编码。 */
    public void setCode(String code) {
        this.code = code;
    }

    /** 返回名称。 */
    public String getName() {
        return name;
    }

    /** 设置名称。 */
    public void setName(String name) {
        this.name = name;
    }

    /** 返回值类型。 */
    public String getValueType() {
        return valueType;
    }

    /** 设置值类型。 */
    public void setValueType(String valueType) {
        this.valueType = valueType;
    }

    /** 返回 TEXT 最大明文长度。 */
    public Integer getMaxLength() {
        return maxLength;
    }

    /** 设置 TEXT 最大明文长度。 */
    public void setMaxLength(Integer maxLength) {
        this.maxLength = maxLength;
    }

    /** 返回 NUMBER 最大值。 */
    public String getMaxValue() {
        return maxValue;
    }

    /** 设置 NUMBER 最大值。 */
    public void setMaxValue(String maxValue) {
        this.maxValue = maxValue;
    }

    /** 返回 LIST 选项 JSON。 */
    public String getListOptions() {
        return listOptions;
    }

    /** 设置 LIST 选项 JSON。 */
    public void setListOptions(String listOptions) {
        this.listOptions = listOptions;
    }

    /** 返回是否加密落库。 */
    public Boolean getStorageEncrypted() {
        return storageEncrypted;
    }

    /** 设置是否加密落库。 */
    public void setStorageEncrypted(Boolean storageEncrypted) {
        this.storageEncrypted = storageEncrypted;
    }

    /** 返回是否展示加密。 */
    public Boolean getDisplayEncrypted() {
        return displayEncrypted;
    }

    /** 设置是否展示加密。 */
    public void setDisplayEncrypted(Boolean displayEncrypted) {
        this.displayEncrypted = displayEncrypted;
    }

    /** 返回展示脱敏规则 JSON。 */
    public String getMaskConfig() {
        return maskConfig;
    }

    /** 设置展示脱敏规则 JSON。 */
    public void setMaskConfig(String maskConfig) {
        this.maskConfig = maskConfig;
    }

    /** 返回存储默认值。 */
    public String getDefaultValue() {
        return defaultValue;
    }

    /** 设置存储默认值。 */
    public void setDefaultValue(String defaultValue) {
        this.defaultValue = defaultValue;
    }

    /** 返回备注。 */
    public String getRemark() {
        return remark;
    }

    /** 设置备注。 */
    public void setRemark(String remark) {
        this.remark = remark;
    }

    /** 返回创建时间。 */
    public long getCreateTime() {
        return createTime;
    }

    /** 设置创建时间。 */
    public void setCreateTime(long createTime) {
        this.createTime = createTime;
    }

    /** 返回更新时间。 */
    public long getUpdateTime() {
        return updateTime;
    }

    /** 设置更新时间。 */
    public void setUpdateTime(long updateTime) {
        this.updateTime = updateTime;
    }
}

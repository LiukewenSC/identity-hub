package com.cu.identityhub.host.dictionary.internal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * dict_value 表的 MyBatis-Plus 实体，只在数据字典域持久化层内使用。
 *
 * @author kewen
 * @since 2026-12-30
 */
@TableName("dict_value")
public class DictValueEntity {

    /** 值记录雪花主键。 */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /** 字典定义主键。 */
    private Long dictId;

    /** 目标对象主键。 */
    private Long targetId;

    /** 原始存储值，加密定义存密文。 */
    private String targetValue;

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

    /** 返回字典定义主键。 */
    public Long getDictId() {
        return dictId;
    }

    /** 设置字典定义主键。 */
    public void setDictId(Long dictId) {
        this.dictId = dictId;
    }

    /** 返回目标对象主键。 */
    public Long getTargetId() {
        return targetId;
    }

    /** 设置目标对象主键。 */
    public void setTargetId(Long targetId) {
        this.targetId = targetId;
    }

    /** 返回存储值。 */
    public String getTargetValue() {
        return targetValue;
    }

    /** 设置存储值。 */
    public void setTargetValue(String targetValue) {
        this.targetValue = targetValue;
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

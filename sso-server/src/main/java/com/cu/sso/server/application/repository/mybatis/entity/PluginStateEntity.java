package com.cu.sso.server.application.repository.mybatis.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * plugin_state 表的 MyBatis-Plus 实体：保存插件私有的不透明持久状态。
 *
 * @author kewen
 * @since 2026-12-09
 */
@TableName("plugin_state")
public class PluginStateEntity {

    /** 雪花主键。 */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /** 插件标识。 */
    private String pluginId;

    /** 作用域，例如 global 或 tenant:10001。 */
    private String stateScope;

    /** 状态键。 */
    private String stateKey;

    /** 不透明状态值。 */
    private String stateValue;

    /** 创建时间，毫秒。 */
    private long createTime;

    /** 更新时间，毫秒。 */
    private long updateTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getPluginId() {
        return pluginId;
    }

    public void setPluginId(String pluginId) {
        this.pluginId = pluginId;
    }

    public String getStateScope() {
        return stateScope;
    }

    public void setStateScope(String stateScope) {
        this.stateScope = stateScope;
    }

    public String getStateKey() {
        return stateKey;
    }

    public void setStateKey(String stateKey) {
        this.stateKey = stateKey;
    }

    public String getStateValue() {
        return stateValue;
    }

    public void setStateValue(String stateValue) {
        this.stateValue = stateValue;
    }

    public long getCreateTime() {
        return createTime;
    }

    public void setCreateTime(long createTime) {
        this.createTime = createTime;
    }

    public long getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(long updateTime) {
        this.updateTime = updateTime;
    }
}

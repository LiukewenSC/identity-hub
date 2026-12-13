package com.cu.identityhub.host.userdirectory.internal.repository;

import java.util.Optional;

/**
 * 用户域通用配置仓储：按设置键读写文本值，只做存储不解释语义，
 * 键的含义与校验由业务服务承担。
 *
 * @author kewen
 * @since 2026-12-12
 */
public interface UdSettingRepository {

    /**
     * 按键读取设置值。
     *
     * @param key 设置键
     * @return 设置值；键不存在时为空
     */
    Optional<String> findValue(String key);

    /**
     * 写入或覆盖设置值。
     *
     * @param key   设置键
     * @param value 设置值
     */
    void upsertValue(String key, String value);

    /**
     * 删除设置键。
     *
     * @param key 设置键
     */
    void deleteValue(String key);
}

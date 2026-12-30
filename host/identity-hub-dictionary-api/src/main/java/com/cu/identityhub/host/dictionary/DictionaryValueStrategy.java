package com.cu.identityhub.host.dictionary;

import java.util.Collection;
import java.util.Map;

/**
 * 字典值存储策略 SPI：按字典类型接管原始字符串值的读写删。
 *
 * <p>策略只存取落库形态字符串：未加密定义为明文，加密定义为密文；类型校验、默认值比较、
 * 加解密与默认值兜底均由 {@link DictionaryValueService} 在策略外层完成。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public interface DictionaryValueStrategy {

    /**
     * 是否支持该字典类型。
     *
     * @param type 字典类型
     * @return 支持返回 true
     */
    boolean supports(String type);

    /**
     * 批量查询目标在指定定义集合下的原始值。
     *
     * @param dictIds   字典定义主键集合
     * @param targetIds 目标对象主键集合
     * @return targetId -> (dictId -> 原始值)；无值时返回空映射
     */
    Map<Long, Map<Long, String>> listValues(Collection<Long> dictIds, Collection<Long> targetIds);

    /**
     * 查询单个目标在单个定义下的原始值。
     *
     * @param dictId   字典定义主键
     * @param targetId 目标对象主键
     * @return 原始值；不存在时返回 null
     */
    String getValue(Long dictId, Long targetId);

    /**
     * 保存或覆盖单个目标在单个定义下的原始值。
     *
     * @param dictId   字典定义主键
     * @param targetId 目标对象主键
     * @param value    原始存储值（明文或密文）
     */
    void save(Long dictId, Long targetId, String value);

    /**
     * 删除单个目标在单个定义下的原始值。
     *
     * @param dictId   字典定义主键
     * @param targetId 目标对象主键
     */
    void delete(Long dictId, Long targetId);

    /**
     * 删除某个字典定义下的全部值。
     *
     * @param dictId 字典定义主键
     */
    void deleteByDict(Long dictId);

    /**
     * 删除某个目标在当前类型下的全部值。
     *
     * @param targetId 目标对象主键
     */
    void deleteByTarget(Long targetId);
}

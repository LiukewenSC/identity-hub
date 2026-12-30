package com.cu.identityhub.host.dictionary;

import java.util.Collection;
import java.util.Map;

/**
 * 数据字典值服务：统一值校验、默认值兜底、加解密与按类型策略分发。
 *
 * <p>写操作不自行开启事务，由业务领域服务在自身事务内调用，保证主对象与字典值同提交或同回滚。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public interface DictionaryValueService {

    /**
     * 判断指定字典类型是否被任一值存储策略支持。
     *
     * @param type 字典类型
     * @return 支持返回 true
     */
    boolean supportsType(String type);

    /**
     * 按目标类型全量替换目标对象的显式字典值；入参为 null 时不修改，空映射清空当前类型值。
     *
     * <p>用于新增与普通写入路径，不启用展示加密脱敏值回写保护。</p>
     *
     * @param type     字典类型
     * @param targetId 目标对象主键
     * @param dicts    字典编码到字符串值映射
     */
    void replaceValues(String type, long targetId, Map<String, String> dicts);

    /**
     * 修改对象时全量替换显式字典值；展示加密定义提交当前脱敏形态时按未修改处理。
     *
     * @param type     字典类型
     * @param targetId 目标对象主键
     * @param dicts    字典编码到字符串值映射
     */
    void replaceValuesOnUpdate(String type, long targetId, Map<String, String> dicts);

    /**
     * 批量装配目标对象的有效字典值映射：已保存值优先，否则采用非空默认值；展示加密定义返回脱敏形态。
     *
     * @param type      字典类型
     * @param targetIds 目标对象主键集合
     * @return targetId -> (code -> 有效展示值)；无有效值的对象不出现在结果中
     */
    Map<Long, Map<String, String>> mapValuesByTargets(String type, Collection<Long> targetIds);

    /**
     * 删除目标对象在指定类型下的全部字典值。
     *
     * @param type     字典类型
     * @param targetId 目标对象主键
     */
    void deleteByTarget(String type, long targetId);

    /**
     * 按字典定义删除其对应全部字典值；定义不存在时不做任何操作。
     *
     * @param definitionId 字典定义主键
     */
    void deleteByDefinition(long definitionId);
}

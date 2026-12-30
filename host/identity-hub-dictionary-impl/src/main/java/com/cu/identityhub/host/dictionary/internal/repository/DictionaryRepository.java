package com.cu.identityhub.host.dictionary.internal.repository;

import com.cu.identityhub.host.dictionary.DictionaryDefinitionView;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 数据字典仓储：向业务层返回读模型，不暴露实体；定义默认值与值的原始存储形态由上层加解密。
 *
 * @author kewen
 * @since 2026-12-30
 */
public interface DictionaryRepository {

    /**
     * 按类型查询定义，按主键升序。
     *
     * @param type 类型过滤，null 表示全部
     * @return 定义视图列表，defaultValue 为原始存储值
     */
    List<DictionaryDefinitionView> listDefinitions(String type);

    /**
     * 统计匹配定义总数。
     *
     * @param type 类型过滤，null 表示全部
     * @return 总数
     */
    int countDefinitions(String type);

    /**
     * 分页查询定义，按主键升序。
     *
     * @param type   类型过滤，null 表示全部
     * @param limit  每页条数
     * @param offset 偏移量
     * @return 定义视图列表
     */
    List<DictionaryDefinitionView> pageDefinitions(String type, int limit, long offset);

    /**
     * 按主键查询定义。
     *
     * @param id 定义主键
     * @return 定义视图；不存在时为空
     */
    Optional<DictionaryDefinitionView> findDefinition(long id);

    /**
     * 判断同类型下编码是否已存在。
     *
     * @param type      目标类型
     * @param code      定义编码
     * @param excludeId 排除的定义主键，可为 null
     * @return 已存在返回 true
     */
    boolean existsDefinitionCode(String type, String code, Long excludeId);

    /**
     * 插入定义。
     *
     * @param create 插入参数
     * @param now    写入时间，epoch 毫秒
     * @return 新建定义视图，defaultValue 为原始存储值
     */
    DictionaryDefinitionView insertDefinition(DictionaryDefinitionCreate create, long now);

    /**
     * 更新定义可编辑字段。
     *
     * @param id     定义主键
     * @param update 更新参数
     * @param now    写入时间，epoch 毫秒
     */
    void updateDefinition(long id, DictionaryDefinitionUpdate update, long now);

    /**
     * 删除定义行。
     *
     * @param id 定义主键
     */
    void deleteDefinition(long id);

    /**
     * 批量查询目标原始值。
     *
     * @param dictIds   定义主键集合
     * @param targetIds 目标主键集合
     * @return targetId -> (dictId -> 原始值)
     */
    Map<Long, Map<Long, String>> listValues(Collection<Long> dictIds, Collection<Long> targetIds);

    /**
     * 查询单个目标在单个定义下的原始值。
     *
     * @param dictId   定义主键
     * @param targetId 目标主键
     * @return 原始值；不存在时返回 null
     */
    String findValue(long dictId, long targetId);

    /**
     * 按唯一键原子写入或覆盖值。
     *
     * @param dictId   定义主键
     * @param targetId 目标主键
     * @param value    原始存储值
     * @param now      写入时间，epoch 毫秒
     */
    void upsertValue(long dictId, long targetId, String value, long now);

    /**
     * 删除单个目标在单个定义下的值。
     *
     * @param dictId   定义主键
     * @param targetId 目标主键
     */
    void deleteValue(long dictId, long targetId);

    /**
     * 删除某个定义下的全部值。
     *
     * @param dictId 定义主键
     */
    void deleteValuesByDict(long dictId);

    /**
     * 删除某个目标下的全部值。
     *
     * @param targetId 目标主键
     */
    void deleteValuesByTarget(long targetId);
}

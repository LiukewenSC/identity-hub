package com.cu.identityhub.host.dictionary;

import java.util.List;

/**
 * 数据字典定义管理能力：全局定义查询、新增、修改与删除；删除时同步清理该定义的全部值。
 *
 * @author kewen
 * @since 2026-12-30
 */
public interface DictionaryDefinitionService {

    /**
     * 查询字典定义列表，按定义主键升序。
     *
     * @param type 目标类型过滤，为空查询全部类型
     * @return 定义视图列表
     */
    List<DictionaryDefinitionView> list(String type);

    /**
     * 分页查询字典定义，按定义主键升序。
     *
     * @param query 类型与分页条件
     * @return 定义分页结果
     */
    DictionaryDefinitionPage page(DictionaryDefinitionQuery query);

    /**
     * 新增字典定义。
     *
     * @param command 新增命令
     * @return 新建的定义视图
     */
    DictionaryDefinitionView create(CreateDictionaryDefinitionCommand command);

    /**
     * 修改字典定义可编辑字段，不回查或改写已有字典值。
     *
     * @param id      定义主键
     * @param command 修改命令
     * @return 修改后的定义视图
     */
    DictionaryDefinitionView update(long id, UpdateDictionaryDefinitionCommand command);

    /**
     * 删除字典定义并级联清理该定义对应全部字典值。
     *
     * @param id 定义主键
     */
    void delete(long id);
}

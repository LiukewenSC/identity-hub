package com.cu.identityhub.host.application.internal.repository;

import com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo;
import java.util.Collection;
import java.util.List;

/**
 * 应用准入行仓储：只返回业务对象，不暴露 Entity/Mapper。
 *
 * @author kewen
 * @since 2026-12-11
 */
public interface ApplicationAccessGrantRepository {

    /** 按应用列出准入行（按表达式稳定排序）。 */
    List<ApplicationAccessGrantBo> listByInstanceId(String applicationPluginInstanceId);

    /**
     * 按应用集合批量列出准入行（一次 {@code IN} 查询，按实例标识与表达式稳定排序）。
     * 空集合直接短路返回空列表、不查库；无准入行的实例不出现在结果中。
     *
     * @param applicationPluginInstanceIds 实例业务标识集合，可为空
     * @return 准入行列表（同一实例内按表达式升序，与单查语义一致）
     */
    List<ApplicationAccessGrantBo> listByInstanceIds(Collection<String> applicationPluginInstanceIds);

    /** 同一应用下表达式是否已存在。 */
    boolean existsByInstanceIdAndSubject(String applicationPluginInstanceId, String subject);

    /** 统计应用下角色型准入行数量（ROLE/DEPT_ROLE）。 */
    long countRoleRowsByInstanceId(String applicationPluginInstanceId);

    /** 是否存在引用指定系统角色的准入行（ROLE 精确匹配或 DEPT_ROLE 后缀匹配）。 */
    boolean existsRoleReference(String systemCode, String roleCode);

    /** 插入准入行并回填主键与时间。 */
    void insert(ApplicationAccessGrantBo grant);

    /** 按主键与应用删除准入行。 */
    void deleteById(String applicationPluginInstanceId, long grantId);

    /** 删除应用的全部准入行（应用删除联动清理）。 */
    void deleteByInstanceId(String applicationPluginInstanceId);
}

package com.cu.identityhub.host.application;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo;
import java.util.List;

/**
 * 应用准入授权维护能力：为准入行新增、列表、删除与角色引用查询提供服务。
 *
 * <p>主体存在性、角色归属绑定系统、重复与系统应用保护等规则由本服务承载；
 * 表达式由服务端按引用主键解析稳定 code 后建构，调用方不提交裸字符串。</p>
 *
 * @author kewen
 * @since 2026-12-11
 */
public interface ApplicationAccessGrantService {

    /**
     * 列出应用的全部准入行（按表达式稳定排序）。
     *
     * @param applicationPluginInstanceId 应用实例业务标识
     * @return 准入行列表；应用不存在时抛出业务异常
     * @throws BusinessException 应用不存在时抛出
     */
    List<ApplicationAccessGrantBo> list(String applicationPluginInstanceId);

    /**
     * 新增一行准入授权。
     *
     * @param applicationPluginInstanceId 应用实例业务标识
     * @param command                     建构命令（结构化主键选择）
     * @return 落库后的准入行
     * @throws BusinessException 应用不存在、为系统应用、引用不存在或不可用、重复时抛出
     */
    ApplicationAccessGrantBo add(String applicationPluginInstanceId, AddApplicationAccessGrantCommand command);

    /**
     * 删除一行准入授权，删除后立即影响后续判定。
     *
     * @param applicationPluginInstanceId 应用实例业务标识
     * @param grantId                     准入行主键
     * @throws BusinessException 应用不存在、为系统应用或准入行不存在时抛出
     */
    void delete(String applicationPluginInstanceId, long grantId);
}

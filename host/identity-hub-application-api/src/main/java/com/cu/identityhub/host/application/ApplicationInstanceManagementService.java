package com.cu.identityhub.host.application;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import java.util.List;
import java.util.Optional;

/**
 * 应用实例管理能力：供管理端执行实例的创建、修改、启停、权限系统绑定与删除。
 *
 * <p>实例存在性、唯一性、不可变字段、系统应用保护与权限系统可绑定性等业务规则
 * 由本服务承载；插件私有配置的 schema 校验由管理端在调用前完成，本服务只接收
 * 已校验的 attributes 序列化结果，不解释协议语义。</p>
 *
 * @author kewen
 * @since 2026-12-11
 */
public interface ApplicationInstanceManagementService {

    /** 返回全部实例（含禁用），按名称与实例标识稳定排序。 */
    List<ApplicationPluginInstanceBo> listAllIncludingDisabled();

    /** 按实例业务标识查询（含禁用），不存在时返回空。 */
    Optional<ApplicationPluginInstanceBo> findByIdIncludingDisabled(String applicationPluginInstanceId);

    /**
     * 创建实例并回读落库结果。
     *
     * @param command    创建命令（attributes 已由管理端完成 schema 校验）
     * @return 落库后的实例
     * @throws BusinessException 字段非法、实例已存在或权限系统不可绑定时抛出
     */
    ApplicationPluginInstanceBo create(CreateApplicationInstanceCommand command);

    /**
     * 修改实例的名称、插件配置与权限系统绑定；身份字段不可变由本服务校验。
     * 系统应用拒绝修改，命中时抛出系统应用保护错误且不落库。
     *
     * @param applicationPluginInstanceId 实例业务标识
     * @param command                     修改命令，null 字段表示不变更
     * @return 修改后的实例
     * @throws BusinessException 实例不存在、为受保护的系统应用、身份字段被变更或权限系统不可绑定时抛出
     */
    ApplicationPluginInstanceBo update(String applicationPluginInstanceId, UpdateApplicationInstanceCommand command);

    /**
     * 只切换启用状态；系统应用拒绝停用。
     *
     * @param applicationPluginInstanceId 实例业务标识
     * @param enabled                     目标启用状态
     * @return 切换后的实例
     * @throws BusinessException 实例不存在或为受保护的系统应用时抛出
     */
    ApplicationPluginInstanceBo setEnabled(String applicationPluginInstanceId, boolean enabled);

    /**
     * 设置或清除权限系统绑定；systemId 为空表示清除。
     * 系统应用拒绝绑定变更，命中时抛出系统应用保护错误且不落库。
     *
     * @param applicationPluginInstanceId 实例业务标识
     * @param systemId                    权限系统 ID，可空
     * @return 绑定后的实例
     * @throws BusinessException 实例不存在、为受保护的系统应用或权限系统不可绑定时抛出
     */
    ApplicationPluginInstanceBo setSystemId(String applicationPluginInstanceId, Long systemId);

    /**
     * 设置或清除应用图标引用（宿主字段）；iconFileId 为空表示清除。
     * 系统应用拒绝图标变更；非空引用必须指向就绪的图标类文件。
     *
     * @param applicationPluginInstanceId 实例业务标识
     * @param iconFileId                    图标文件 ID，可空
     * @return 设置后的实例
     * @throws BusinessException 实例不存在、为受保护的系统应用或图标文件无效时抛出
     */
    ApplicationPluginInstanceBo setIconFileId(String applicationPluginInstanceId, Long iconFileId);

    /**
     * 删除实例；系统应用拒绝删除。
     *
     * @param applicationPluginInstanceId 实例业务标识
     * @throws BusinessException 实例不存在或为受保护的系统应用时抛出
     */
    void delete(String applicationPluginInstanceId);

    /** 统计绑定到指定权限系统的应用实例数量。 */
    long countBySystemId(long systemId);
}

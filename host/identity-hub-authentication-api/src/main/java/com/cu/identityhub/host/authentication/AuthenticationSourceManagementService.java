package com.cu.identityhub.host.authentication;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import java.util.List;
import java.util.Optional;

/**
 * 认证源管理能力：供管理端执行实例创建、修改、启停与删除，并供种子初始化更新插件属性。
 *
 * <p>宿主字段校验、唯一性、不可变字段与用户映射白名单由本服务承载；插件私有配置的
 * schema 校验由管理端在调用前完成，本服务只接收已校验的 attributes 序列化结果。</p>
 *
 * @author kewen
 * @since 2026-12-11
 */
public interface AuthenticationSourceManagementService {

    /** 返回全部认证源（含禁用），按排序值与名称升序。 */
    List<AuthenticationPluginInstanceBo> listAllIncludingDisabled();

    /** 按实例业务标识查询（含禁用），不存在时返回空。 */
    Optional<AuthenticationPluginInstanceBo> findByIdIncludingDisabled(String authenticationPluginInstanceId);

    /**
     * 创建认证源实例并回读落库结果。
     *
     * @param command 创建命令（attributes 已由管理端完成 schema 校验）
     * @return 落库后的实例
     * @throws BusinessException 字段非法或实例已存在时抛出
     */
    AuthenticationPluginInstanceBo create(CreateAuthenticationSourceCommand command);

    /**
     * 修改认证源实例的宿主字段与插件配置；身份字段不可变由本服务校验。
     *
     * @param authenticationPluginInstanceId 实例业务标识
     * @param command                        修改命令，null 字段表示不变更
     * @return 修改后的实例
     * @throws BusinessException 实例不存在、身份字段被变更或字段非法时抛出
     */
    AuthenticationPluginInstanceBo update(String authenticationPluginInstanceId,
                                          UpdateAuthenticationSourceCommand command);

    /**
     * 只切换启用状态。
     *
     * @param authenticationPluginInstanceId 实例业务标识
     * @param enabled                        目标启用状态
     * @return 切换后的实例
     * @throws BusinessException 实例不存在时抛出
     */
    AuthenticationPluginInstanceBo setEnabled(String authenticationPluginInstanceId, boolean enabled);

    /**
     * 设置或清除认证源图标引用（宿主字段）；iconFileId 为空表示清除。
     * 非空引用必须指向就绪的认证源图标类文件。
     *
     * @param authenticationPluginInstanceId 实例业务标识
     * @param iconFileId                    图标文件 ID，可空
     * @return 设置后的实例
     * @throws BusinessException 实例不存在或图标文件无效时抛出
     */
    AuthenticationPluginInstanceBo setIconFileId(String authenticationPluginInstanceId, Long iconFileId);

    /**
     * 直接更新插件私有配置（种子初始化注入本地密钥等受控场景）。
     *
     * @param authenticationPluginInstanceId 实例业务标识
     * @param authPluginAttributes           新的配置序列化结果
     */
    void updatePluginAttributes(String authenticationPluginInstanceId, String authPluginAttributes);

    /**
     * 删除认证源实例。
     *
     * @param authenticationPluginInstanceId 实例业务标识
     * @throws BusinessException 实例不存在时抛出
     */
    void delete(String authenticationPluginInstanceId);
}

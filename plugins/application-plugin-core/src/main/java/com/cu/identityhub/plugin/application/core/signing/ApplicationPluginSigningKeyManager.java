package com.cu.identityhub.plugin.application.core.signing;

import java.util.List;

/**
 * 应用插件向宿主暴露的全局签名密钥管理契约：每个插件暴露一个全局签名密钥，
 * 并提供密钥列表与生命周期操作。
 *
 * <p>插件拥有密钥材料格式与序列化；宿主只聚合和转发，不解析 JWK 或 X.509。</p>
 *
 * @author kewen
 * @since 2026-12-10
 */
public interface ApplicationPluginSigningKeyManager {

    /**
     * 返回插件标识。
     *
     * @return 插件标识
     */
    String pluginId();

    /**
     * 返回插件唯一的全局签名密钥描述。
     *
     * @return 插件签名密钥描述
     */
    SigningKeyPluginDescriptor pluginDescriptor();

    /**
     * 列出该插件的全部密钥，包括历史状态。
     *
     * @return 密钥管理视图
     * @throws SigningKeyException 密钥集损坏时抛出
     */
    List<SigningKeyDescriptor> listKeys();

    /**
     * 生成一把 NEXT 密钥并发布其公钥。
     *
     * @return 新密钥管理视图
     * @throws SigningKeyException 已有 NEXT 或密钥集不可用时抛出
     */
    SigningKeyDescriptor rotate();

    /**
     * 激活 NEXT 密钥，原 ACTIVE 转为 RETIRED。
     *
     * @param keyId 密钥标识
     * @return 激活后的密钥管理视图
     * @throws SigningKeyException 密钥不存在或状态不允许时抛出
     */
    SigningKeyDescriptor activate(String keyId);

    /**
     * 停用 NEXT 或 RETIRED 密钥。
     *
     * @param keyId 密钥标识
     * @return 停用后的密钥管理视图
     * @throws SigningKeyException 密钥不存在或状态不允许时抛出
     */
    SigningKeyDescriptor disable(String keyId);

    /**
     * 销毁 DISABLED 密钥并删除私钥材料。
     *
     * @param keyId 密钥标识
     * @return 销毁后的密钥管理视图
     * @throws SigningKeyException 密钥不存在或状态不允许时抛出
     */
    SigningKeyDescriptor destroy(String keyId);

    /**
     * 紧急轮转：使用 NEXT 或生成新密钥，立即激活并停用旧 ACTIVE。
     *
     * @param reason 紧急原因
     * @return 新 ACTIVE 密钥管理视图
     * @throws SigningKeyException 原因缺失或密钥集不可用时抛出
     */
    SigningKeyDescriptor emergencyRotate(String reason);
}

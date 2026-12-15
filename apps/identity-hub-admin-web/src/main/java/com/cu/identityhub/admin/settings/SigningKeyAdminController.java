package com.cu.identityhub.admin.settings;

import com.cu.identityhub.admin.settings.dto.EmergencyRotateReq;
import com.cu.identityhub.admin.settings.dto.SigningKeyPluginResp;
import com.cu.identityhub.admin.settings.dto.SigningKeyResp;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.audit.Audited;
import java.util.List;
import com.cu.identityhub.admin.security.AdminFunction;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 签名密钥管理接口：仅管理 OIDC 与 SAML 的全局签名密钥生命周期。
 *
 * <p>所有请求由 AdminSessionFilter 保护；响应只包含公钥/证书和元数据，不返回私钥。</p>
 *
 * @author kewen
 * @since 2026-12-10
 */
@RestController
@RequestMapping("/api/admin/v1")
public class SigningKeyAdminController {

    /** 签名密钥管理服务。 */
    private final SigningKeyAdminService adminService;

    /**
     * 构造签名密钥管理控制器。
     *
     * @param adminService 签名密钥管理服务
     */
    public SigningKeyAdminController(SigningKeyAdminService adminService) {
        this.adminService = adminService;
    }

    /**
     * 列出所有全局签名密钥。
     *
     * @return 按插件分组的密钥视图
     */
    @GetMapping("/signing-keys")
    @AdminFunction(function = "signing-key", operation = "read")
    public ApiResult<List<SigningKeyPluginResp>> listKeys() {
        return ApiResult.ok(adminService.listKeys());
    }

    /**
     * 生成 NEXT 密钥并发布公钥。
     *
     * @param pluginId 插件标识
     * @return 新密钥视图
     */
    @PostMapping("/signing-keys/{pluginId}/rotate")
    @Audited(action = "admin.signing_key.rotate", targetType = "SIGNING_KEY")
    @AdminFunction(function = "signing-key", operation = "rotate")
    public ApiResult<SigningKeyResp> rotate(@PathVariable String pluginId) {
        return ApiResult.ok(adminService.rotate(pluginId));
    }

    /**
     * 激活 NEXT 密钥。
     *
     * @param pluginId 插件标识
     * @param keyId 密钥标识
     * @return 激活后的密钥视图
     */
    @PostMapping("/signing-keys/{pluginId}/{keyId}/activate")
    @Audited(action = "admin.signing_key.activate", targetType = "SIGNING_KEY",
            targetIdParam = "keyId")
    @AdminFunction(function = "signing-key", operation = "activate")
    public ApiResult<SigningKeyResp> activate(@PathVariable String pluginId,
                                              @PathVariable String keyId) {
        return ApiResult.ok(adminService.activate(pluginId, keyId));
    }

    /**
     * 停用 NEXT 或 RETIRED 密钥。
     *
     * @param pluginId 插件标识
     * @param keyId 密钥标识
     * @return 停用后的密钥视图
     */
    @PostMapping("/signing-keys/{pluginId}/{keyId}/disable")
    @Audited(action = "admin.signing_key.disable", targetType = "SIGNING_KEY",
            targetIdParam = "keyId")
    @AdminFunction(function = "signing-key", operation = "disable")
    public ApiResult<SigningKeyResp> disable(@PathVariable String pluginId,
                                             @PathVariable String keyId) {
        return ApiResult.ok(adminService.disable(pluginId, keyId));
    }

    /**
     * 销毁 DISABLED 密钥并删除私钥材料。
     *
     * @param pluginId 插件标识
     * @param keyId 密钥标识
     * @return 销毁后的密钥视图
     */
    @DeleteMapping("/signing-keys/{pluginId}/{keyId}")
    @Audited(action = "admin.signing_key.destroy", targetType = "SIGNING_KEY",
            targetIdParam = "keyId")
    @AdminFunction(function = "signing-key", operation = "destroy")
    public ApiResult<SigningKeyResp> destroy(@PathVariable String pluginId,
                                             @PathVariable String keyId) {
        return ApiResult.ok(adminService.destroy(pluginId, keyId));
    }

    /**
     * 紧急轮转：立即激活新密钥并停用旧 ACTIVE。
     *
     * @param pluginId 插件标识
     * @param request 紧急原因
     * @return 新 ACTIVE 密钥视图
     */
    @PostMapping("/signing-keys/{pluginId}/emergency-rotate")
    @Audited(action = "admin.signing_key.emergency_rotate", targetType = "SIGNING_KEY")
    @AdminFunction(function = "signing-key", operation = "emergency-rotate")
    public ApiResult<SigningKeyResp> emergencyRotate(@PathVariable String pluginId,
                                                     @RequestBody EmergencyRotateReq request) {
        return ApiResult.ok(adminService.emergencyRotate(pluginId,
                request == null ? null : request.reason()));
    }
}

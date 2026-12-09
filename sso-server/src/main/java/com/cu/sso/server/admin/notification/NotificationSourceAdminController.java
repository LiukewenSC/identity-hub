package com.cu.sso.server.admin.notification;

import com.cu.sso.server.admin.notification.dto.CreateNotificationSourceRequest;
import com.cu.sso.server.admin.notification.dto.EnableNotificationSourceRequest;
import com.cu.sso.server.admin.notification.dto.NotificationPluginCatalogItem;
import com.cu.sso.server.admin.notification.dto.NotificationSettingsView;
import com.cu.sso.server.admin.notification.dto.NotificationSourceDetail;
import com.cu.sso.server.admin.notification.dto.NotificationSourceSummary;
import com.cu.sso.server.admin.notification.dto.SetDefaultSystemNotificationPluginRequest;
import com.cu.sso.server.admin.notification.dto.SetDefaultUserNotificationPluginRequest;
import com.cu.sso.server.admin.notification.dto.TestNotificationRequest;
import com.cu.sso.server.admin.notification.dto.UpdateNotificationSourceRequest;
import com.cu.sso.server.web.api.ApiResult;
import com.cu.sso.server.notification.service.NotificationSendResult;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 通知源管理接口：插件目录、通知源 CRUD、列表内启用/禁用、默认插件和测试发送。
 * 所有请求由 AdminTokenFilter 保护，响应不返回原始 attributes 或密钥值。
 *
 * @author kewen
 * @since 2026-12-07
 */
@RestController
@RequestMapping("/api/admin/v1")
public class NotificationSourceAdminController {

    private final NotificationSourceAdminService adminService;

    public NotificationSourceAdminController(NotificationSourceAdminService adminService) {
        this.adminService = adminService;
    }

    /**
     * 通知插件目录。
     *
     * @return 插件目录
     */
    @GetMapping("/notification-plugins")
    public ApiResult<List<NotificationPluginCatalogItem>> listPlugins() {
        return ApiResult.ok(adminService.listPlugins());
    }

    /**
     * 通知源列表，包含禁用实例。
     *
     * @return 通知源列表
     */
    @GetMapping("/notification-sources")
    public ApiResult<List<NotificationSourceSummary>> listSources() {
        return ApiResult.ok(adminService.listSources());
    }

    /**
     * 创建通知源；请求不包含启用参数，实例始终以禁用状态落库。
     *
     * @param request 创建请求
     * @return 创建后的详情
     */
    @PostMapping("/notification-sources")
    public ApiResult<NotificationSourceDetail> create(@RequestBody CreateNotificationSourceRequest request) {
        return ApiResult.ok(adminService.create(request));
    }

    /**
     * 通知源详情。
     *
     * @param instanceId 实例业务标识
     * @return 字段级配置视图
     */
    @GetMapping("/notification-sources/{instanceId}")
    public ApiResult<NotificationSourceDetail> get(@PathVariable String instanceId) {
        return ApiResult.ok(adminService.getSource(instanceId));
    }

    /**
     * 修改通知源；实例标识和插件标识不可变。
     *
     * @param instanceId 实例业务标识
     * @param request    修改请求
     * @return 修改后的详情
     */
    @PutMapping("/notification-sources/{instanceId}")
    public ApiResult<NotificationSourceDetail> update(
            @PathVariable String instanceId,
            @RequestBody UpdateNotificationSourceRequest request) {
        return ApiResult.ok(adminService.update(instanceId, request));
    }

    /**
     * 启用或禁用通知源；同插件已有启用实例时拒绝启用。
     *
     * @param instanceId 实例业务标识
     * @param request    启用/禁用请求
     * @return 更新后的摘要
     */
    @PatchMapping("/notification-sources/{instanceId}/enabled")
    public ApiResult<NotificationSourceSummary> setEnabled(
            @PathVariable String instanceId,
            @RequestBody EnableNotificationSourceRequest request) {
        return ApiResult.ok(adminService.setEnabled(instanceId, request.enabled()));
    }

    /**
     * 永久删除通知源。
     *
     * @param instanceId 实例业务标识
     * @return 空响应
     */
    @DeleteMapping("/notification-sources/{instanceId}")
    public ApiResult<Void> delete(@PathVariable String instanceId) {
        adminService.delete(instanceId);
        return ApiResult.ok();
    }

    /**
     * 查询通知全局设置。
     *
     * @return 默认通知插件设置
     */
    @GetMapping("/notification-settings")
    public ApiResult<NotificationSettingsView> getSettings() {
        return ApiResult.ok(adminService.getSettings());
    }

    /**
     * 设置或清空用户通知默认插件。
     *
     * @param request 用户默认插件请求
     * @return 更新后的设置
     */
    @PutMapping("/notification-settings/default-user-plugin")
    public ApiResult<NotificationSettingsView> setDefaultUserPlugin(
            @RequestBody SetDefaultUserNotificationPluginRequest request) {
        return ApiResult.ok(adminService.setDefaultUserPlugin(request));
    }

    /**
     * 设置或清空系统通知默认插件，插件要求收件人时一并保存。
     *
     * @param request 系统默认插件请求
     * @return 更新后的设置
     */
    @PutMapping("/notification-settings/default-system-plugin")
    public ApiResult<NotificationSettingsView> setDefaultSystemPlugin(
            @RequestBody SetDefaultSystemNotificationPluginRequest request) {
        return ApiResult.ok(adminService.setDefaultSystemPlugin(request));
    }

    /**
     * 按实例标识测试发送；允许使用禁用实例。
     *
     * @param instanceId 实例业务标识
     * @param request    测试发送请求
     * @return 实际使用的插件与实例
     */
    @PostMapping("/notification-sources/{instanceId}/test")
    public ApiResult<NotificationSendResult> testSend(
            @PathVariable String instanceId,
            @RequestBody TestNotificationRequest request) {
        return ApiResult.ok(adminService.testSend(instanceId, request));
    }
}

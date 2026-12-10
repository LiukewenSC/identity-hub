# Proposal

## Why

邮箱验证码和短信验证码认证源目前各自维护发送通道配置与发送实现：邮件认证源保存 SMTP 主机、账号、密码和发件人，短信认证源保存 provider 与 mock 发送逻辑。通知插件已经统一承载邮件/短信通道配置，但认证源无法复用，导致同一套 SMTP/provider 配置在两处维护，认证源实例还额外保存通道密钥。

## What Changes

- 新增 `notification` 模块（通知运行时核心）：承载通知源实例领域对象、实例仓储、启用实例 resolver、通知插件注册表和 `NotificationPluginBootstrap`。`NotificationService` 继续留在 `sso-server`，只使用该模块。
- 新增 `authentication-notification-bridge` 模块（统一桥接）：一个 Bean 同时实现邮箱和短信认证插件的通知发送端口，按 `system_notify_email` / `system_notify_sms` 解析当前启用实例，并通过 `NotificationPluginRegistry` 找到 `UserNotificationPlugin` 发送统一消息。
- 删除 `notification-bridge-core`、`email-code-notification-bridge`、`sms-code-notification-bridge` 以及 `sso-server` 的 `NotificationPortAdapter`。
- 邮箱和短信认证插件新增 `deliveryMode` 配置（`own` / `notification`）：
  - `own` 保持现有独立通道配置和发送行为。
  - `notification` 使用对应通知插件当前启用实例发送，认证源不再保存 SMTP/provider 发送配置。
- 认证插件 schema 新增通用 `visibleWhen` 条件字段能力：隐藏字段不参与必填、不持久化、详情不返回；切换模式时移除不可见字段（包括密钥）。
- 管理端按 `visibleWhen` 渲染条件字段：邮件 notification 模式隐藏 SMTP 连接、认证、发件人与超时字段；短信 notification 模式隐藏 `provider`。短信 `phoneRegion` 与 `messageTemplate` 保留在认证源，因为前者参与本地账号查询前的手机号归一化，后者属于认证消息内容。
- 新增认证错误码 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`，用于通知插件未加载或对应渠道没有启用实例。
- 种子继续使用 `own` 模式，不改变本地邮件 SMTP 与 `data/sms-outbox/` 联调路径。
- 不修改数据库表结构；`deliveryMode` 继续存放在 `auth_plugin_attributes`。
- 不修改 `notification-plugin-*` 实现；通知插件继续通过现有契约发送。
- `authentication-plugin-core` 仅新增 `NOTIFICATION_CHANNEL_NOT_CONFIGURED` 错误定义。

## Capabilities

### New Capabilities

无。本次变更引入的 `notification` 运行时和统一桥接是认证插件复用通知渠道的实现机制，其可观察行为归属于既有邮箱/短信验证码与认证源管理能力。

### Modified Capabilities

- `email-code-authentication-plugin`: 新增 `deliveryMode`、notification 模式、通知启用实例复用、通知失败到认证错误的映射，以及 SMTP 字段的条件显示与条件清理。
- `sms-code-authentication-plugin`: 新增 `deliveryMode`、notification 模式、通知启用实例复用、通知失败映射；`provider` 归通知配置，`phoneRegion` 与 `messageTemplate` 留在认证源。
- `authentication-plugin-spi`: 新增 schema `visibleWhen` 字段格式与语义；明确认证插件不得依赖通知运行时、通知插件契约或实现，统一桥接可以通过 `notification` 运行时解析启用实例并调用 `UserNotificationPlugin`，但不得依赖 `sso-server`。
- `authentication-source-management`: 定义条件字段在创建、更新、详情和密钥清理中的宿主通用行为，不可见字段不提交、不持久化、不返回。

## Impact

- 新增模块：`notification`、`authentication-notification-bridge`。
- 删除模块：`notification-bridge-core`、`email-code-notification-bridge`、`sms-code-notification-bridge`。
- 修改模块：`authentication-plugin-email-code`、`authentication-plugin-sms-code`、`sso-server`、`frontend/admin`。
- 新增或修改 schema：邮箱与短信认证插件 `schema.json` 增加 `deliveryMode` 与 `visibleWhen`。
- 宿主 API：认证源管理接口的配置值校验与详情返回按 `visibleWhen` 变化；公开登录接口、认证源列表和应用实例接口契约不变。
- 错误码：新增 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`；现有 `EMAIL_SEND_FAILED`、`SMS_SEND_FAILED`、`INVALID_EMAIL_ADDRESS`、`INVALID_PHONE_NUMBER` 保持稳定。
- 构建依赖：`notification` 依赖 `notification-plugin-core`；`authentication-notification-bridge` 依赖两个认证插件、`notification`、`notification-plugin-core` 和认证契约，不依赖通知插件实现或 `sso-server`；`sso-server` 继续持有 `NotificationService`、通知设置和管理面。
- 文档：更新 README 与登录流程文档中的邮箱/短信配置说明，区分 `own` 与 `notification` 模式的本地联调路径。

# Proposal

## Why

当前系统只有认证源插件和应用插件两套扩展体系，缺少一个全局、可插拔的通知出口。邮件和短信的发送能力目前分别固化在邮箱/短信验证码认证插件内部，后续业务通知（如系统通知、安全提醒）如果各自实现发送逻辑，会重复配置管理、密钥处理和失败映射，也无法统一管理发送渠道。

本次先建立通知插件框架与管理面，不迁移现有认证源发送逻辑；认证源迁移另开变更。

## What Changes

- 新增 `notification-plugin-core`：通知插件 SPI、注册表、消息/实例视图、异常与错误码、插件引导上下文。
- 新增 `notification-plugin-email`：SMTP 邮件通知插件，支持同一插件下配置多份 SMTP 实例。
- 新增 `notification-plugin-sms`：短信通知插件，v1 只实现 `mock` 发送通道，实例配置保留 `provider` 字段。
- 宿主新增 `notification_plugin_instance` 与 `notification_setting` 表，以及实例仓储、默认通知插件设置和 `NotificationService`。
- 管理面新增通知插件目录、通知源实例 CRUD、列表内启用/禁用、默认通知插件设置和测试发送。
- 前端管理端新增“通知源管理”页，按插件分组展示实例，支持行内启用/禁用、密钥字段和测试弹窗。
- 通知源创建后一律为禁用状态；启用时若同插件已有启用实例则拒绝，不自动让位。
- 默认通知源以插件为单位全局唯一；未传插件 ID 的发送使用默认插件，指定插件时使用该插件当前启用实例。
- 不修改现有认证源、应用插件和公开登录流程。

## Capabilities

### New Capabilities

- `notification-plugin-spi`: 通知插件与宿主之间的构建边界、SPI 契约、插件发现、配置 schema、发送解析与失败映射。
- `notification-source-management`: 通知插件目录、通知源实例配置、创建即禁用、单启用约束、默认插件、测试发送和管理端行为。
- `notification-plugin-email`: SMTP 邮件通知渠道的配置字段、发送行为、密钥保护和失败语义。
- `notification-plugin-sms`: 短信通知渠道的实例 provider 配置、mock 发送、手机号校验和未来真实 provider 的扩展边界。

### Modified Capabilities

无。

## Impact

- 新增 Maven 模块：`notification-plugin-core`、`notification-plugin-email`、`notification-plugin-sms`，并加入根 `pom.xml` 与 `sso-server/pom.xml`。
- 宿主新增表、仓储、服务、错误码和管理 API；管理端新增页面并重新构建静态产物。
- 新增 `META-INF/notification-plugin/<pluginId>/schema.json` 与 Spring Boot 自动装配。
- 不改变现有认证源、应用插件、登录流程和公开 API。
- 后续认证源迁移不在本变更范围内，需单独提案。

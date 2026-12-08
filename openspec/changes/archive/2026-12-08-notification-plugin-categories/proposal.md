# Proposal

## Why

当前通知插件只支持“调用方提供收件人”的消息模型：所有插件共用 `NotificationMessage(recipient, title, content)`，宿主统一要求收件人非空，全局也只有一个默认插件。这导致系统通知（管理员登录、重要配置变更、ServerChan 等固定目的地渠道）无法接入，用户通知和系统通知也会争抢同一个默认源。邮件这类既能通知用户、又能通知管理员的渠道，需要一种明确区分两类通知且不拆分插件的表达方式。

## What Changes

- **BREAKING** 通知插件契约拆为 `UserNotificationPlugin` 与 `SystemNotificationPlugin` 两个能力接口，二者共享 `NotificationPlugin` 元数据接口；插件只实现自己支持的能力，两个都支持就两个都实现。
- **BREAKING** 通知消息分型：`UserNotificationMessage(recipient, title, content)` 的收件人由业务调用方提供；`SystemNotificationMessage(recipient, title, content)` 的收件人来自管理员配置的系统通知默认设置。
- **BREAKING** 发送编排拆为 `sendUser` / `sendSystem` 两条路径，通知类别由调用方决定；插件不支持所请求的类别时返回明确错误。
- **BREAKING** 全局默认拆为两个：用户通知默认插件与系统通知默认插件；系统默认额外保存一个系统通知收件人。
- 邮件插件同时实现用户与系统能力，系统通知使用配置的收件人；短信插件只实现用户能力，未来 ServerChan 只实现系统能力。
- 管理面插件目录返回插件支持的类别及是否需要系统收件人；通知源列表分别展示用户默认与系统默认，并支持独立设置或取消。
- 测试发送按插件能力区分用户/系统；双能力插件需要选择测试类型。
- 注册通知插件时拒绝既不支持用户通知也不支持系统通知的插件。

## Capabilities

### New Capabilities

无。本次变更是在现有通知能力边界内调整契约和默认源模型。

### Modified Capabilities

- `notification-plugin-spi`：插件契约拆分用户/系统能力与消息类型，发送解析按类别使用默认源，新增不支持类别和系统收件人缺失的错误语义，注册时校验插件至少实现一种能力。
- `notification-source-management`：新增用户通知默认与系统通知默认两个独立设置，系统默认保存收件人；插件目录暴露支持类别与收件人需求；列表展示并分别设置两个默认；测试发送按类别区分。
- `notification-plugin-email`：邮件插件同时实现用户与系统能力，系统发送使用系统默认收件人并保持原有 SMTP、密钥和失败语义。
- `notification-plugin-sms`：明确短信插件只实现用户通知能力，不参与系统通知默认选择。

## Impact

- `notification-plugin-core`：新增能力接口、消息类型和类别枚举；调整注册表注册校验。
- `notification-plugin-email` / `notification-plugin-sms`：调整插件实现的接口与发送入口。
- `sso-server`：调整 `NotificationService`、通知设置仓储、管理服务/控制器/DTO 和通知错误码；`notification_setting` 表结构不变，仅替换设置键。
- `frontend/admin`：通知源列表展示两个默认标记，默认设置与测试发送按类别区分，移除按插件标识硬编码收件人提示。
- `notification_plugin_instance` 表不需要增加类别字段；类别由插件实现的能力接口推导。
- 工程尚未发布，直接替换现有契约和设置键，不保留旧默认键或兼容别名。
- 本变更不实现 ServerChan，只准备系统通知能力；同一插件仍保持最多一个启用实例。

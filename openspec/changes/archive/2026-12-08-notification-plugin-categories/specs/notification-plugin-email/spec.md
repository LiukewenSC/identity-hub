# Spec Delta

## MODIFIED Requirements

### Requirement: 邮件通知必须作为独立通知插件注册

系统 SHALL 将邮件通知实现注册为插件标识 `system_notify_email`、展示名称 `Email` 的通知插件。该插件 MUST 同时实现用户通知能力和系统通知能力，且 MUST 仍只注册为一个插件。该插件 MUST 支持同一插件下存在多份 SMTP 实例配置，但发送时 MUST 只使用当前启用的唯一实例。

#### Scenario: 管理面展示邮件插件

- **WHEN** 邮件通知插件模块已被主模块装配
- **THEN** 管理面插件目录 MUST 包含 `system_notify_email`
- **AND** 其展示名称 MUST 为 `Email`

#### Scenario: 邮件插件同时声明两类能力

- **WHEN** 管理面查询邮件插件目录
- **THEN** 该插件 MUST 同时标记为支持用户通知和系统通知
- **AND** 它 MAY 同时成为用户通知默认插件和系统通知默认插件

#### Scenario: 同一插件下有多份 SMTP 配置

- **WHEN** 邮件插件下存在两份 SMTP 实例配置，且只有一份处于启用状态
- **THEN** 邮件发送 MUST 只使用启用实例的 SMTP 配置
- **AND** 禁用实例的配置 MUST NOT 被用于发送

## ADDED Requirements

### Requirement: 邮件系统通知必须使用系统默认收件人

邮件插件作为系统通知插件时 SHALL 使用宿主传入的系统通知默认收件人，沿用当前启用实例的 SMTP、发件人和编码配置，并校验收件人邮箱格式。该收件人 MUST 由管理员配置，MUST NOT 要求业务调用方提供。收件人缺失或格式非法时 MUST 分别返回配置非法和收件人非法错误，MUST NOT 发起 SMTP 连接。

#### Scenario: 使用系统默认收件人发送

- **WHEN** 邮件插件被用作系统通知默认插件且系统通知收件人已配置
- **THEN** 插件 MUST 使用该收件人发送邮件
- **AND** 邮件主题 MUST 等于系统通知标题
- **AND** 邮件正文 MUST 等于系统通知正文，并以 UTF-8 编码

#### Scenario: 系统通知收件人缺失

- **WHEN** 插件收到系统通知消息但收件人为空
- **THEN** 插件 MUST 返回配置非法错误
- **AND** MUST NOT 发起 SMTP 连接

#### Scenario: 系统通知收件人格式非法

- **WHEN** 系统通知收件人不符合邮箱格式
- **THEN** 插件 MUST 返回 `INVALID_NOTIFICATION_RECIPIENT`
- **AND** MUST NOT 发起 SMTP 连接

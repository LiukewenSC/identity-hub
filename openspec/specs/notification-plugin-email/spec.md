# notification-plugin-email Specification

## Purpose

定义 SMTP 邮件通知渠道的配置字段、发送行为、收件人校验、密钥保护和失败语义，使邮件可以作为独立通知插件被管理面配置和发送流程调用。

## Requirements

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

### Requirement: 邮件实例配置必须覆盖 SMTP 连接、认证和发件人字段

邮件实例的配置 schema SHALL 包含 SMTP 主机、端口、SSL、STARTTLS、用户名、密码、超时时间、发件人地址和发件人名称。SMTP 主机、端口和发件人地址 MUST 为必填；用户名和密码 MUST 同时配置或同时留空；密码 MUST 标记为密钥字段且 MUST NOT 提供默认值。

#### Scenario: 合法邮件配置

- **WHEN** 管理员提交包含 SMTP 主机、端口和合法发件人地址的配置
- **THEN** 系统 MUST 接受并持久化该配置
- **AND** 详情 MUST 返回非密钥字段值

#### Scenario: 用户名和密码不匹配

- **WHEN** 管理员只配置 SMTP 用户名或只配置 SMTP 密码
- **THEN** 邮件插件 MUST 判定配置非法
- **AND** MUST NOT 发起 SMTP 连接

#### Scenario: 缺少必填字段

- **WHEN** 配置缺少 SMTP 主机、端口或发件人地址
- **THEN** 管理面 MUST 拒绝保存
- **AND** 错误 MUST 只标识字段和错误类型

### Requirement: 邮件发送必须使用实例配置的 SMTP 连接并以 UTF-8 发送纯文本

邮件插件 SHALL 按实例配置创建 SMTP 连接，使用实例配置的发件人地址和发件人名称，将消息标题作为邮件主题、消息正文作为纯文本正文，并以 UTF-8 编码发送。连接、读取和写入超时 MUST 使用实例配置的超时时间；SSL 与 STARTTLS MUST 按实例配置启用。

#### Scenario: 发送纯文本邮件

- **WHEN** 插件收到合法收件人、标题和正文
- **THEN** 插件 MUST 通过当前实例的 SMTP 配置发送邮件
- **AND** 邮件主题 MUST 等于消息标题
- **AND** 邮件正文 MUST 等于消息正文，并以 UTF-8 编码

#### Scenario: 使用 SSL 或 STARTTLS

- **WHEN** 实例配置启用 SSL 或 STARTTLS
- **THEN** 插件 MUST 在 SMTP 连接中启用对应加密方式
- **AND** MUST NOT 同时忽略实例声明的加密配置

### Requirement: 邮件收件人必须是合法邮箱地址

邮件插件 SHALL 在发送前校验收件人邮箱格式。格式非法时 MUST 返回收件人非法错误，MUST NOT 调用 SMTP 发送通道。

#### Scenario: 合法邮箱地址

- **WHEN** 调用方提供符合邮箱格式的收件人
- **THEN** 插件 MUST 继续执行发送

#### Scenario: 非法邮箱地址

- **WHEN** 调用方提供的收件人为空、缺少 `@` 或包含非法字符
- **THEN** 插件 MUST 返回 `INVALID_NOTIFICATION_RECIPIENT`
- **AND** MUST NOT 发起 SMTP 连接

### Requirement: 邮件发送失败必须映射为统一错误且不泄露 SMTP 细节

邮件插件 SHALL 将 SMTP 连接、认证、超时和发送异常映射为通知发送失败。响应体、异常消息和应用日志 MUST NOT 包含 SMTP 主机、端口、用户名、密码、发件人、收件人、消息正文或提供方原始错误。

#### Scenario: SMTP 认证失败

- **WHEN** SMTP 服务器拒绝实例配置的用户名或密码
- **THEN** 插件 MUST 返回 `NOTIFICATION_SEND_FAILED`
- **AND** 错误与日志 MUST NOT 包含用户名、密码或 SMTP 原始响应

#### Scenario: SMTP 连接超时

- **WHEN** SMTP 连接在实例配置的超时时间内未建立
- **THEN** 插件 MUST 返回 `NOTIFICATION_SEND_FAILED`
- **AND** 错误与日志 MUST NOT 包含 SMTP 主机或收件人地址

### Requirement: 邮件插件必须声明配置 schema

邮件插件 SHALL 在插件 JAR 内提供 `META-INF/notification-plugin/system_notify_email/schema.json`。schema 的 `pluginId` MUST 为 `system_notify_email`，密码字段 MUST 标记为 `secret`，且 MUST NOT 声明默认值。

#### Scenario: 加载邮件 schema

- **WHEN** 宿主管管理面读取邮件插件配置描述
- **THEN** 宿主 MUST 成功解析 schema
- **AND** 管理面 MUST 展示 SMTP 字段和密钥字段状态

#### Scenario: schema 与插件标识不匹配

- **WHEN** schema 的 `pluginId` 不是 `system_notify_email`
- **THEN** 宿主 MUST 拒绝该 schema
- **AND** 管理面 MUST 将邮件插件配置描述标记为非法

### Requirement: 邮件插件不负责模板、HTML、附件和批量发送

v1 的邮件插件 SHALL 只发送调用方提供的纯文本正文。插件 MUST NOT 渲染模板、生成 HTML、添加附件、支持抄送密送或批量收件人。调用方提供的正文 MUST 原样作为邮件正文发送。

#### Scenario: 正文原样发送

- **WHEN** 调用方提供包含换行和普通文本的正文
- **THEN** 邮件正文 MUST 保留调用方提供的文本内容
- **AND** 插件 MUST NOT 替换占位符或套用内置模板

#### Scenario: 请求包含附件或批量收件人

- **WHEN** 调用方希望发送附件或一次发送多个收件人
- **THEN** v1 的邮件插件 MUST NOT 支持该能力
- **AND** 调用方 MUST 通过多次单收件人发送完成

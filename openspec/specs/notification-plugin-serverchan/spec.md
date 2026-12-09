# notification-plugin-serverchan Specification

## Purpose

定义 Server酱 Max（SCMax）系统通知渠道的插件注册形态、实例配置字段、SendKey 校验与专属域名推导、消息映射、HTTP 调用、失败语义和安全边界，使管理员可以按现有通知源模型配置并测试该渠道。

## Requirements

### Requirement: ServerChan 必须作为独立系统通知插件注册

系统 SHALL 将 ServerChan 通知实现注册为插件标识 `system_notify_serverchan`、展示名称 `ServerChan` 的通知插件。该插件 MUST 只实现系统通知能力，MUST NOT 成为用户通知默认插件。该插件 MUST 声明不需要系统通知收件人，并 MUST 允许同一插件下存在多份实例配置，但发送时 MUST 只使用当前启用的唯一实例。

#### Scenario: 管理面展示 ServerChan 插件

- **WHEN** ServerChan 通知插件模块已被主模块装配
- **THEN** 管理面插件目录 MUST 包含 `system_notify_serverchan`
- **AND** 其展示名称 MUST 为 `ServerChan`
- **AND** 该插件 MUST 标记为只支持系统通知

#### Scenario: 声明不需要系统收件人

- **WHEN** 管理面查询 ServerChan 插件的系统收件人需求
- **THEN** 该插件 MUST 声明 `requiresSystemRecipient = false`
- **AND** 管理面 MUST NOT 要求管理员为系统通知默认源填写收件人

#### Scenario: 同一插件下有多份实例

- **WHEN** ServerChan 插件下存在两份 SendKey 实例配置，且只有一份处于启用状态
- **THEN** 发送 MUST 只使用启用实例的 SendKey
- **AND** 禁用实例的 SendKey MUST NOT 被用于发送

### Requirement: ServerChan 实例必须配置 SendKey、标签和超时

ServerChan 实例的配置 schema SHALL 包含必填的 `sendKey`、可选的 `tags` 和可选的 `timeoutMillis`。`sendKey` MUST 标记为密钥字段且 MUST NOT 声明默认值；`timeoutMillis` MUST 限制在 1000 到 60000 毫秒之间，未配置时 MUST 使用默认值。`tags` MUST 为字符串列表，用于给该实例的每条推送附加标签。

#### Scenario: 合法实例配置

- **WHEN** 管理员提交符合 SendKey 格式的密钥、可选标签和合法超时时间
- **THEN** 系统 MUST 接受并持久化该配置
- **AND** 详情 MUST 返回非密钥字段值
- **AND** 详情 MUST 只返回 `sendKey` 的已配置状态

#### Scenario: 缺少 SendKey

- **WHEN** 管理员提交的实例配置缺少 `sendKey`
- **THEN** 管理面 MUST 拒绝保存
- **AND** 错误 MUST 只标识字段和错误类型，MUST NOT 回显配置值

#### Scenario: 超时时间越界

- **WHEN** 管理员提交小于 1000 或大于 60000 的 `timeoutMillis`
- **THEN** 管理面 MUST 拒绝保存
- **AND** MUST NOT 持久化该实例

### Requirement: SendKey 必须校验格式并推导专属推送入口

ServerChan 插件 SHALL 要求 SendKey 匹配 `^scx-[0-9]+-[A-Za-z0-9]{24}$` 且严格区分大小写，并从 SendKey 中的数字段提取 `<uid>`。发送入口 MUST 由 `<uid>` 推导为 `https://<uid>.max.ft07.com/v1/send`，插件 MUST NOT 接受独立配置的推送域名或完整 URL。SendKey 格式非法时 MUST 返回 `INVALID_CONFIG`，MUST NOT 发起任何网络请求。

#### Scenario: 合法 SendKey 推导专属域名

- **WHEN** 实例配置的 SendKey 为 `scx-10001-<24位base62>`
- **THEN** 插件 MUST 向 `https://10001.max.ft07.com/v1/send` 发起请求
- **AND** MUST NOT 使用其他域名或路径

#### Scenario: SendKey 格式非法

- **WHEN** 实例配置的 SendKey 缺少 `scx-` 前缀、缺少 uid、token 长度不符或包含非法字符
- **THEN** 插件 MUST 返回 `INVALID_CONFIG`
- **AND** MUST NOT 发起网络请求
- **AND** 错误信息 MUST NOT 包含 SendKey 或其中的任何片段

### Requirement: 发送必须使用 SCMax 新版接口并映射系统通知

ServerChan 插件 SHALL 使用 `POST` 方法和 `Authorization: Bearer <SendKey>` 请求头调用 SCMax 新版推送接口。请求体 MUST 包含系统通知标题作为 `title`、系统通知正文作为 `desp`，并在实例配置了标签时包含 `tags` 数组。插件 MUST 忽略系统通知消息中的收件人；MUST NOT 渲染模板、改写正文或添加 ActionMotion 按钮。

#### Scenario: 发送系统通知

- **WHEN** 插件收到标题和正文均非空的系统通知消息
- **THEN** 插件 MUST 向当前启用实例推导出的入口发送请求
- **AND** 请求体中的 `title` MUST 等于系统通知标题
- **AND** 请求体中的 `desp` MUST 等于系统通知正文
- **AND** 请求头 MUST 使用 Bearer SendKey 鉴权

#### Scenario: 实例配置了标签

- **WHEN** 实例配置了标签列表
- **THEN** 请求体 MUST 包含与配置一致的 `tags` 数组
- **AND** 未配置标签时请求体 MAY 省略 `tags`

#### Scenario: 收件人字段被忽略

- **WHEN** 系统通知消息携带非空收件人
- **THEN** 插件 MUST NOT 把收件人写入请求体、URL 或日志
- **AND** 发送 MUST 仍使用实例配置的 SendKey

### Requirement: 发送失败必须映射为契约错误且不泄露密钥

ServerChan 插件 SHALL 将远端 `401` 和 `403` 响应映射为 `INVALID_CONFIG`，将其他非 2xx 响应、限流、网络异常和超时映射为 `SEND_FAILED`。v1 MUST NOT 自动重试。响应体、异常消息和应用日志 MUST NOT 包含 SendKey、请求头、消息正文或 SCMax 原始响应体；诊断日志 MAY 记录 HTTP 状态码和 `Retry-After` 头的数值。

#### Scenario: SendKey 被远端拒绝

- **WHEN** SCMax 返回 HTTP `401` 或 `403`
- **THEN** 插件 MUST 返回 `INVALID_CONFIG`
- **AND** 错误与日志 MUST NOT 包含 SendKey 或远端响应体

#### Scenario: 触发限流

- **WHEN** SCMax 返回 HTTP `429`
- **THEN** 插件 MUST 返回 `SEND_FAILED`
- **AND** MUST NOT 自动重试或重复投递
- **AND** 日志 MAY 记录状态码和 `Retry-After` 数值

#### Scenario: 网络超时

- **WHEN** 连接或请求在实例配置的超时时间内未完成
- **THEN** 插件 MUST 返回 `SEND_FAILED`
- **AND** 错误与日志 MUST NOT 包含入口域名、SendKey 或消息正文

#### Scenario: 远端返回其他错误

- **WHEN** SCMax 返回除 `401`、`403` 之外的 4xx 或 5xx 响应
- **THEN** 插件 MUST 返回 `SEND_FAILED`
- **AND** MUST NOT 把远端响应体写入响应或日志

### Requirement: ServerChan 插件必须声明配置 schema

ServerChan 插件 SHALL 在插件 JAR 内提供 `META-INF/notification-plugin/system_notify_serverchan/schema.json`。schema 的 `pluginId` MUST 为 `system_notify_serverchan`，`sendKey` MUST 为必填密钥字段且 MUST NOT 声明默认值，schema MUST 只声明插件实际解释的字段。

#### Scenario: 加载 ServerChan schema

- **WHEN** 管理面读取 ServerChan 插件配置描述
- **THEN** 宿主 MUST 成功解析 schema
- **AND** 管理面 MUST 展示 SendKey、标签和超时字段
- **AND** SendKey MUST 以密钥字段形式展示为已配置或未配置

#### Scenario: schema 与插件标识不匹配

- **WHEN** schema 的 `pluginId` 不是 `system_notify_serverchan`
- **THEN** 宿主 MUST 拒绝该 schema
- **AND** 管理面 MUST 将该插件的配置描述标记为非法

### Requirement: ServerChan 插件不得扩展到用户通知或富媒体能力

v1 的 ServerChan 插件 SHALL 只负责把系统通知标题和正文推送到实例配置的 SendKey。插件 MUST NOT 实现用户通知能力、MUST NOT 支持批量收件人、附件、HTML 正文、ActionMotion 按钮或模板管理，MUST NOT 创建数据库表，MUST NOT 引用宿主领域类型。

#### Scenario: 调用方尝试用户通知

- **WHEN** 调用方通过用户通知路径选择 ServerChan 插件
- **THEN** 宿主 MUST 拒绝发送并返回 `NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED`
- **AND** MUST NOT 调用插件发送

#### Scenario: 插件模块边界

- **WHEN** 检查 ServerChan 插件模块的源码和资源
- **THEN** MUST NOT 包含建表、改表或删表语句
- **AND** MUST NOT 依赖宿主模块或其他插件族的类型

# notification-plugin-sms Specification

## Purpose

定义短信通知渠道的实例 provider 配置、mock 发送行为、手机号校验、密钥保护和未来真实 provider 的扩展边界，使短信可以作为独立通知插件被管理面配置和发送流程调用。

## Requirements

### Requirement: 短信通知必须作为独立通知插件注册

系统 SHALL 将短信通知实现注册为插件标识 `system_notify_sms`、展示名称 `SMS` 的通知插件。该插件 MUST 只实现用户通知能力，MUST NOT 成为系统通知默认插件。该插件 MUST 支持同一插件下存在多份实例配置，但发送时 MUST 只使用当前启用的唯一实例。

#### Scenario: 管理面展示短信插件

- **WHEN** 短信通知插件模块已被主模块装配
- **THEN** 管理面插件目录 MUST 包含 `system_notify_sms`
- **AND** 其展示名称 MUST 为 `SMS`

#### Scenario: 短信插件只声明用户通知能力

- **WHEN** 管理面查询短信插件目录
- **THEN** 该插件 MUST 只标记为支持用户通知
- **AND** 将其设置为系统通知默认插件 MUST 被拒绝并返回 `NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED`

#### Scenario: 同一插件下有多份实例

- **WHEN** 短信插件下存在 mock 和未来真实 provider 的多份实例配置，且只有一份处于启用状态
- **THEN** 短信发送 MUST 只使用启用实例的 provider 配置
- **AND** 禁用实例的配置 MUST NOT 被用于发送

### Requirement: 短信实例必须声明 provider 和手机号区域

短信实例的配置 schema SHALL 包含必填的 `provider` 字段和手机号区域字段。v1 MUST 只接受 `provider=mock`；手机号区域 v1 MUST 只接受 `CN`。未支持的 provider 或区域 MUST 被判定为配置非法，MUST NOT 调用发送通道。

#### Scenario: 合法 mock 配置

- **WHEN** 管理员提交 `provider=mock` 且区域为 `CN` 的短信实例配置
- **THEN** 系统 MUST 接受并持久化该配置

#### Scenario: 未支持的 provider

- **WHEN** 管理员提交 `provider` 为当前版本未支持的值
- **THEN** 短信插件 MUST 判定配置非法
- **AND** MUST NOT 调用发送通道

#### Scenario: 未支持的手机号区域

- **WHEN** 管理员提交 `CN` 以外的手机号区域
- **THEN** 短信插件 MUST 判定配置非法
- **AND** MUST NOT 调用发送通道

### Requirement: mock 通道必须写本地 outbox 且不真实发送

v1 的短信插件 SHALL 通过 mock 通道把通知写入本地 outbox 目录，MUST NOT 发起任何真实短信网络请求。每次发送 MUST 生成一个独立文件，文件内容 MUST 至少包含收件人、正文和发送时间。目录不存在时 MUST 自动创建；写入失败时 MUST 返回 `NOTIFICATION_SEND_FAILED`。

#### Scenario: mock 发送成功

- **WHEN** 管理员使用 mock 实例发起测试发送
- **THEN** 插件 MUST 在本地 outbox 目录写入一个通知文件
- **AND** 文件 MUST 包含收件人、正文和发送时间
- **AND** MUST NOT 发起真实短信网络请求

#### Scenario: outbox 写入失败

- **WHEN** 本地 outbox 目录不可写或文件写入失败
- **THEN** 插件 MUST 返回 `NOTIFICATION_SEND_FAILED`
- **AND** MUST NOT 返回成功状态

### Requirement: 短信收件人必须是中国大陆手机号

短信插件 SHALL 在发送前规范化并校验收件人手机号。插件 MUST 去除空格、连字符和括号，去除 `+86` 或 `86` 国家码前缀，并要求结果为 11 位且匹配 `^1[3-9]\d{9}$`。格式非法时 MUST 返回 `INVALID_NOTIFICATION_RECIPIENT`，MUST NOT 调用发送通道。

#### Scenario: 合法手机号

- **WHEN** 调用方提供带 `+86` 前缀或包含空格的合法中国大陆手机号
- **THEN** 插件 MUST 规范化为 11 位手机号并继续发送

#### Scenario: 非法手机号

- **WHEN** 调用方提供的手机号位数不足、包含非数字字符或号段非法
- **THEN** 插件 MUST 返回 `INVALID_NOTIFICATION_RECIPIENT`
- **AND** MUST NOT 写入 outbox 或调用真实发送通道

### Requirement: 短信发送失败必须映射为统一错误且不泄露提供方细节

短信插件 SHALL 将发送通道异常映射为 `NOTIFICATION_SEND_FAILED`。响应体、异常消息和应用日志 MUST NOT 包含手机号明文、消息正文、provider 密钥或提供方原始错误。

#### Scenario: 发送通道失败

- **WHEN** 发送通道返回错误或抛出异常
- **THEN** 插件 MUST 返回 `NOTIFICATION_SEND_FAILED`
- **AND** 错误与日志 MUST NOT 包含手机号、正文或提供方原始响应

#### Scenario: 配置解析失败

- **WHEN** 实例配置缺少 provider 或包含非法字段
- **THEN** 插件 MUST 返回配置非法错误
- **AND** MUST NOT 调用发送通道

### Requirement: 短信插件必须声明配置 schema

短信插件 SHALL 在插件 JAR 内提供 `META-INF/notification-plugin/system_notify_sms/schema.json`。schema 的 `pluginId` MUST 为 `system_notify_sms`，`provider` MUST 为必填 select 且 v1 只包含 `mock` 选项，密钥字段 MUST NOT 声明默认值。

#### Scenario: 加载短信 schema

- **WHEN** 管理面读取短信插件配置描述
- **THEN** 宿主 MUST 成功解析 schema
- **AND** 管理面 MUST 展示 `provider`、手机号区域和 v1 可用字段

#### Scenario: schema 与插件标识不匹配

- **WHEN** schema 的 `pluginId` 不是 `system_notify_sms`
- **THEN** 宿主 MUST 拒绝该 schema
- **AND** 管理面 MUST 将短信插件配置描述标记为非法

### Requirement: 真实 provider 必须通过插件内部发送策略扩展

短信插件 SHALL 通过插件内部可替换的发送策略隔离具体 provider。新增阿里、腾讯或其他真实 provider 时，MUST 只新增发送策略实现和该 provider 的配置字段，MUST NOT 改变通知插件 SPI、宿主发送 API 或其他通知插件。

#### Scenario: 新增真实 provider

- **WHEN** 后续版本新增阿里云短信 provider
- **THEN** 邮件插件、宿主解析流程和其他通知插件 MUST NOT 需要修改
- **AND** 短信实例 MUST 通过 `provider` 选择对应发送策略

#### Scenario: provider 未实现

- **WHEN** 实例声明的 provider 在当前版本没有对应发送策略
- **THEN** 插件 MUST 拒绝发送并返回配置非法错误
- **AND** MUST NOT 回退到 mock 或其他 provider

### Requirement: 短信插件不负责验证码挑战、限流或模板管理

v1 的短信通知插件 SHALL 只负责把调用方提供的正文发送到调用方提供的手机号。插件 MUST NOT 生成、存储或校验验证码，MUST NOT 实施验证码重发冷却或每日限额，MUST NOT 管理预审核模板。验证码挑战、限流和身份定位仍由认证源插件自行负责。

#### Scenario: 发送普通通知正文

- **WHEN** 调用方提供任意纯文本正文和合法手机号
- **THEN** 插件 MUST 原样发送该正文
- **AND** MUST NOT 生成验证码或创建挑战状态

#### Scenario: 调用方需要验证码登录

- **WHEN** 登录流程需要发送短信验证码
- **THEN** 验证码生成、挑战状态、重发冷却和尝试次数 MUST 由认证源插件处理
- **AND** 通知插件 MUST 只作为可选的传输通道

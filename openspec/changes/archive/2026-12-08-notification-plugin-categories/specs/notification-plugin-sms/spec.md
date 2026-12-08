# Spec Delta

## MODIFIED Requirements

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

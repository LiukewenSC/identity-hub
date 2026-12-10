# Spec Delta

## MODIFIED Requirements

### Requirement: 配置 schema 必须使用宿主可校验的字段描述格式

系统 SHALL 要求 schema 包含 `schemaVersion`、`pluginId` 和 `fields`。`pluginId` MUST 与插件标识一致；`schemaVersion` MUST 为宿主支持的版本；每个字段 MUST 声明唯一的 `key`、`label` 和受支持的 `type`。schema MUST NOT 为 `secret` 字段提供默认值。字段 MAY 声明 `visibleWhen`，其 `key` MUST 引用同一 schema 中更早声明的字段，`equals` MUST 与该字段的类型或选项匹配；无法求值的 `visibleWhen` MUST 使 schema 非法。

#### Scenario: schema 字段格式合法

- **WHEN** 宿主读取包含唯一 key、合法 type、匹配 pluginId 且可选用 `visibleWhen` 的 schema
- **THEN** 宿主 MUST 接受该 schema 并缓存字段描述

#### Scenario: 条件字段引用更早字段

- **WHEN** 字段声明 `visibleWhen`，其 `key` 指向同一 schema 中更早声明的 select 字段，且 `equals` 是该字段的合法选项
- **THEN** 宿主 MUST 接受该条件声明
- **AND** 管理面 MUST 能获得条件字段的描述

#### Scenario: 条件字段引用不存在或更后的字段

- **WHEN** 字段的 `visibleWhen.key` 指向不存在或排在其后的字段
- **THEN** 宿主 MUST 拒绝该 schema
- **AND** 管理面 MUST 将该插件的配置描述标记为非法

#### Scenario: 条件字段 equals 不匹配

- **WHEN** 字段的 `visibleWhen.equals` 不是控制字段的合法类型或选项值
- **THEN** 宿主 MUST 拒绝该 schema
- **AND** 管理面 MUST 将该插件的配置描述标记为非法

#### Scenario: schema 与插件标识不匹配

- **WHEN** schema 的 `pluginId` 与插件标识不一致
- **THEN** 宿主 MUST 拒绝该 schema
- **AND** 管理面 MUST 将该插件的配置描述标记为非法

#### Scenario: secret 字段带默认值

- **WHEN** schema 为 `secret: true` 的字段声明默认值
- **THEN** 宿主 MUST 拒绝该 schema

## ADDED Requirements

### Requirement: 条件字段必须由宿主按 schema 通用求值

宿主 SHALL 仅按字段声明的 `visibleWhen` 通用求值，MUST NOT 写死 `deliveryMode`、SMTP 或 provider 等渠道字段名。条件不成立的字段 MUST 不参与必填校验、MUST NOT 被持久化、MUST NOT 出现在管理详情；字段从可见变为不可见时，其已存储值（包括 secret）MUST 被移除。

#### Scenario: 创建时忽略不可见字段

- **WHEN** 创建请求包含条件不成立的字段值
- **THEN** 宿主 MUST 不把该字段写入实例 attributes
- **AND** 响应 MUST NOT 回显该字段值

#### Scenario: 更新时清理不可见字段

- **WHEN** 更新请求使某字段从可见变为不可见
- **THEN** 宿主 MUST 从已存储 attributes 中移除该字段
- **AND** 密钥字段 MUST 一并移除，不得保留旧密钥

#### Scenario: 详情不返回不可见字段

- **WHEN** 存储中存在条件不成立的字段
- **THEN** 管理详情 MUST NOT 返回该字段值
- **AND** 该字段的密钥状态 MUST NOT 返回

#### Scenario: 宿主按 schema 求值而不解释渠道语义

- **WHEN** 插件把控制字段从 `deliveryMode` 改为其他 key 并更新 schema
- **THEN** 宿主 MUST 按新 schema 求值
- **AND** MUST NOT 需要修改宿主代码或新增渠道字段特判

### Requirement: 认证插件复用通知能力不得直接依赖通知运行时或实现

认证插件 MUST NOT 依赖 `notification`、`notification-plugin-core`、`notification-plugin-email`、`notification-plugin-sms` 或宿主通知服务类型。需要复用通知时，插件 SHALL 定义自己的发送端口，由统一桥接模块实现；桥接模块 MAY 依赖 `notification` 运行时和 `notification-plugin-core`，按通知插件标识解析当前启用实例并调用 `UserNotificationPlugin.send`，MUST NOT 依赖 `sso-server` 或具体通知插件实现。宿主 `NotificationService` 继续负责内部默认/系统通知编排，认证桥接不经过它。

#### Scenario: 认证插件依赖检查

- **WHEN** 检查邮箱或短信认证插件模块的构建依赖
- **THEN** 编译期依赖 MUST NOT 包含通知运行时、通知插件契约、通知插件实现或宿主通知服务类型
- **AND** MUST 只包含认证契约、用户目录契约、共享 identity-hub-core、自身所需库与通用框架库

#### Scenario: 统一桥接依赖检查

- **WHEN** 检查 `authentication-notification-bridge` 模块的构建依赖
- **THEN** 桥接模块 MAY 依赖认证插件、`notification` 运行时、`notification-plugin-core` 和认证契约
- **AND** 认证插件 MUST NOT 依赖桥接模块
- **AND** 桥接模块 MUST NOT 依赖 `sso-server` 或具体通知插件实现

#### Scenario: 桥接按插件标识解析启用实例

- **WHEN** 桥接模块需要发送邮件或短信验证码
- **THEN** 桥接模块 MUST 通过 `notification` 运行时的 resolver 按通知插件标识获取当前启用的唯一实例视图
- **AND** MUST 通过通知插件注册表获取实现 `UserNotificationPlugin` 的插件
- **AND** MUST 直接调用 `UserNotificationPlugin.send`
- **AND** MUST NOT 调用宿主 `NotificationService`

#### Scenario: 通知插件未装配或没有启用实例

- **WHEN** 桥接请求引用的通知插件在当前进程未加载，或该插件没有任何启用实例
- **THEN** 桥接模块 MUST 返回 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`
- **AND** MUST NOT 回退到其他通知插件或认证插件自有发送通道

#### Scenario: 宿主通知服务保持内部编排

- **WHEN** 管理员使用通知测试发送或系统通知默认源发送
- **THEN** 系统 MUST 继续使用 `sso-server` 的 `NotificationService`
- **AND** 该服务 MUST NOT 被认证桥接调用或依赖

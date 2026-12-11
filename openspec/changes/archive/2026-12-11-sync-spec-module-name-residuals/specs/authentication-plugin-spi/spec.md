# Spec Delta

## MODIFIED Requirements

### Requirement: 认证插件复用通知能力不得直接依赖通知运行时或实现

认证插件 MUST NOT 依赖 notification 宿主域的 `identity-hub-notification-api` 与 `identity-hub-notification-impl` 模块、`notification-plugin-core`、`notification-plugin-email`、`notification-plugin-sms` 或宿主通知服务类型。需要复用通知时，插件 SHALL 定义自己的发送端口，由宿主内核 impl 内的验证码通知桥接实现；桥接 SHALL 只依赖 `identity-hub-notification-api` 与 `notification-plugin-core`，按通知插件标识解析当前启用实例并调用 `UserNotificationPlugin.send`，MUST NOT 依赖具体通知插件实现。宿主 `NotificationService` 继续负责内部默认/系统通知编排，认证桥接不经过它。

#### Scenario: 认证插件依赖检查

- **WHEN** 检查邮箱或短信认证插件模块的构建依赖
- **THEN** 编译期依赖 MUST NOT 包含通知宿主域模块、通知插件契约、通知插件实现或宿主通知服务类型
- **AND** MUST 只包含认证契约、共享 identity-hub-core、自身所需库与通用框架库

#### Scenario: 统一桥接依赖检查

- **WHEN** 检查宿主内核 impl 内验证码通知桥接的依赖
- **THEN** 桥接 MAY 依赖认证插件发送端口、`identity-hub-notification-api`、`notification-plugin-core` 和认证契约
- **AND** 认证插件 MUST NOT 依赖桥接
- **AND** 桥接 MUST NOT 依赖具体通知插件实现
- **AND** 仓库 MUST NOT 存在独立的认证通知桥接模块

#### Scenario: 桥接按插件标识解析启用实例

- **WHEN** 桥接需要发送邮件或短信验证码
- **THEN** 桥接 MUST 通过 `identity-hub-notification-api` 的解析能力按通知插件标识获取当前启用的唯一实例视图
- **AND** MUST 通过通知插件注册表获取实现 `UserNotificationPlugin` 的插件
- **AND** MUST 直接调用 `UserNotificationPlugin.send`
- **AND** MUST NOT 调用宿主 `NotificationService`

#### Scenario: 通知插件未装配或没有启用实例

- **WHEN** 桥接请求引用的通知插件在当前进程未加载，或该插件没有任何启用实例
- **THEN** 桥接 MUST 返回 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`
- **AND** MUST NOT 回退到其他通知插件或认证插件自有发送通道

#### Scenario: 宿主通知服务保持内部编排

- **WHEN** 管理员使用通知测试发送或系统通知默认源发送
- **THEN** 系统 MUST 继续使用宿主的 `NotificationService`
- **AND** 该服务 MUST NOT 被认证桥接调用或依赖

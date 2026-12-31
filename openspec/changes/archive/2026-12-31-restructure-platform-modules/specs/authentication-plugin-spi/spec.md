# Spec Delta

## MODIFIED Requirements

### Requirement: 认证源插件必须能在不依赖主模块的前提下构建

系统 SHALL 将认证源插件契约置于独立共享模块，将缓存契约置于平台基础契约模块 `identity-hub-cache-api`。插件模块 MUST NOT 依赖主模块（宿主域、宿主内核、应用端）artifact，MUST NOT 依赖用户目录模块，MUST NOT 引用主模块的领域实体、仓储、服务、配置类或异常类型。插件模块可以使用通用框架库完成装配、数据访问与协议交互，但 MUST NOT 借此承载宿主的登录流程编排。

#### Scenario: 插件模块声明最小依赖

- **WHEN** 检查任一认证源插件模块的构建依赖
- **THEN** 其编译期依赖 MUST 只包含认证契约模块、共享 `identity-hub-core` 模块、经插件契约模块暴露或白名单显式声明的平台基础契约 api（当前为 `identity-hub-cache-api` 与密码插件显式依赖的 `identity-hub-crypto-api`）、协议自身所需的库与通用框架库
- **AND** MUST NOT 出现主模块、用户目录模块或任何 `*-impl` 实现模块 artifact
- **AND** 插件源码 MUST NOT 引用主模块或用户目录模块的任何类型

#### Scenario: 主模块内部类型变更不影响插件

- **WHEN** 主模块重命名或调整其内部领域实体、仓储或服务
- **THEN** 已存在的认证源插件 MUST 无需修改源码即可重新编译通过

### Requirement: 认证插件复用通知能力不得直接依赖通知运行时或实现

认证插件 MUST NOT 依赖 notification 宿主域的 `identity-hub-notification-api` 与 `identity-hub-notification-impl` 模块、`notification-plugin-core`、`notification-plugin-email`、`notification-plugin-sms` 或宿主通知服务类型。需要复用通知时，插件 SHALL 定义自己的发送端口，由宿主内核 impl 内的验证码通知桥接实现；桥接 SHALL 只依赖 `identity-hub-notification-api` 与 `notification-plugin-core`，按通知插件标识解析当前启用实例并调用 `UserNotificationPlugin.send`，MUST NOT 依赖具体通知插件实现。宿主 `NotificationService` 继续负责内部默认/系统通知编排，认证桥接不经过它。

#### Scenario: 认证插件依赖检查

- **WHEN** 检查邮箱或短信认证插件模块的构建依赖
- **THEN** 编译期依赖 MUST NOT 包含通知宿主域模块、通知插件契约、通知插件实现或宿主通知服务类型
- **AND** MUST 只包含认证契约、共享 `identity-hub-core`、平台基础契约 api（经插件契约模块暴露的 `identity-hub-cache-api` 与白名单声明）、自身所需库与通用框架库
- **AND** MUST NOT 出现任何 `*-impl` 实现模块 artifact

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

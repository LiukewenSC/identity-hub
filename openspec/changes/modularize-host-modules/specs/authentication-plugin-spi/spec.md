# Spec Delta

## MODIFIED Requirements

### Requirement: 认证源插件必须能在不依赖主模块的前提下构建

系统 SHALL 将认证源插件契约与缓存契约（共享 identity-hub-core）置于独立共享模块。插件模块 MUST NOT 依赖主模块（宿主域、宿主内核、应用端）artifact，MUST NOT 依赖用户目录模块，MUST NOT 引用主模块的领域实体、仓储、服务、配置类或异常类型。插件模块可以使用通用框架库完成装配、数据访问与协议交互，但 MUST NOT 借此承载宿主的登录流程编排。

#### Scenario: 插件模块声明最小依赖

- **WHEN** 检查任一认证源插件模块的构建依赖
- **THEN** 其编译期依赖 MUST 只包含认证契约模块、共享 identity-hub-core 模块、协议自身所需的库与通用框架库
- **AND** MUST NOT 出现主模块或用户目录模块 artifact
- **AND** 插件源码 MUST NOT 引用主模块或用户目录模块的任何类型

#### Scenario: 主模块内部类型变更不影响插件

- **WHEN** 主模块重命名或调整其内部领域实体、仓储或服务
- **THEN** 已存在的认证源插件 MUST 无需修改源码即可重新编译通过

### Requirement: 跨边界数据必须以中立契约类型交付

系统 SHALL 以契约模块定义的中立类型向插件传递认证源实例与认证轨迹信息，并以契约定义的宿主回调类型向插件交付本地账号视图。认证产出的账号引用 MUST NOT 包含口令散列或账号状态；回调交付的账号视图 MUST NOT 包含口令散列，但 MAY 包含账号状态供认证插件判断。密码哈希 MUST NOT 进入任何插件可见类型（账号引用、账号视图、认证结果或轨迹视图），口令校验 MUST 由宿主回调完成。

#### Scenario: 插件收到的账号引用不含口令材料

- **WHEN** 插件把认证主体返回给宿主
- **THEN** 返回给宿主的账号引用 MUST 包含用户数字 ID、工号、用户名和显示名
- **AND** MUST NOT 含口令散列、锁定或归档等账号状态字段

#### Scenario: 用户目录查询视图不含口令材料

- **WHEN** 密码或验证码插件通过宿主回调查询本地用户
- **THEN** 回调交付的账号视图 MAY 返回启用、锁定和归档状态
- **AND** MUST NOT 包含口令散列
- **AND** 插件 MUST NOT 能通过账号视图或任何回调读取密码哈希

#### Scenario: 插件收到的轨迹视图不含认证结果

- **WHEN** 宿主将认证轨迹交给插件用于协议求值
- **THEN** 该视图 MUST NOT 提供身份回填字段或其写入口
- **AND** 插件 MUST 无法通过该视图读取上一条认证产生的身份

#### Scenario: 认证结果不再携带 UUID

- **WHEN** 插件返回认证成功结果
- **THEN** 结果 MUST 包含数字用户 ID 和工号
- **AND** MUST NOT 包含旧的用户 UUID 字段

### Requirement: 插件必须通过用户目录获取账号并自行校验凭据

系统 SHALL 通过认证契约模块定义的宿主回调向插件提供本地账号查询（按用户名、邮箱、手机号等）与账号状态；密码口令的校验 SHALL 由宿主回调完成，插件 MUST NOT 读取密码哈希或在插件内比对口令。宿主 MUST NOT 向插件暴露用户目录契约类型。协议主体到本地账号的映射字段选择 MUST 保留在宿主侧，MUST NOT 作为插件可见配置。

#### Scenario: 密码插件获取用户与凭据

- **WHEN** 密码插件需要校验用户名和密码
- **THEN** 插件 MUST 通过宿主回调按用户名查询用户并获得账号状态
- **AND** MUST 通过宿主回调提交口令完成校验
- **AND** MUST NOT 读取密码哈希或在插件内完成密码比对

#### Scenario: 插件以协议主体换取本地账号

- **WHEN** 跳转型插件将协议主体交给宿主的账号解析能力
- **THEN** 宿主 MUST 按该认证源实例配置的映射字段定位本地账号
- **AND** 映射字段 MUST 来自 `employeeNo`、`username`、`email` 或 `phone`
- **AND** 命中时 MUST 返回包含数字用户 ID 和工号的账号引用，未命中时 MUST 返回空结果而不是自动建号

#### Scenario: 插件读取宿主运行时参数

- **WHEN** 插件需要认证轨迹有效期等宿主参数
- **THEN** 宿主 MUST 通过契约提供该参数
- **AND** 插件 MUST NOT 直接读取主模块配置类

### Requirement: 认证插件复用通知能力不得直接依赖通知运行时或实现

认证插件 MUST NOT 依赖 `identity-hub-notification` 宿主域模块、`notification-plugin-core`、`notification-plugin-email`、`notification-plugin-sms` 或宿主通知服务类型。需要复用通知时，插件 SHALL 定义自己的发送端口，由宿主内核 impl 内的验证码通知桥接实现；桥接 SHALL 只依赖 notification 宿主域 api 与 `notification-plugin-core`，按通知插件标识解析当前启用实例并调用 `UserNotificationPlugin.send`，MUST NOT 依赖具体通知插件实现。宿主 `NotificationService` 继续负责内部默认/系统通知编排，认证桥接不经过它。

#### Scenario: 认证插件依赖检查

- **WHEN** 检查邮箱或短信认证插件模块的构建依赖
- **THEN** 编译期依赖 MUST NOT 包含通知宿主域模块、通知插件契约、通知插件实现或宿主通知服务类型
- **AND** MUST 只包含认证契约、共享 identity-hub-core、自身所需库与通用框架库

#### Scenario: 统一桥接依赖检查

- **WHEN** 检查宿主内核 impl 内验证码通知桥接的依赖
- **THEN** 桥接 MAY 依赖认证插件发送端口、notification 宿主域 api、`notification-plugin-core` 和认证契约
- **AND** 认证插件 MUST NOT 依赖桥接
- **AND** 桥接 MUST NOT 依赖具体通知插件实现
- **AND** 仓库 MUST NOT 存在独立的认证通知桥接模块

#### Scenario: 桥接按插件标识解析启用实例

- **WHEN** 桥接需要发送邮件或短信验证码
- **THEN** 桥接 MUST 通过 notification 宿主域 api 的解析能力按通知插件标识获取当前启用的唯一实例视图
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

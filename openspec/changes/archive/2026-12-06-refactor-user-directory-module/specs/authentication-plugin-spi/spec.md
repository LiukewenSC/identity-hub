# Spec Delta

## MODIFIED Requirements

### Requirement: 认证源插件必须能在不依赖主模块的前提下构建

系统 SHALL 将认证源插件契约与用户目录契约置于独立共享模块。插件模块 MUST NOT 依赖主模块 artifact，MUST NOT 引用主模块的领域实体、仓储、服务、配置类或异常类型。插件模块可以使用通用框架库完成装配、数据访问与协议交互，但 MUST NOT 借此承载宿主的登录流程编排。

#### Scenario: 插件模块声明最小依赖

- **WHEN** 检查任一认证源插件模块的构建依赖
- **THEN** 其编译期依赖 MUST 只包含认证契约模块、用户目录契约模块、协议自身所需的库与通用框架库
- **AND** MUST NOT 出现主模块 artifact
- **AND** 插件源码 MUST NOT 引用主模块的任何类型

#### Scenario: 主模块内部类型变更不影响插件

- **WHEN** 主模块重命名或调整其内部领域实体、仓储或服务
- **THEN** 已存在的认证源插件 MUST 无需修改源码即可重新编译通过

### Requirement: 跨边界数据必须以中立契约类型交付

系统 SHALL 以契约模块定义的中立类型向插件传递认证源实例与认证轨迹信息。认证产出的账号引用 MUST NOT 包含口令散列或账号状态；用户目录查询视图 MUST NOT 包含口令散列，但 MAY 包含账号状态供认证插件判断。密码哈希只能通过独立的密码凭据接口读取，且 MUST NOT 进入通用账号引用、认证结果或轨迹视图。

#### Scenario: 插件收到的账号引用不含口令材料

- **WHEN** 插件把认证主体返回给宿主
- **THEN** 返回给宿主的账号引用 MUST 只含用户 UUID、用户名和显示名
- **AND** MUST NOT 含口令散列、锁定或归档等账号状态字段

#### Scenario: 用户目录查询视图不含口令材料

- **WHEN** 密码插件通过用户目录查询本地账号
- **THEN** 用户视图 MAY 返回启用、锁定和归档状态
- **AND** MUST NOT 包含口令散列

#### Scenario: 插件收到的轨迹视图不含认证结果

- **WHEN** 宿主将认证轨迹交给插件用于协议求值
- **THEN** 该视图 MUST NOT 提供身份回填字段或其写入口
- **AND** 插件 MUST 无法通过该视图读取上一条认证产生的身份

## REMOVED Requirements

### Requirement: 插件必须通过宿主回调能力获取账号与凭据校验服务

**Reason**: 密码校验从宿主回调迁移到密码插件，宿主不再提供等价的凭据校验服务；本地账号查询改由 `user-directory` 提供。

**Migration**: 使用 `UserDirectory` 查询账号，使用 `PasswordCredentialStore` 读取密码哈希；删除 `PasswordValidationService` 与 `PasswordValidateResult`。

## ADDED Requirements

### Requirement: 插件必须通过用户目录获取账号并自行校验凭据

系统 SHALL 通过用户目录契约向插件提供本地账号查询与账号状态，并要求密码插件通过独立的密码凭据接口读取密码哈希并自行完成校验。宿主 MUST NOT 提供等价的密码校验服务。协议主体到本地账号的映射字段选择 MUST 保留在宿主侧，MUST NOT 作为插件可见配置。

#### Scenario: 密码插件获取用户与凭据

- **WHEN** 密码插件需要校验用户名和密码
- **THEN** 插件 MUST 通过用户目录按用户名查询用户
- **AND** MUST 通过密码凭据接口按用户 UUID 读取密码哈希
- **AND** MUST 在插件内完成密码比对

#### Scenario: 插件以协议主体换取本地账号

- **WHEN** 跳转型插件将协议主体交给宿主的账号解析能力
- **THEN** 宿主 MUST 按该认证源实例配置的映射字段定位本地账号
- **AND** 命中时 MUST 返回账号引用，未命中时 MUST 返回空结果而不是自动建号

#### Scenario: 插件读取宿主运行时参数

- **WHEN** 插件需要认证轨迹有效期等宿主参数
- **THEN** 宿主 MUST 通过契约提供该参数
- **AND** 插件 MUST NOT 直接读取主模块配置类

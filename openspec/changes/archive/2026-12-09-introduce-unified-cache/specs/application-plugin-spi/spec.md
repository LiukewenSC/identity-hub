# Spec Delta

## MODIFIED Requirements

### Requirement: 应用插件必须能在不依赖主模块的前提下构建

系统 SHALL 将应用插件契约与缓存契约置于独立共享模块。应用插件模块 MUST NOT 依赖主模块 artifact，MUST NOT 引用主模块的领域实体、仓储、服务、配置类或异常类型。插件可以使用通用框架库完成装配、HTTP 端点、数据访问与协议交互，但 MUST NOT 借此承载宿主的登录状态机、会话建立或登录态持久化。

#### Scenario: 插件模块声明最小依赖

- **WHEN** 检查任一应用插件模块的构建依赖
- **THEN** 其编译期依赖 MUST 只包含应用契约模块、共享 identity-hub-core 模块、协议自身所需的库与通用框架库
- **AND** MUST NOT 出现主模块 artifact
- **AND** 插件源码 MUST NOT 引用主模块的任何类型

#### Scenario: 主模块内部类型变更不影响插件

- **WHEN** 主模块重命名或调整其内部领域实体、仓储或登录服务
- **THEN** 已存在的应用插件 MUST 无需修改源码即可重新编译通过

## REMOVED Requirements

### Requirement: 插件私有应用协议状态必须由插件管理并与宿主事务对齐

**Reason**: 授权码、access token 与协议上下文统一迁入缓存后，应用插件不再通过宿主数据源自建私有状态表，也不再把写入与宿主登录完成绑定在同一数据库事务中。

**Migration**: 使用 `ApplicationPluginBootstrap.cacheFor(pluginId, version)` 获取 scoped cache；授权码等一次性状态使用 `getAndDelete`，token 等状态设置 TTL；宿主登录态 CAS 失败时残留状态由 TTL 清理，用户重新发起授权。SAML 签名密钥等持久材料继续使用宿主提供的持久存储。

## ADDED Requirements

### Requirement: 应用插件私有协议状态必须通过宿主提供的 scoped cache 管理

系统 SHALL 通过 `ApplicationPluginBootstrap.cacheFor(pluginId, version)` 向应用插件提供只作用于该插件命名空间的缓存视图。授权码、access token 与协议上下文等短期状态 MUST 存储在 scoped cache 中并设置有效期；一次性消费 MUST 使用 `getAndDelete` 或 CAS。插件 MUST NOT 为这些短期状态自建数据库表或依赖宿主事务回滚。SAML 签名密钥等持久密钥材料 MUST NOT 存入缓存，MUST 继续使用宿主提供的持久存储。

#### Scenario: 授权码通过 scoped cache 签发与消费

- **WHEN** 登录完成时应用插件签发一次性授权码
- **THEN** 授权码 MUST 写入该插件的 scoped cache 并设置短 TTL
- **AND** token 端点 MUST 使用 `getAndDelete` 消费，重复兑换 MUST 失败

#### Scenario: access token 使用 TTL 失效

- **WHEN** 应用插件签发 access token
- **THEN** token MUST 写入 scoped cache 并设置有效期
- **AND** 超过有效期的 token MUST 无法用于 userinfo 查询

#### Scenario: 宿主登录提交失败不要求插件状态回滚

- **WHEN** 插件已签发授权码或写入协议上下文，而宿主随后的登录态 CAS 失败
- **THEN** 系统 MUST NOT 依赖数据库事务回滚删除插件状态
- **AND** 残留状态 MUST 由 TTL 清理
- **AND** 客户端 MUST 能重新发起授权

#### Scenario: 插件命名空间隔离

- **WHEN** 两个应用插件分别写入授权码或协议上下文
- **THEN** 实际 key MUST 包含各自的插件标识
- **AND** 一个插件 MUST NOT 读取或覆盖另一个插件的状态

#### Scenario: 持久签名密钥不得进入缓存

- **WHEN** 应用插件需要保存 SAML 签名私钥等持久密钥材料
- **THEN** 该材料 MUST 使用宿主提供的持久存储
- **AND** MUST NOT 写入统一缓存
- **AND** 缓存清空或重启 MUST NOT 改变已发布的签名证书

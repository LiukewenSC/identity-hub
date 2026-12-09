# Spec Delta

## MODIFIED Requirements

### Requirement: 应用插件必须能在不依赖主模块的前提下构建

系统 SHALL 将应用插件契约与缓存契约置于独立共享模块。应用插件模块 MUST NOT 依赖主模块 artifact，MUST NOT 引用主模块的领域实体、仓储、服务、配置类或异常类型。插件可以使用通用框架库完成装配、HTTP 端点与协议交互，但 MUST NOT 直接访问数据库（JDBC、DataSource、SQL 或数据库表），MUST NOT 借此承载宿主的登录状态机、会话建立或登录态持久化。

#### Scenario: 插件模块声明最小依赖

- **WHEN** 检查任一应用插件模块的构建依赖
- **THEN** 其编译期依赖 MUST 只包含应用契约模块、共享 identity-hub-core 模块、协议自身所需的库与通用装配/HTTP 框架
- **AND** MUST NOT 出现主模块 artifact
- **AND** 插件源码 MUST NOT 引用主模块的任何类型
- **AND** MUST NOT 声明 JDBC 驱动、连接池或直接数据库访问依赖

#### Scenario: 主模块内部类型变更不影响插件

- **WHEN** 主模块重命名或调整其内部领域实体、仓储或登录服务
- **THEN** 已存在的应用插件 MUST 无需修改源码即可重新编译通过

### Requirement: 应用插件私有协议状态必须通过宿主提供的 scoped cache 管理

系统 SHALL 通过 `ApplicationPluginBootstrap.cacheFor(pluginId, version)` 向应用插件提供只作用于该插件命名空间的缓存视图。授权码、access token 与协议上下文等短期状态 MUST 存储到 scoped cache 中并设置有效期；一次性消费 MUST 使用 `getAndDelete` 或 CAS。插件 MUST NOT 为这些短期状态自建数据库表或依赖宿主事务回滚。SAML 签名密钥等持久材料 MUST NOT 存入缓存，MUST 通过宿主提供的 `ApplicationPluginStateStore` 持久化；持久表结构 MUST 由宿主中央 `schema.sql` 拥有，插件 MUST NOT 直接访问数据库。

#### Scenario: 授权码通过 scoped cache 签发与消费

- **WHEN** 登录完成时应用插件签发一次性授权码
- **THEN** 授权码 MUST 写入该插件的 scoped cache 并设置短 TTL
- **AND** token 端点 MUST 使用 `getAndDelete` 消费，重复兑换 MUST 失败

#### Scenario: access token 使用 TTL 失效

- **WHEN** 应用插件签发 access token
- **THEN** token MUST 写入该插件的 scoped cache 并设置有效期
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
- **THEN** 该材料 MUST 通过 `ApplicationPluginStateStore` 持久化
- **AND** MUST NOT 写入统一缓存
- **AND** MUST NOT 使用 JDBC 或 `DataSource` 直接读写数据库
- **AND** 缓存清空或重启 MUST NOT 改变已发布的签名证书

#### Scenario: 插件不得创建持久表

- **WHEN** 检查应用插件模块的源码和资源
- **THEN** MUST NOT 包含建表、改表或删表语句
- **AND** 持久表结构 MUST 由宿主中央 `schema.sql` 创建
- **AND** 插件 MUST 只通过 `ApplicationPluginStateStore` 读写持久状态

## ADDED Requirements

### Requirement: 持久插件状态必须通过宿主状态存储管理

系统 SHALL 通过 `ApplicationPluginStateStore` 向应用插件提供持久状态读写能力，状态 MUST 以 `pluginId + scope + stateKey` 隔离。宿主 MUST 以中央 `plugin_state` 表实现该契约，状态值对宿主 MUST 保持不透明；插件 MUST NOT 依赖自有数据库表、直接执行 SQL 或通过 `ApplicationPluginBootstrap` 获取 `DataSource`。不同协议或用途 MUST 使用不同的 `stateKey`，MUST NOT 共用私钥材料。

#### Scenario: 并发首次生成只产生一个值

- **WHEN** 两个应用实例同时为同一 `pluginId + scope + stateKey` 生成持久状态
- **THEN** `putIfAbsent` MUST 只允许一个写入成功
- **AND** 未写入成功的实例 MUST 读取并使用已获胜的值
- **AND** 两个实例最终 MUST 得到相同状态

#### Scenario: 插件之间状态隔离

- **WHEN** 两个应用插件使用相同的 `scope` 和 `stateKey`
- **THEN** 状态 MUST 按 `pluginId` 分开存储
- **AND** 一个插件 MUST NOT 读取或覆盖另一个插件的状态

#### Scenario: 作用域隔离

- **WHEN** 同一插件分别以 `global` 和 `tenant:<id>` 作用域读写同一个 `stateKey`
- **THEN** 两个作用域 MUST 分开存储
- **AND** 一个作用域的值 MUST NOT 出现在另一个作用域

#### Scenario: 状态值对宿主不透明

- **WHEN** 插件写入任意字符串状态值
- **THEN** 宿主 MUST 原样保存并返回该值
- **AND** MUST NOT 解析其中的协议语义

#### Scenario: 协议签名密钥不得共用

- **WHEN** SAML 与 OIDC 都需要签名密钥
- **THEN** 两者 MUST 使用不同的 `stateKey` 或用途标识
- **AND** 一个协议的私钥 MUST NOT 用于另一个协议的签名

# Spec Delta

## MODIFIED Requirements

### Requirement: 应用插件私有协议状态必须通过宿主提供的 scoped cache 管理

系统 SHALL 通过 `ApplicationPluginBootstrap.cacheFor(pluginId, version)` 向应用插件提供只作用于该插件命名空间的缓存视图。授权码、access token 与协议上下文等短期状态 MUST 存储在 scoped cache 中并设置有效期；一次性消费 MUST 使用 `getAndDelete` 或 CAS。插件 MUST NOT 为这些短期状态自建数据库表或依赖宿主事务回滚。SAML 签名密钥等持久密钥材料 MUST NOT 存入缓存，MUST 使用宿主提供的持久存储；持久表结构 MUST 由宿主中央 `schema.sql` 拥有。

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

#### Scenario: 插件不得创建持久表

- **WHEN** 检查应用插件模块的源码和资源
- **THEN** MUST NOT 包含建表、改表或删表语句
- **AND** `saml_idp_signing_key` 等持久表 MUST 由宿主中央 `schema.sql` 创建
- **AND** 插件 MUST 只读写宿主拥有的表

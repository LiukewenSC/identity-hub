# Proposal

## Why

当前把大量短生命周期、非业务的状态放在关系库里：`login_state`、`login_state_binding`、`auth_trace`、`login_session`、OAuth2 授权码/access token、OIDC/SAML 协议上下文、邮箱/短信验证码挑战。它们有 TTL、一次性消费、原子状态迁移的语义，却依赖数据库表、外键、条件 UPDATE 和事务回滚来保证正确性。结果是：

- 过期数据只被查询条件隐藏，没有清理机制，持续堆积。
- 插件为了保存私有状态必须自己建表、依赖宿主 `DataSource`，插件与宿主数据库和事务边界强耦合。
- 登录状态、会话、授权码无法在多实例间共享，水平扩展只能靠粘性会话。
- 数据库承担了缓存的职责，业务数据和流程状态混在一起。

现在需要把流程状态统一到缓存抽象下：开发/测试用内存，生产用 Redis；数据库只保留业务数据。

## What Changes

- 新增 `identity-hub-core` 模块，只放缓存 SPI：`Cache`、`CacheEntry`、`CacheException`，不依赖 Spring、Jackson 或具体实现。
- 在 `sso-server` 实现 `InMemoryCache` 与 `RedisCache`，通过配置文件 `identity-hub.cache.provider: memory | redis` 选择；不做数据库缓存实现。
- 宿主流程状态迁入缓存：`login_state`、`login_state_binding`、`auth_trace`、`login_session`；使用绝对过期时间、revision CAS、单键提交点、`authEpoch` 失效旧轨迹。删除对应表与 JDBC 仓储，`@Transactional` 不再是流程状态的正确性边界。
- 增加按用户 ID（当前为数字 ID）的会话批量失效：用户禁用/锁定/归档时写入撤销时间戳，读取会话时比较创建时间；不依赖全量扫描或用户→会话索引。
- `InMemoryCache` 也做序列化/反序列化以保证值隔离，并设置安全容量上限；达到上限时拒绝新写入并告警，不做 LRU 淘汰。
- 插件私有状态迁入宿主提供的 scoped cache：OIDC/SAML 协议上下文、邮箱/短信验证码 challenge 与限流计数器、OAuth2/OIDC 授权码与 access token。插件不再为这些状态建表；`PluginBootstrap`/`ApplicationPluginBootstrap` 增加 `cacheFor(pluginId, version)`。
- 保留 `PluginBootstrap.dataSource()` 给 SAML 签名密钥等持久数据，缓存只承载可丢失的流程状态。
- **BREAKING**：删除旧的流程状态表、JDBC 仓储和插件建表逻辑；不保留旧数据迁移（工程未发布）。
- **BREAKING**：插件私有状态不再与宿主事务共享回滚边界；重放保护由宿主认证轨迹/登录态 CAS 承担，失败按 fail-closed + TTL 清理处理。
- 新增缓存契约测试（memory + Redis Testcontainers）、并发 CAS/`getAndDelete`/`increment` 测试，并把原事务回滚测试改为重放/幂等测试。

## Capabilities

### New Capabilities

- `cache-abstraction`: 统一缓存 SPI、key 命名空间与版本、provider 配置、memory/Redis 实现、TTL、值隔离、容量保护与原子操作契约。
- `login-flow-state`: 宿主登录态/认证轨迹/登录会话/浏览器绑定的缓存生命周期、单键提交点、绝对过期、`authEpoch`、会话批量失效与 fail-closed 行为。

### Modified Capabilities

- `authentication-plugin-spi`: 插件构建依赖纳入共享 `identity-hub-core` 模块；插件私有状态改用宿主 scoped cache；移除与宿主事务共享/回滚的要求。
- `application-plugin-spi`: 插件构建依赖纳入共享 `identity-hub-core` 模块；应用插件授权码/令牌等私有状态改用 scoped cache；移除宿主事务对齐要求；明确签名密钥等持久数据不走缓存。
- `oidc-authentication-plugin`: 协议上下文存储、一次性消费与回滚语义改为缓存 TTL + 轨迹状态权威。
- `saml-authentication-plugin`: 协议上下文一次性消费与事务回滚要求改为缓存 TTL + 轨迹状态权威。
- `runtime-baseline`: 调整“事务边界不变”的表述，改为阶段语义不变、流程状态由单键 CAS 保证。

## Impact

- 新增 `identity-hub-core` 模块；`authentication-plugin-core`、`application-plugin-core` 依赖 `identity-hub-core`；通知插件不引用缓存，保持现状。
- `sso-server` 新增 `InMemoryCache`、`RedisCache`、provider 配置、`PrefixedCache`；新增 Redis 客户端依赖（仅生产/契约测试使用）。
- 删除 `login_state`、`login_state_binding`、`auth_trace`、`login_session`、OAuth2/OIDC/SAML/验证码插件私有表及对应 JDBC 仓储/建表代码。
- 修改 `LoginStateResolver`、`LoginServiceImpl`、`AuthenticationCompletionService`、`LoginFlowEngine`、`LoginStateBindingService`、`SessionCookieManager`、`UserAdminService` 相关调用；`LoginState` 增加 `authEpoch`，传递 revision；`UserAdminTransactionTest` 改为撤销优先语义。
- 修改 OIDC/SAML/邮箱/短信认证插件与 OAuth2/OIDC 应用插件的存储调用；保留 SAML 签名密钥的持久存储。
- 测试：新增缓存契约测试、并发测试、fail-closed/重放测试；移除依赖 SQLite 流程状态表的集成测试。
- 配置：`application.yml` 增加 `identity-hub.cache.*`；生产 profile 使用 Redis；生产禁止 memory。

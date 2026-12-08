# Tasks

## 1. identity-hub-core 缓存 SPI

- [x] 1.1 新建 `identity-hub-core` Maven 模块，加入根 `pom.xml`，包名使用 `com.cu.sso.core.cache`；验证：`mvn -q -pl identity-hub-core compile` 通过，模块出现在 reactor 中。
- [x] 1.2 定义 `Cache`、`CacheEntry`、`CacheException`，只依赖 JDK，按注释规范补齐类级与方法级 Javadoc；验证：`mvn -q -pl identity-hub-core verify` 通过，Checkstyle 无告警。
- [x] 1.3 让 `authentication-plugin-core`、`application-plugin-core` 依赖 `identity-hub-core`；通知插件没有缓存状态，不引入该依赖；验证：相关模块 `mvn -q -pl <module> compile` 通过。
- [x] 1.4 增加架构测试，断言 `identity-hub-core` 不引用 Spring、Jackson、Redis 或主模块类型；验证：架构测试通过。

## 2. InMemoryCache 与契约测试

- [x] 2.1 实现 `InMemoryCache` 的 `get`/`put`/`replace`/`delete`/`getAndDelete`/`putIfAbsent`/`increment`/`expireAt`，使用绝对过期时间与 revision；验证：单元测试覆盖每个操作及 TTL 边界。
- [x] 2.2 实现惰性过期与后台定时清理，确保长期运行不堆积过期条目；验证：短 TTL 测试在清理周期后看不到过期条目。
- [x] 2.3 建立可复用的 `CacheContractTest`，先对 `InMemoryCache` 运行；验证：TTL、CAS、`getAndDelete`、`putIfAbsent`、`increment` 全部通过。
- [x] 2.4 增加并发契约测试：同一 key 并发 `getAndDelete` 只有一个成功、相同 revision 的 CAS 只有一个赢家、`increment` 结果精确；验证：测试稳定重复通过。
- [x] 2.5 增加“无容量淘汰”测试：写入超过普通 LRU 阈值的未过期条目后，原有流程状态仍可读取；验证：测试通过。
- [x] 2.6 保证值隔离：`InMemoryCache` 读写经过序列化/反序列化，不返回共享可变对象；验证：修改读取到的 `LoginState`/session 不影响缓存，两个读取者互不影响。
- [x] 2.7 增加 `identity-hub.cache.memory.max-entries` 上限：达到上限时拒绝新写入并告警，不淘汰未过期条目；验证：容量测试通过。

## 3. RedisCache、provider 配置与 key 作用域

- [x] 3.1 增加 `identity-hub.cache.provider` 枚举与校验，缺失或非法值启动失败；生产 profile 下 `memory` 拒绝启动；补充 `identity-hub.cache.memory.max-entries` 配置；验证：配置测试覆盖合法/非法/生产 memory/容量上限四种情况。
- [x] 3.2 在 `sso-server` 增加 Redis 客户端依赖并实现 `RedisCache`：JSON 序列化、绝对 TTL、`GETDEL`/Lua 的 `getAndDelete`、revision CAS、`putIfAbsent`、`increment`；验证：Redis 契约测试通过（本地 Redis `LocalRedisCacheTest` 15 项通过；Testcontainers 版本保留给 CI）。
- [x] 3.3 实现 `PrefixedCache`：拼接 `ih:<domain>:<component>:<tenant>:<version>:`，校验业务 key 字符集、子段与长度，拒绝以 `:` 开头、空段、控制字符或超长 key；验证：key 格式、非法 key 与“不能改变前缀”测试通过。
- [x] 3.4 实现敏感 key 的哈希/HMAC 工具，并用于授权码、access token、OIDC/SAML state、session id、邮箱/手机号；验证：单元测试断言原始值不出现在最终 key 中。
- [x] 3.5 增加 Redis Testcontainers 契约测试，memory 与 Redis 跑同一套契约；验证：两种实现全部通过，并发结果一致（本地 Redis 契约 15 项通过；Testcontainers 版本保留给 CI）。
- [x] 3.6 增加 fail-closed 测试：Redis 不可用时缓存操作抛错，不回退 memory，不读取数据库旧状态；验证：集成测试断言失败路径。
- [x] 3.7 增加 `application-prod.yml` 的 Redis 配置与 `docs/cache.md` 运维说明（`noeviction`、TLS、健康检查、禁止 memory）；验证：按文档配置可启动，生产 memory 被拒绝。

## 4. 宿主登录流程状态迁移

- [x] 4.1 给 `LoginState` 增加 `authEpoch`，新增 `LoginStateContext` 携带值与 revision；验证：序列化与 store 单元测试通过。
- [x] 4.2 用 `Cache` 实现 `LoginStateStore`、`AuthTraceStore`、`LoginSessionStore`、`LoginBindingStore`，集中管理 key、TTL 与 revision；`LoginSessionStore` 增加 `revokeAllForUser(long userId)` 与撤销时间戳校验；验证：store 单元测试覆盖读写、TTL、CAS、一次性操作和按用户撤销。
- [x] 4.3 修改 `LoginStateResolver` 返回 `LoginStateContext`，并更新所有 `@LoginStateParam` 调用方；会话校验改用 `LoginSessionStore`，`LoginStateBindingService` 的绑定、校验与清理改为 `LoginBindingStore`；验证：Controller 测试通过，revision 能传到 service，绑定校验不依赖数据库。
- [x] 4.4 迁移 `initLoginState`、`listFirstAuthns`、`beginFirstAuth`、`undoStep1Authn` 到 store + CAS；`initLoginState` 的 SSO 复用会话查找改用 `LoginSessionStore`，并在登录态写入成功后再下发 Cookie；undo 递增 `authEpoch`；验证：登录流程测试、Cookie 顺序测试与 undo/旧 trace 测试通过。
- [x] 4.5 重写 `finishFirstAuth`：会话先写入、login state CAS 作为提交点、trace 删除 best effort、Cookie 只在 CAS 成功后写；移除该方法上的 `@Transactional`；验证：并发 finish、CAS 失败无 Cookie 测试通过。
- [x] 4.6 重写 `fetchResult`：先签发协议凭据、login state CAS 到 `FINISHED`、并发 fetch 只有一个成功；验证：并发 fetch 与阶段冲突测试通过。
- [x] 4.7 修改 `AuthenticationCompletionService`：trace 用 revision CAS 标记 `AUTHENTICATED`，插件 context 删除为 best effort；验证：回调重放、context 删除失败测试通过。
- [x] 4.8 修改 `LoginFlowEngine`、会话 touch 与 logout 使用 `LoginSessionStore`，同步更新 `LoginFlowEngineTest` 的 mock；验证：会话续期、登出、过期会话测试通过。
- [x] 4.9 修改 `UserAdminService.setEnabled/setLocked/setArchived`：先调用 `LoginSessionStore.revokeAllForUser(userId)`，再更新用户状态；撤销失败中止，状态更新失败时撤销保留；改写 `UserAdminTransactionTest` 和 `UserAdminControllerTest` 的 mock/断言；验证：旧会话立即失效，重新启用后的新会话可用，失败路径符合保守失效语义。
- [x] 4.10 从 `schema.sql` 删除 `login_state`、`login_state_binding`、`auth_trace`、`login_session`，删除对应 JDBC 仓储与 RowMapper，并移除 `LoginSessionRepository.deleteByUserId`；验证：代码中无残留引用，应用启动成功。
- [x] 4.11 把 `LoginFinishTransactionTest` 改写为并发 CAS、authEpoch、fail-closed 与 TTL 孤儿断言；验证：测试通过。
- [x] 4.12 增加 Redis 多实例登录测试：两个 Spring 上下文共享同一 Redis，跨实例完成 create/finish/fetch；验证：`RedisMultiInstanceLoginTest` 在本地 Redis 通过，无 Redis 时自动跳过。
- [x] 4.13 增加“数据库中不存在流程状态表”测试，确认登录只读写缓存；验证：测试通过。

## 5. 插件 scoped cache 迁移

- [x] 5.1 给 `PluginBootstrap` / `ApplicationPluginBootstrap` 增加 `cacheFor(pluginId, version)`，返回绑定命名空间的 `Cache`；验证：plugin-core 测试通过，插件可注入 fake cache。
- [x] 5.2 迁移 OIDC 认证插件：`state`/`nonce`/`code_verifier` 写入 scoped cache，删除 `JdbcOidcAuthContextRepository` 与建表逻辑；验证：OIDC 发起、回调、过期、重放测试通过。
- [x] 5.3 迁移 SAML 认证插件：RelayState 上下文写入 scoped cache，删除 `JdbcSamlAuthContextRepository` 与建表逻辑；验证：SAML 回调、并发、过期测试通过。
- [x] 5.4 迁移邮箱/短信验证码插件：challenge 写入 scoped cache，attempts 用 `increment`，重发与每日限额用计数器 key；删除 JDBC challenge 仓储与建表逻辑；验证：发送、校验、限流、尝试次数测试通过。
- [x] 5.5 迁移 OAuth2/OIDC 应用插件：授权码、access token、`nonce`/`scope` 材料写入 scoped cache；授权码用 `getAndDelete`；验证：token 兑换、重复兑换、过期 token、userinfo 测试通过。
- [x] 5.6 保留 SAML 签名密钥的 `dataSource()` 持久存储，增加“缓存清空/重启后证书不变”测试；验证：SAML metadata 证书在重启后保持一致。
- [x] 5.7 删除 `PluginStateTransactionBoundaryTest`，替换为重放、命名空间隔离、TTL 与 context 删除失败测试；验证：测试通过。
- [x] 5.8 更新插件自动装配测试，注入 test scope fake cache，不再依赖流程状态表；验证：各插件模块 `mvn -q -pl <module> test` 通过。
- [x] 5.9 增加架构测试：插件只依赖 plugin-core 与 `identity-hub-core` 的 `Cache`，不引用主模块或缓存实现；验证：架构测试通过。

## 6. 清理、集成与文档

- [x] 6.1 删除遗留 `oauth_code` 表、旧流程状态表片段和死代码；验证：全仓搜索无引用，`schema.sql` 只保留业务表。
- [x] 6.2 补充 `docs/cache.md`：provider 配置、key 格式、TTL/原子操作、memory 容量上限与值隔离、用户会话批量失效、Redis 运维要求、开发/生产切换；验证：文档中的配置示例可实际启动。
- [x] 6.3 运行全量构建与注释校验：`mvn -q verify`；验证：全部模块通过，无 Checkstyle 错误。
- [x] 6.4 端到端回归：密码、OIDC、SAML、邮箱验证码、短信验证码、OAuth2/OIDC token 兑换分别用 memory 与 Redis 跑通；验证：`LoginFinishTransactionTest`、`OidcAuthenticationPluginInstanceTest`、`SamlAuthenticationPluginIntegrationTest`、`ApplicationPluginIntegrationTest`、`FakeVerificationCodePluginIntegrationTest` 在两种 provider 下通过，包含成功与失败/重放路径。
- [x] 6.5 生产配置检查：生产 profile 下 memory 拒绝启动、Redis 正常启动、健康检查反映 Redis 状态；验证：`CacheConfigurationTest` 与 `ProductionCacheHealthTest` 通过。
- [x] 6.6 敏感信息检查：响应体、错误信息、应用日志、Redis key 中不含授权码、token、state、nonce、验证码、邮箱/手机号明文；验证：敏感数据测试与 `LocalRedisCacheTest.sensitiveValuesDoNotAppearInRedisKeys` 通过。
- [x] 6.7 并发冒烟：50 并发登录 + 并发 finish/fetch，观察错误率、延迟和连接/线程使用；验证：`LoginFinishTransactionTest.concurrentLoginsFinishAndFetchWithoutStateMixups` 通过，无死锁与状态错乱。

## Workflow follow-up

- 团队评审 proposal、design 与 spec deltas 后再进入实现。
- 实现完成后按项目流程归档 change。

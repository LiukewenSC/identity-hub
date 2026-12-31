# 统一缓存方案评审

- 状态：Draft，待团队评审
- 范围：identity-hub 全部模块（sso-server、认证插件、应用插件、identity-hub-core）
- 结论预览：缓存抽象下沉到 `identity-hub-core`；开发/测试用 memory，生产用 Redis；数据库只保留业务数据；流程状态使用单键 CAS 提交点
- 对应 OpenSpec change：`introduce-unified-cache`（评审通过后再进入实现）

> 状态注记（2026-12 平台模块重构后）：缓存契约位于 `platform/identity-hub-cache-api`（包 `com.cu.identityhub.cache`），运行期实现位于 `platform/identity-hub-cache-impl`（包 `com.cu.identityhub.cache.internal`，类名 `CacheConfiguration` 等保持不变），共享内核 `identity-hub-core` 只保留无运行期实现的共享原语；下文中 `sso-server` 指当时的宿主装配模块，现对应 `identity-hub-sso-impl` 与唯一装配入口 `identity-hub-starter`。

---

## 1. 背景

当前工程把大量短生命周期、非业务的状态放在关系库里：

- `login_state`、`login_state_binding`
- `auth_trace`
- `login_session`
- OIDC/SAML 协议上下文（插件私有表）
- 邮箱/短信验证码 challenge（插件私有表）
- OAuth2/OIDC 授权码、access token（插件私有表）

这些状态都有 TTL、一次性消费或原子状态迁移的语义，但当前依赖数据库表、外键 CASCADE、条件 UPDATE 和事务回滚来保证正确性。带来的问题：

1. **过期数据堆积**：查询只用 `expires_at > now` 隐藏，没有清理任务。
2. **插件与宿主数据库强耦合**：插件为了保存私有状态要自己建表、依赖宿主 `DataSource`，还要参与宿主事务。
3. **无法水平扩展**：登录态、会话、授权码都在单库/单实例语义下，多实例只能靠粘性会话。
4. **数据库职责混乱**：业务数据和流程状态混在一起，缓存和存储没有边界。

工程的长期目标是多实例部署，最终形态是 **流程状态进 Redis，数据库只存业务数据**。

---

## 2. 目标与非目标

### 2.1 目标

- 提供统一的缓存抽象，宿主和插件都只面向接口编程。
- 两种实现：`memory`（开发/测试/单实例）和 `redis`（生产/多实例）。
- 宿主流程状态全部迁入缓存：登录态、浏览器绑定、认证轨迹、登录会话。
- 插件私有短期状态全部迁入缓存：OIDC/SAML 上下文、验证码 challenge、授权码、access token。
- 用**单键 CAS + 绝对 TTL + fail-closed** 替代跨 key 事务。
- 两类实现通过同一套契约测试，包括并发语义。

### 2.2 非目标

- 不做数据库缓存实现。`memory` + `redis` 是最终形态。
- 不把用户目录、插件实例配置等业务数据放进缓存。
- 不把 SAML 签名私钥等持久密钥材料放进缓存。
- 不做认证轨迹的审计留存；需要登录历史时另做 append-only 审计表。
- 不实现多租户上下文；key 中保留 tenant 段，当前固定 `0`。
- 不改变外部 HTTP API、登录阶段语义和协议端点。

---

## 3. 现状与目标对照

| 状态 | 当前存储 | 目标存储 |
|---|---|---|
| 登录态 / 浏览器绑定 | `login_state`、`login_state_binding` | 缓存 |
| 认证轨迹 | `auth_trace` | 缓存 |
| 登录会话 | `login_session` | 缓存 |
| OIDC/SAML 协议上下文 | 插件私有表 | 插件 scoped cache |
| 邮箱/短信验证码 | 插件私有表 | 插件 scoped cache + 计数器 |
| OAuth2/OIDC 授权码、access token | 插件私有表 | 插件 scoped cache |
| 用户目录、插件实例配置、通知设置 | 数据库 | 数据库（不变） |
| SAML 签名私钥 | 插件私有表 | 数据库（不变，不走缓存） |

---

## 4. 方案总览

### 4.1 模块关系

```
          identity-hub-core (只放缓存 SPI)
                  ^
        +---------+----------+
        |                    |
auth-plugin-core        sso-server
app-plugin-core           InMemoryCache
        ^                 RedisCache
      plugins             CacheProviderConfig
                          PrefixedCache
```

- `identity-hub-core` 只包含 `Cache`、`CacheEntry`、`CacheException`，不依赖 Spring、Jackson、Redis。
- 所有实现放在 `sso-server`，不拆 `cache-memory` / `cache-redis` 独立模块。
- 认证/应用插件只依赖各自的 plugin-core；plugin-core 传递依赖 `identity-hub-core`。通知插件没有缓存状态，不引入该依赖。
- 插件拿不到具体实现，只拿到宿主绑定好命名空间的 `Cache` 视图。

### 4.2 缓存接口（示意）

```java
public interface Cache {
    <T> Optional<CacheEntry<T>> get(String key, Class<T> type);
    <T> CacheEntry<T> put(String key, T value, Instant expiresAt);
    boolean replace(String key, String expectedRevision, Object value, Instant expiresAt);
    boolean delete(String key);
    <T> Optional<T> getAndDelete(String key, Class<T> type);
    boolean putIfAbsent(String key, Object value, Instant expiresAt);
    long increment(String key, long delta, Instant expiresAt);
    boolean expireAt(String key, Instant expiresAt);
}
```

| 操作 | 语义 | 主要用途 |
|---|---|---|
| `get` | 读取未过期值 + revision | login state、trace、session |
| `put` | 写入并设置绝对过期时间 | 创建状态、会话续期 |
| `replace` | 仅当 revision 匹配时替换 | stage 推进、trace 状态迁移 |
| `delete` | 显式删除 | 登出、清理 |
| `getAndDelete` | 原子读取并删除，最多返回一次 | 授权码、协议上下文 |
| `putIfAbsent` | 不存在才写入 | 重发节流 |
| `increment` | 原子累加，首次写入设置过期时间 | 尝试次数、每日限额 |
| `expireAt` | 修改绝对过期时间 | 滑动会话 |

关键约束：

- **绝对过期**：更新不自动续命，避免 login state 被反复更新后永不过期。
- **单键原子**：只保证单个 key 的原子性，不提供跨 key 事务。
- **revision CAS**：不比较序列化后的 value，避免 JSON 字段顺序/格式变化导致误判。
- **无容量淘汰**：流程状态只能因 TTL 或显式删除消失；Memory 不做 LRU，Redis 配置 `noeviction`。
- **无 scan**：SPI 不暴露 `keys()`/`scan()`，避免业务代码按前缀扫描。

---

## 5. 关键设计决策

### 5.1 provider 由配置文件选择

```yaml
identity-hub:
  cache:
    provider: memory          # memory | redis
    redis:
      host: localhost
      port: 6379
      password: ${IDENTITY_HUB_CACHE_REDIS_PASSWORD:}
      ssl: false
      database: 0
      key-prefix: ih
```

- `application.yml` 本地默认 `memory`；`application-prod.yml` 使用 `redis`。
- 启动时绑定枚举；非法值或缺失直接启动失败，不静默 fallback。
- 生产 profile 下 `provider=memory` 直接拒绝启动，避免多实例各存一份状态。
- Redis 连接信息走环境变量/配置中心，不写数据库、不进代码仓库。
- 不支持热切换；修改 provider 需要所有实例一起重启。

**为什么不在数据库配置 provider**：配置属于部署关注点，数据库只存业务数据；放数据库还会引入启动顺序、密钥管理和多实例配置漂移问题。

### 5.2 Key 结构

统一格式：

```
ih:<domain>:<component>:<tenant>:<version>:<businessKey>
```

示例：

```
ih:sso:login-state:0:v1:LS_<uuid>
ih:sso:login-binding:0:v1:LS_<uuid>
ih:sso:auth-trace:0:v1:<uuid>
ih:sso:login-session:0:v1:<sha256(sessionId)>
ih:sso:user-revoked-before:0:v1:<userId>

ih:authn-plugin:oidc:0:v1:state:<sha256(state)>
ih:authn-plugin:sms-code:0:v1:challenge:<uuid>
ih:authn-plugin:sms-code:0:v1:daily:phone:<instance>:<hmac(phone)>:<yyyyMMdd>

ih:app-plugin:oauth2:0:v1:code:<sha256(code)>
ih:app-plugin:oauth2:0:v1:token:<sha256(token)>
```

规则：

- 根前缀 `ih` 可配置，避免共享 Redis 时和其他系统冲突。
- `tenant` 当前固定 `0`，由宿主注入；未来多租户只改宿主上下文。
- `version` 按 space 独立管理（`login-state:v1`、`auth-trace:v1`）；schema 不兼容时只升对应 space 的版本，旧条目靠 TTL 淘汰。
- `businessKey` 只允许安全字符集；允许由 component 定义的 `:` 子段（例如 `state:<hash>`、`daily:phone:<instance>:<hmac>`），但不能以 `:` 开头、包含空段或控制字符；前缀由宿主强制加上，插件不能靠拼接改变 namespace。
- bearer secret（授权码、access token、state、session id）和 PII（邮箱、手机号）先哈希或 HMAC 再进入 key，避免 Redis 监控、慢日志和 `MONITOR` 泄露。
- 登录态 ID、trace ID 等随机且非 bearer 的标识保留明文，方便排障；trace ID 当前是裸 UUID，不额外加 `TR_` 前缀。
- 用户撤销时间戳 key 的 TTL 等于最大会话 TTL，撤销后新创建的会话不受影响。

### 5.3 登录流程：单键 CAS 作为提交点

当前 `finishFirstAuth` 依赖一个数据库事务同时完成 trace 消费、session 创建和 login state 更新。新设计把 **login state 的 CAS** 作为唯一提交点：

```
callback:
  trace CAS PENDING -> AUTHENTICATED      <- commit
  plugin context delete (best effort)     <- TTL fallback

finish:
  read login state + trace, validate
  validate local account
  put session (TTL)                       <- orphan OK
  login state CAS (stage advance)         <- commit
  delete trace (best effort)              <- TTL fallback
  write session cookie

fetch:
  issue authorization code (TTL)          <- orphan OK
  login state CAS -> FINISHED             <- commit
  return CSRD
```

几个原则：

- **权威状态**：回调用 trace 状态，finish/fetch 用 login state 阶段。会话、trace、授权码都是可 TTL 清理的派生物。
- **失败语义**：CAS 前的失败留下 TTL 孤儿；CAS 后的响应丢失由客户端重试/重新登录处理。系统不依赖跨 key 回滚。
- **重放保护**：回调重放被 trace 状态拒绝；finish 重放被 stage 拒绝；fetch 并发只有一个 CAS 成功。
- **Cookie 时机**：会话 Cookie 只在 login state CAS 成功后写入；当前 `afterCommit` 钩子移除。
- **`@Transactional` 清理**：`finishFirstAuth`、`fetchResult`、`AuthenticationCompletionService` 中涉及缓存写入的方法不再用事务表达原子性；事务只保留给纯数据库业务操作。
- **CAS 冲突策略**：`listFirstAuthns`、`undoStep1Authn` 等非关键更新冲突时重新读取并重试一次；`finishFirstAuth`、`fetchResult` 冲突直接失败。
- **复用会话的副作用**：复用已有会话时，会话续期发生在 CAS 之前；CAS 失败最多留下一次无害的续期，不影响会话可用。新会话则成为 TTL 孤儿。
- **init 的 Cookie 时机**：`initLoginState` 复用会话时，也必须在 login state 写入成功后再下发 Cookie；当前“先写 Cookie 再保存登录态”的顺序需要修正。

### 5.4 authEpoch：防止 undo 后旧 trace 复用

当前 `finishFirstAuth` 会 `consumeTrace`，把 trace 置为 `CONSUMED`。`undo` 回到 `WAIT_STEP1_AUTHN` 后，旧 trace 已经不能用了。

如果单键提交后不再消费 trace，就会出现：

```
authEpoch = 7
  begin  -> trace(epoch=7)
  finish -> login state CAS: WAIT_STEP1 -> WAIT_STEP2
  undo   -> login state CAS: WAIT_STEP1, 清空身份
  旧 trace(7) 仍然 AUTHENTICATED
  攻击者拿旧 traceId 再 finish -> 绕过第一步认证
```

解决方案：login state 维护 `authEpoch`，trace 创建时记录当时的 epoch，finish 时要求一致，undo 时递增：

```
authEpoch=7: begin -> trace(epoch=7)
finish: require trace.epoch == loginState.authEpoch
undo: authEpoch=8
old trace(7) -> rejected
```

这样仍然是单键 CAS：epoch 跟 stage 一起在 login state 里原子更新。`TraceStatus.CONSUMED` 可以移除，trace 只保留 `PENDING` / `AUTHENTICATED`，用后删除或 TTL。既有 spec 中出现的“未消费/已消费”按“轨迹仍为 PENDING/已被使用”理解，不再对应 `TraceStatus.CONSUMED` 枚举。

### 5.5 会话批量失效

`login_session` 进缓存后，用户禁用、锁定、归档不能只靠单个 `deleteById`。方案：

- 用户状态变更时写入 `ih:sso:user-revoked-before:0:v1:<userId>`，值为当前时间戳，TTL 等于最大会话 TTL。
- `LoginSessionStore.findById` / `touch` 读取会话后比较 `session.userId` 与 `session.createdAt`：早于或等于撤销时间戳的会话按失效处理并删除。
- 新会话的 `createdAt` 晚于撤销时间戳，不受影响。
- 不维护用户→会话索引，也不扫描 session key；一次写入即可让该用户的历史会话全部失效。
- 用户状态更新与会话撤销不在同一事务；撤销时间戳优先写入，避免“用户已禁用但旧会话仍可用”的窗口。

### 5.6 插件状态：scoped cache，不再建表

`PluginBootstrap` / `ApplicationPluginBootstrap` 增加：

```java
public Cache cacheFor(String pluginId, String version);
public DataSource dataSource();   // 仅用于持久数据，例如 SAML 签名密钥
```

- 宿主绑定 `ih:authn-plugin:<pluginId>:<tenant>:<version>:` 或 `ih:app-plugin:<pluginId>:<tenant>:<version>:` 前缀，插件只传业务 key。
- **OIDC/SAML**：`state -> context` 存缓存，TTL 与 trace 对齐；解析阶段只读；成功回调删除 context 作为 best effort；重放由 trace CAS 拒绝。
- **邮箱/短信**：`traceId -> challenge` 存缓存；attempts 用 `increment`；重发和每日限额用计数器 key，替代 `MAX`/`SUM` 聚合查询。
- **OAuth2/OIDC**：授权码、access token 存缓存；授权码用 `getAndDelete` 保证一次性；token 用 TTL。
- 插件不再为临时状态执行 `CREATE TABLE` / `initializeSchema`。
- `dataSource()` 保留给 SAML 签名私钥等持久材料；缓存清空/重启不能改变已发布的证书。

**为什么不做“认证插件存储接口”和“应用插件存储接口”各一套**：会重复定义 TTL、CAS、计数器语义；直接复用 scoped `Cache` 更小、更一致。

### 5.7 Memory 与 Redis 实现

**InMemoryCache**

- `ConcurrentHashMap` + 局部锁/`compute`；每条包含序列化后的 value bytes、revision、绝对过期时间。
- **值隔离**：读写都经过序列化/反序列化，不返回共享可变对象；`LoginState` 等可变对象不会因两个请求互相修改。
- 惰性过期 + 后台定时清理，避免长期运行堆积。
- `identity-hub.cache.memory.max-entries` 控制最大条目数；达到上限时拒绝新写入并告警，不做 LRU 淘汰，避免静默丢失流程状态或 JVM OOM。
- 单 JVM 有效，不支持多实例；生产 profile 禁止使用。
- 不做容量淘汰，条目只按 TTL 或显式 delete 消失。

**RedisCache**

- Spring Data Redis `StringRedisTemplate` + Lua/`GETDEL`。
- 值用 Jackson 3 JSON 序列化；不使用 Java 原生序列化，不开启 default typing。
- 每个 key 设置 Redis TTL；`put` 的绝对 `expiresAt` 转换为剩余 TTL。
- `replace` 用 Lua 比较 revision；`getAndDelete` 用 `GETDEL` 或 Lua；`increment` 用 `INCRBY` + 首次 `EXPIRE`；`putIfAbsent` 用 `SET NX EX`。
- Redis 部署要求：`maxmemory-policy noeviction` 或独立实例；TLS/ACL；只连主库；健康检查失败时实例不接收流量。
- 达到 `maxmemory` 时写入按 fail-closed 失败并告警，不得静默淘汰流程状态。
- 单键操作天然适配 Redis Cluster；未来需要多键 Lua 时使用 `{tenant}` 作为 hash tag。

---

## 6. 一致性与失败语义

### 6.1 权威状态

| 流程 | 权威状态 | 提交操作 | 派生/清理 |
|---|---|---|---|
| 认证回调 | auth trace | CAS `PENDING -> AUTHENTICATED` | 插件 context 删除 best effort |
| finish | login state | CAS stage 前进 | session put、trace 删除 |
| fetch | login state | CAS `FINISHED` | 授权码 put |
| token exchange | 授权码 | `getAndDelete` | access token put |
| logout | session | `delete` | cookie 清理 |

### 6.2 失败处理

- **缓存不可用**：fail-closed，返回可理解的失败；不回退 memory，不读取数据库旧状态。
- **CAS 失败**：finish/fetch 直接失败；非关键更新重读重试一次。
- **孤儿状态**：会话、trace、授权码、插件 context 都可能留下 TTL 孤儿；由 TTL 或清理任务处理，不作为正确性依据。
- **删除失败**：插件 context 删除失败不影响重放保护，trace 状态仍是权威。
- **Memory 达到上限**：拒绝新写入并告警，不淘汰已有流程状态；新登录可能失败，但不会静默丢状态。
- **用户被禁用/锁定/归档**：先写撤销时间戳，再更新用户状态；撤销失败则不更新状态，状态更新失败时撤销保留（保守失效），避免“已禁用但旧会话仍可用”的窗口。
- **响应丢失**：`fetch_result` 当前是一次性语义，响应丢失后授权码成为 TTL 孤儿，客户端重试被拒绝；是否需要幂等结果缓存作为后续决策。

### 6.3 审计边界

认证轨迹不再承担审计职责。如果团队需要登录历史、失败原因、IP 等审计信息，需要单独做 append-only 审计表，不能依赖缓存。

---

## 7. 安全考虑

- **Key 不泄露敏感值**：授权码、access token、OIDC/SAML state、session id、邮箱、手机号哈希或 HMAC 后进入 key。
- **日志与响应**：缓存值、token、授权码、state、nonce、验证码明文不得出现在响应、异常消息或应用日志中。
- **Redis 访问控制**：TLS、ACL、私有网络；禁止公网暴露；只连主库。
- **序列化安全**：JSON 反序列化不开启 default typing，不反序列化任意类。
- **故障不降级**：Redis 故障时不静默切 memory 或数据库，避免多实例状态分裂。
- **持久密钥隔离**：SAML 签名私钥等持久材料不进缓存，避免缓存清空导致证书轮换。

---

## 8. 风险与权衡

| 风险 | 影响 | 缓解 |
|---|---|---|
| 生产误用 memory | 多实例状态分裂 | 生产 profile 下拒绝启动 |
| Redis 不可用 | 登录/会话失败 | fail-closed、健康检查、多副本/主从 |
| Redis 容量淘汰 | 流程状态随机消失 | `noeviction` 或独立实例；监控内存 |
| Memory 无上限导致 OOM | 进程崩溃 | `max-entries` 上限；满时拒绝写入并告警 |
| Memory 返回共享对象 | 并发请求互相改状态 | 两种实现都序列化/反序列化；内存不返回引用 |
| 会话/trace 丢失 | 用户被登出或需重新登录 | 接受该语义；按需配置 Redis 持久化 |
| 用户被禁用后旧会话仍可用 | 安全风险 | `user-revoked-before` 时间戳；读取时校验 |
| 用户状态更新与会话撤销不再同一事务 | 状态更新失败时可能已撤销会话 | 撤销优先；失败按保守失效，用户重新登录即可 |
| 认证轨迹不再审计 | 无法回查登录历史 | 需要时另做 append-only 审计表 |
| key 泄露 secret/PII | 监控/日志泄露 | 哈希/HMAC；禁止明文 |
| 单键提交留下 TTL 孤儿 | 短期垃圾数据 | 所有派生物设置 TTL；清理任务 |
| `fetch_result` 响应丢失 | 授权码孤儿，重试被拒 | 当前保持一次性；后续可加幂等结果缓存 |
| 插件状态删除失败 | 残留 context/challenge | trace CAS 是重放权威；TTL 清理 |
| revision 传递遗漏 | 错误覆盖并发更新 | `LoginStateContext` 显式携带 revision；更新走 CAS |
| 测试需要 Docker/Testcontainers | CI 依赖增加 | 契约测试单独 profile；本地默认 memory |
| 旧数据表删除 | 无法回滚到旧版本 | 未发布阶段直接删；保留数据库备份用于恢复，不保留旧表、不双写 |

---

## 9. 实施计划

### 阶段一：缓存基础设施

- 新增 `identity-hub-core` 模块和 `Cache` SPI。
- 在 `sso-server` 实现 `InMemoryCache`、`RedisCache`、provider 配置、`PrefixedCache`。
- `InMemoryCache` 明确值隔离（序列化/反序列化）和 `max-entries` 上限；满时拒绝写入并告警。
- 增加缓存契约测试和 Testcontainers Redis 依赖。
- 不迁移任何业务流程；现有代码继续运行。

### 阶段二：宿主流程状态迁移

- login state、binding、trace、session 的读写切到缓存；删除对应表、JDBC 仓储和 `schema.sql` 片段。
- `LoginState` 增加 `authEpoch`；`LoginStateResolver` 返回 revision 上下文。
- 改写 `finishFirstAuth`、`fetchResult`、`AuthenticationCompletionService` 为单键 CAS；移除缓存写入路径上的 `@Transactional` 和 `afterCommit` Cookie 钩子；修正 `initLoginState` 复用会话时的 Cookie 顺序。
- 增加 `user-revoked-before` 会话批量失效；`UserAdminService.setEnabled/setLocked/setArchived` 改为先写撤销时间戳再更新用户状态，并改写 `UserAdminTransactionTest`。
- 改写登录流程测试为并发/fail-closed 断言。
- Redis 多实例联调。

### 阶段三：插件状态迁移

- 给 `PluginBootstrap` / `ApplicationPluginBootstrap` 增加 `cacheFor`。
- 迁移 OIDC/SAML 协议上下文、邮箱/短信 challenge 与限流、OAuth2/OIDC 授权码与 token。
- 删除插件建表逻辑和对应 JDBC 仓储；保留 SAML 签名密钥的 `dataSource()` 使用。
- 改写插件测试；删除/替换 `PluginStateTransactionBoundaryTest`。

### 阶段四：清理与上线

- 删除死表（包括遗留 `oauth_code`）、死代码和旧测试。
- 生产配置切到 Redis，验证健康检查、监控、告警和容量。
- 观察一轮完整登录、OIDC/SAML 回调、验证码、OAuth2 token 兑换。

**回滚**：本方案不做旧数据迁移，回滚等同于回退代码并重新部署旧版本；缓存中的状态会丢失，用户需要重新登录。生产切换建议在维护窗口进行；保留数据库备份用于恢复，不保留旧流程状态表、不做双写。

---

## 10. 测试与验收

| 测试 | 运行方式 | 覆盖 |
|---|---|---|
| 缓存契约测试 | memory + Testcontainers Redis | TTL、CAS、`getAndDelete`、`putIfAbsent`、`increment`、值隔离 |
| 并发测试 | 多线程 | 只有一个 CAS 赢家、只有一个 `getAndDelete` 成功、计数精确 |
| Memory 容量测试 | memory | 达到 `max-entries` 拒绝写入、不淘汰未过期条目 |
| 宿主流程测试 | memory + MySQL 业务库 | 登录闭环、阶段语义、fail-closed |
| 会话撤销测试 | memory + Redis | 禁用/锁定用户后旧会话失效、新会话可用、不扫描 key、撤销失败不更新状态、状态失败撤销保留 |
| Redis 多实例测试 | 两个 Spring 上下文 + 同一 Redis | 跨实例登录流程 |
| 重放/幂等测试 | memory | trace 重放、undo 后旧 trace、并发 finish/fetch |
| 架构测试 | ArchUnit/反射 | identity-hub-core 不依赖 Spring/Jackson；插件不引用主模块 |
| 端到端回归 | memory + Redis | 密码、OIDC、SAML、邮箱/短信、OAuth2/OIDC token |
| 敏感信息检查 | 日志/响应抽查 | 无授权码、token、state、nonce、验证码、邮箱/手机号明文 |
| 并发冒烟 | 50 并发登录 + finish/fetch | 无死锁、无状态错乱、无连接池耗尽 |

**验收标准**：

- `mvn -q verify` 全量通过。
- memory 与 Redis 契约测试全部通过。
- memory 读写返回值隔离，达到 `max-entries` 时拒绝写入且不淘汰未过期条目。
- 两个实例共享 Redis 能完成跨实例登录。
- 禁用/锁定用户后其旧会话失效，重新启用后的新会话可用；撤销写入失败时用户状态不变，用户状态更新失败时撤销保留。
- 数据库中不再存在流程状态表。
- SAML 证书在缓存清空/重启后保持不变。
- 生产 profile 下 memory 拒绝启动；非法 provider 启动失败。
- 缓存 key、日志、响应中不出现敏感明文。

---

## 11. 待评审决策

需要团队明确表态的问题：

1. **`fetch_result` 幂等**：当前保持一次性语义。是否需要在第一批就加 `login-result` 结果缓存，支持响应丢失后重试？
2. **`authEpoch` 是否覆盖所有回退路径**：undo、重置第二步、未来新增的认证步骤是否都递增 epoch？
3. **插件 context 删除 best effort**：OIDC/SAML 回调成功后 context 删除失败，安全上是否接受由 trace 状态兜底？
4. **无审计轨迹**：认证轨迹只用于一次性交互，不做登录历史。团队是否接受？如不接受，审计表是否在本 change 内做？
5. **Redis 部署责任**：`noeviction`、TLS/ACL、HA、持久化由谁负责？是否已有 Redis 实例可复用？
6. **SAML 签名密钥存储**：继续放业务数据库，还是后续引入插件密钥服务/Secret Manager？
7. **OIDC 签名密钥持久化**：当前是进程内生成，重启后 `kid` 变化；是否另开 change 统一处理？
8. **模块命名**：已按评审建议采用 `identity-hub-core`，请确认不再改回 `core`。
9. **memory 生产保护方式**：按 profile 拒绝启动是否足够？是否需要显式 `allow-memory` 开关？
10. **Key 哈希范围**：哪些字段必须哈希/HMAC，哪些保留明文用于排障？当前建议见 5.2。
11. **memory `max-entries` 默认值**：按单实例预期会话量设置多少？告警阈值和拒绝写入后的用户提示如何处理？
12. **授权码 `getAndDelete` vs `removeIfRevision`**：当前采用 `getAndDelete`；如果团队要求“先校验客户端/回调地址再删除”，后续再加 `removeIfRevision`，不阻塞本 change。

---

## 12. 附录

### 12.1 配置示例

```yaml
identity-hub:
  cache:
    provider: memory
    memory:
      max-entries: 10000

---
# application-prod.yml
identity-hub:
  cache:
    provider: redis
    redis:
      host: ${IDENTITY_HUB_CACHE_REDIS_HOST}
      port: 6379
      password: ${IDENTITY_HUB_CACHE_REDIS_PASSWORD}
      ssl: true
      database: 0
      key-prefix: ih
```

### 12.2 Key 目录

```
ih:sso:login-state:0:v1:LS_<uuid>
ih:sso:login-binding:0:v1:LS_<uuid>
ih:sso:auth-trace:0:v1:<uuid>
ih:sso:login-session:0:v1:<sha256(sessionId)>
ih:sso:user-revoked-before:0:v1:<userId>

ih:authn-plugin:oidc:0:v1:state:<sha256(state)>
ih:authn-plugin:saml:0:v1:state:<sha256(state)>
ih:authn-plugin:email-code:0:v1:challenge:<uuid>
ih:authn-plugin:email-code:0:v1:resend:<uuid>
ih:authn-plugin:sms-code:0:v1:challenge:<uuid>
ih:authn-plugin:sms-code:0:v1:daily:phone:<instance>:<hmac(phone)>:<yyyyMMdd>
ih:authn-plugin:sms-code:0:v1:daily:instance:<instance>:<yyyyMMdd>

ih:app-plugin:oauth2:0:v1:code:<sha256(code)>
ih:app-plugin:oauth2:0:v1:token:<sha256(token)>
```

说明：trace ID 当前是裸 UUID，不额外加 `TR_` 前缀；session ID 是 bearer secret，key 使用 `sha256(sessionId)`；用户撤销时间戳 key 的 TTL 等于最大会话 TTL。

### 12.3 主要代码触点

- `identity-hub-core`：`Cache`、`CacheEntry`、`CacheException`
- `sso-server`：`LoginServiceImpl`、`AuthenticationCompletionService`、`LoginFlowEngine`、`LoginStateResolver`、`LoginStateBindingService`、`SessionCookieManager`、`LoginSessionStore`
- 仓储：`JdbcLoginStateRepository`、`JdbcAuthTraceRepository`、`JdbcLoginSessionRepository`（迁移后删除）
- 认证插件：`OidcPlugin`、`SamlPlugin`、`EmailCodePlugin`、`SmsCodePlugin` 及其 JDBC 仓储
- 应用插件：`OAuth2ProtocolSupport`、`OidcTokenService`、`SamlSigningKeyManager`
- 契约模块：`PluginBootstrap`、`ApplicationPluginBootstrap`
- 用户管理：`UserAdminService.setEnabled/setLocked/setArchived` 改为先写撤销时间戳；`UserAdminTransactionTest` 改写为“撤销失败不更新状态 / 状态失败撤销保留”断言
- 配置：`AppProperties`、`application.yml`、`application-prod.yml`

---

## 13. 评审结论模板

建议评审会上按以下顺序确认：

1. 是否接受“memory 开发/测试 + Redis 生产，不做数据库缓存”的总方向。
2. 是否接受“单键 CAS 提交点 + TTL 孤儿 + fail-closed”的一致性语义。
3. 是否接受“authEpoch 防旧 trace 复用”和“user-revoked-before 会话批量失效”的方案。
4. 是否接受“插件状态走 scoped cache、持久密钥不进缓存”的边界。
5. 是否接受 memory 的“值隔离 + max-entries 满时拒绝写入”策略。
6. 明确第 11 节中必须在本 change 内解决的问题，其余转为后续 change。

评审通过后，按 OpenSpec change `introduce-unified-cache` 的 `tasks.md` 进入实现。

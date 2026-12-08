# Design

## Context

当前实现把大量短生命周期、非业务的状态放在关系库中：

| 当前状态 | 存储位置 | 现状 |
|---|---|---|
| login state / 浏览器绑定 | `login_state`、`login_state_binding` | 条件 UPDATE + 外键 CASCADE |
| 认证轨迹 | `auth_trace` | 状态条件 UPDATE，一次性消费 |
| 登录会话 | `login_session` | 事务 + 滑动 `touch` |
| OIDC/SAML 协议上下文 | 插件私有表 | 插件自建表，外键指向 `auth_trace` |
| 邮箱/短信验证码 | 插件私有表 | 插件自建表，聚合查询做限流 |
| OAuth2/OIDC 授权码、access token | 插件私有表 | 插件自建表，SELECT + DELETE |

这些状态依赖数据库事务回滚、外键级联和条件 UPDATE 保证正确性；过期数据没有清理任务；插件为了保存状态必须依赖宿主 `DataSource`。当前实际运行库是 SQLite，生产目标是多实例部署。

本设计的目标是把流程状态从数据库迁到统一缓存：开发/测试用内存，生产用 Redis，数据库只保留业务数据。动机和范围见 `proposal.md`，行为契约见本 change 的 `specs/`。

## Goals / Non-Goals

**Goals:**

- 一个只依赖 JDK 的 `identity-hub-core` 缓存 SPI，插件和宿主都只面向接口编程。
- 两个实现：`InMemoryCache`（开发/测试/单实例）和 `RedisCache`（生产/多实例）。
- 宿主流程状态（login state、binding、trace、session）全部走缓存。
- 插件私有短期状态（协议上下文、验证码 challenge、授权码、access token）走宿主提供的 scoped cache。
- 用单键 CAS + 绝对 TTL + fail-closed 替代跨键事务。
- 两种实现通过同一套契约测试，包括并发语义。

**Non-Goals:**

- 不做数据库缓存实现。`memory` + `redis` 就是最终形态。
- 不把用户目录、插件实例配置等业务数据放进缓存。
- 不把 SAML 签名私钥等持久密钥材料放进缓存。
- 不做认证轨迹的审计留存；需要登录历史时另做 append-only 审计表。
- 不实现多租户上下文；key 中保留 tenant 段，当前固定 `0`。
- 不改变外部 HTTP API、登录阶段语义和协议端点。

## Decisions

### D1. `identity-hub-core` 只放 SPI，实现全部在 `sso-server`

```
identity-hub-core
  com.cu.sso.core.cache
    Cache.java
    CacheEntry.java
    CacheException.java

sso-server
  com.cu.sso.server.cache
    InMemoryCache.java
    RedisCache.java
    CacheProviderConfig.java
    PrefixedCache.java
```

`Cache` 接口只依赖 JDK：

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

- `CacheEntry<T>` 携带值和 revision；revision 由实现生成，用于乐观并发控制。
- `PrefixedCache` 是 `sso-server` 里的 `Cache` 包装器，负责拼 `ih:...` 前缀，并校验业务 key。
- `authentication-plugin-core` / `application-plugin-core` 依赖 `identity-hub-core`；插件仍然只依赖各自的 plugin-core。通知插件这次没有缓存状态，不引入该依赖。
- 插件测试使用 test scope 的 fake cache，不需要依赖 `sso-server` 的实现。

**替代方案**：拆成 `cache-memory` / `cache-redis` 独立模块。当前工程规模不值得增加模块和依赖管理成本；SPI 在 `identity-hub-core`、实现在主工程已经足够隔离。

### D2. provider 由配置文件选择，生产只允许 Redis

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
- 启动时把 provider 绑定为枚举；非法值或缺失直接启动失败，不静默 fallback。
- 启动保护：生产 profile 下 `provider=memory` 直接拒绝启动，避免多实例各存一份状态。
- Redis 连接信息走环境变量/配置中心，不写入数据库，也不写入代码仓库。
- 不做热切换；修改 provider 需要所有实例一起重启。

**替代方案**：provider 存在数据库。已否决：配置属于部署关注点，数据库只存业务数据；放数据库还会引入启动顺序、密钥和多实例配置漂移问题。

### D3. Key 结构与 scoped namespace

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
- `tenant` 当前固定 `0`，由宿主注入；未来多租户时只改宿主上下文，插件不改 key 结构。
- `version` 按 space 独立管理，例如 `login-state:v1`、`auth-trace:v1`；schema 不兼容时只升对应 space 的版本，旧条目靠 TTL 自然淘汰。
- `businessKey` 只允许安全字符集；允许由 component 定义的 `:` 子段（例如 `state:<hash>`、`daily:phone:<instance>:<hmac>`），但 MUST NOT 以 `:` 开头、包含空段或控制字符；前缀由 `PrefixedCache` 强制加上，插件不能靠拼接改变 namespace。
- bearer secret（授权码、access token、state、session id）和 PII（邮箱、手机号）先哈希或 HMAC 再进入 key，避免 Redis 监控、慢日志和 `MONITOR` 泄露。
- 登录态 ID、trace ID 等随机且非 bearer 的标识保留明文，方便排障；trace ID 当前是裸 UUID，不额外加 `TR_` 前缀。
- 用户撤销时间戳 key 的 TTL 等于最大会话 TTL，撤销后新创建的会话不受影响。

**替代方案**：所有认证插件共用一个 `authentication-plugin` 前缀。已否决：不同插件容易 key 碰撞，也无法做命名空间隔离。用 `PrefixedCache` 由宿主绑定 `domain/pluginId/tenant/version`，插件只关心业务 key。

### D4. Cache SPI 的语义

| 操作 | 语义 | 主要用途 |
|---|---|---|
| `get` | 读取未过期值 + revision | login state、trace、session |
| `put` | 写入并设置绝对过期时间，返回新 revision | 创建状态、会话续期 |
| `replace` | 仅当 revision 匹配时替换 | stage 推进、trace 状态迁移 |
| `delete` | 显式删除 | 登出、清理 |
| `getAndDelete` | 原子读取并删除，最多返回一次 | 授权码、协议上下文 |
| `putIfAbsent` | 不存在才写入 | 重发节流 |
| `increment` | 原子累加，首次写入设置过期时间 | 尝试次数、每日限额 |
| `expireAt` | 修改绝对过期时间 | 滑动会话 |

约束：

- **绝对过期**：`put` 接收 `Instant expiresAt`，更新不会自动续命。避免 login state 被反复更新后永不过期。
- **单键原子**：所有操作只保证单个 key 的原子性；不提供跨 key 事务。
- **revision CAS**：不比较序列化后的 value，避免 JSON 字段顺序和格式变化导致误判。
- **值隔离**：两种实现都必须序列化/反序列化或做等价复制，调用方修改读取到的对象不得影响缓存值；Memory 实现不得直接返回共享可变对象。
- **无淘汰但有上限**：流程状态只能因 TTL 或显式删除消失。Memory 配置最大条目数，满时拒绝新写入并告警；Redis 使用 `maxmemory` + `maxmemory-policy noeviction`，写满时按 fail-closed 失败。
- **无 scan**：SPI 不暴露 `keys()`/`scan()`，避免业务代码按前缀扫描。
- **授权码先删后校验**：授权码使用 `getAndDelete`；如果后续需要“先校验客户端/回调地址再删除”，可增加 `removeIfRevision`，不作为本 change 的阻塞项。

**替代方案**：Spring Cache。已否决：缺少逐条 TTL、`getAndDelete`、revision CAS 和计数器语义；用 `@Cacheable` 包装还会掩盖失败语义。

### D5. 登录流程：单键 CAS 作为提交点

当前 `finishFirstAuth` 依赖一个数据库事务同时完成 trace 消费、session 创建和 login state 更新。新设计把 login state 的 CAS 作为唯一提交点：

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

关键点：

- **权威状态**：回调用 trace 状态，finish/fetch 用 login state 阶段。会话、trace、授权码都是可 TTL 清理的派生物。
- **失败语义**：CAS 前的失败留下 TTL 孤儿；CAS 后的响应丢失由客户端重试/重新登录处理。系统不依赖跨 key 回滚。
- **重放保护**：回调重放被 trace 状态拒绝；finish 重放被 stage 拒绝；fetch 并发只有一个 CAS 成功。
- **Cookie 时机**：会话 Cookie 只在 login state CAS 成功后写入；当前 `afterCommit` 钩子移除。
- **`@Transactional` 清理**：`finishFirstAuth`、`fetchResult`、`AuthenticationCompletionService` 中涉及缓存写入的方法不再用事务表达原子性；事务只保留给纯数据库业务操作。
- **`authEpoch`**：login state 维护 `authEpoch`；trace 创建时记录 epoch；finish 要求 epoch 一致；`undo` 递增 epoch。这样即使 trace 不再被 `CONSUMED`，旧 trace 也不能在 undo 后复用。
- **revision 传递**：`LoginStateResolver` 返回 `LoginStateContext(value, revision)`，service 用 revision 做 CAS；不要把 revision 塞进 `LoginState` 的 JSON。
- **CAS 冲突策略**：`listFirstAuthns`、`undoStep1Authn` 等非关键更新在 CAS 冲突时重新读取并重试一次；`finishFirstAuth`、`fetchResult` 的冲突直接按阶段错误失败，避免重复建立会话或重复签发凭据。
- **复用会话的副作用**：复用已有会话时，会话续期/认证源追加发生在 login state CAS 之前；CAS 失败最多留下一次无害的续期或审计字段变化，不影响会话本身可用。新会话则成为 TTL 孤儿。
- **init 的 Cookie 时机**：`initLoginState` 复用已有会话时，也必须在 login state 写入成功后再下发会话 Cookie；当前“先写 Cookie 再保存登录态”的顺序需要一并修正。
- **TraceStatus 简化**：不再需要 `CONSUMED`；trace 只保留 `PENDING` / `AUTHENTICATED`，用后删除或 TTL。一次性语义由 login state 阶段和 `authEpoch` 保证。既有 spec 中出现的“未消费/已消费”按“轨迹仍为 PENDING/已被使用”理解，不再对应 `TraceStatus.CONSUMED` 枚举。
- **会话批量失效**：`UserAdminService` 在禁用、锁定或归档用户时，先写入 `ih:sso:user-revoked-before:0:v1:<userId>` 时间戳，再更新用户状态；撤销写入失败时中止，不更新用户状态。`LoginSessionStore.findById` / `touch` 读取会话后比较 `session.userId` 与 `session.createdAt`，早于或等于时间戳的会话按失效处理并删除。撤销 key 的 TTL 等于最大会话 TTL；新会话的 `createdAt` 晚于时间戳，不受影响。MUST NOT 扫描 session key 或维护用户→会话索引。用户状态更新与会话撤销不在同一事务；状态更新失败时撤销时间戳可以保留，按保守失效处理，避免“用户已禁用但旧会话仍可用”的窗口。

**替代方案**：

- 保留跨 key 事务：只有 JDBC provider 能做到，和最终 Redis 目标冲突，已否决。
- 把 login state 与 trace 合成一个聚合 key：能实现严格单键原子，但领域模型改动更大；当前方案已能通过 login state CAS + authEpoch 覆盖，暂不采用。
- 2PC/分布式事务：复杂度和运维成本远超收益，已否决。

### D6. 插件私有状态：scoped cache，不再建表

`PluginBootstrap` / `ApplicationPluginBootstrap` 增加：

```java
public Cache cacheFor(String pluginId, String version);
public DataSource dataSource();   // 仅用于持久数据，例如 SAML 签名密钥
```

- 宿主绑定 `ih:authn-plugin:<pluginId>:<tenant>:<version>:` 或 `ih:app-plugin:<pluginId>:<tenant>:<version>:` 前缀，插件只传业务 key。
- OIDC/SAML：`state -> context` 存缓存，TTL 与 trace 对齐；解析阶段只读；成功回调删除 context 作为 best effort；重放由 trace CAS 拒绝。
- 邮箱/短信：`traceId -> challenge` 存缓存；attempts 用 `increment`；重发和每日限额用计数器 key，替代 `MAX`/`SUM` 聚合查询。
- OAuth2/OIDC：授权码、access token 存缓存；授权码用 `getAndDelete` 保证一次性；token 用 TTL。
- 插件不再为临时状态执行 `CREATE TABLE` / `initializeSchema`。
- `dataSource()` 保留给 SAML 签名私钥等持久材料；缓存清空/重启不能改变已发布的证书。OIDC 签名密钥的持久化是另一个话题，不在本 change 范围。

**替代方案**：为认证插件和应用插件分别定义新的存储接口。已否决：会重复定义 TTL、CAS、计数器语义；直接复用 scoped `Cache` 更小、更一致。

### D7. `InMemoryCache`

- `ConcurrentHashMap<String, Entry>`；`Entry` 包含序列化后的 value bytes、revision、`expiresAt`。
- 读写时惰性判断过期；后台定时清理过期条目，避免长时间运行堆积。
- 原子操作通过 `compute` / 局部锁实现；`getAndDelete` 用 `remove` 的原子性。
- **值隔离**：读写都经过序列化/反序列化，绝不返回共享可变对象；`LoginState` 等可变对象不会因两个请求互相修改。
- **容量上限**：`identity-hub.cache.memory.max-entries` 控制最大条目数；达到上限时拒绝新写入并记录告警，不做 LRU 淘汰，避免流程状态被静默移除或 JVM OOM。
- 单 JVM 有效，不支持多实例；生产 profile 禁止使用。
- 不做容量淘汰；条目只按 TTL 或显式 delete 消失。

### D8. `RedisCache`

- 使用 Spring Data Redis 的 `StringRedisTemplate` + Lua 脚本（或 `GETDEL`）实现原子操作。
- 值用 Jackson 3 JSON 序列化；不使用 Java 原生序列化，不开启 default typing。
- 每个 key 设置 Redis TTL；`put` 的绝对 `expiresAt` 转换为剩余 TTL。
- `replace` 用 Lua 比较 revision 后写入；`getAndDelete` 用 `GETDEL` 或 Lua；`increment` 用 `INCRBY` + 首次 `EXPIRE` 的 Lua；`putIfAbsent` 用 `SET NX EX`。
- Redis 部署要求：`maxmemory-policy noeviction` 或独立实例；开启 TLS/ACL；只连主库；健康检查失败时实例不接收流量。达到 `maxmemory` 时写入按 fail-closed 失败并告警，不得静默淘汰流程状态。
- 单键操作天然适配 Redis Cluster；如果未来需要多键 Lua，使用 `{tenant}` 作为 hash tag。

**替代方案**：JDBC cache + `REQUIRES_NEW`。已否决：需要独立连接池、事务管理器、MySQL 方言和清理任务，最终态又是 Redis；直接做 Redis 更简单。

### D9. 测试策略

| 测试 | 运行方式 | 覆盖 |
|---|---|---|
| `CacheContractTest` | memory + Testcontainers Redis | TTL、CAS、`getAndDelete`、`putIfAbsent`、`increment` |
| 并发测试 | 多线程 | 只有一个 CAS 赢家、只有一个 `getAndDelete` 成功、计数精确 |
| 宿主流程测试 | memory provider + SQLite 业务库 | 登录闭环、阶段语义、fail-closed |
| Redis 多实例测试 | 两个 Spring 上下文 + 同一 Redis | 跨实例登录流程 |
| 重放/幂等测试 | memory | trace 重放、undo 后旧 trace、并发 finish/fetch |
| 架构测试 | ArchUnit/反射 | identity-hub-core 不依赖 Spring/Jackson；插件不引用主模块 |

现有的 `LoginFinishTransactionTest` 和 `PluginStateTransactionBoundaryTest` 断言的“事务回滚”前提消失，需要改写为并发 CAS、TTL 孤儿和 fail-closed 断言。

## Risks / Trade-offs

| 风险 | 影响 | 缓解 |
|---|---|---|
| 生产误用 memory | 多实例状态分裂 | 启动时拒绝生产 profile + memory |
| Redis 不可用 | 登录/会话失败 | fail-closed、健康检查、不静默降级 |
| Redis 容量淘汰 | 流程状态随机消失 | `noeviction` 或独立实例；监控内存 |
| 会话/trace 丢失 | 用户被登出或需重新登录 | 接受该语义；Redis 持久化按部署需要配置 |
| 用户状态变更与会话撤销不再同一事务 | 状态更新失败时可能已撤销会话 | 撤销优先；失败按保守失效处理，用户重新登录即可 |
| 认证轨迹不再审计 | 无法回查登录历史 | 需要时另做 append-only 审计表 |
| key 泄露 secret/PII | 监控/日志泄露 | 授权码、token、state、session、邮箱、手机号哈希/HMAC |
| 单键提交留下 TTL 孤儿 | 短期垃圾数据 | 所有派生物设置 TTL；清理任务/Redis 原生 TTL |
| `fetch_result` 响应丢失 | 授权码孤儿，客户端重试被拒 | 当前保持一次性语义；如需重试，后续增加幂等结果缓存 |
| 插件状态删除失败 | 残留 context/challenge | trace CAS 是重放权威；TTL 清理 |
| revision 传递遗漏 | 错误覆盖并发更新 | `LoginStateContext` 显式携带 revision；所有更新走 CAS |
| 测试需要 Docker/Testcontainers | CI 依赖增加 | 契约测试可单独 profile；本地默认 memory |
| 旧数据表删除 | 无法回滚到旧版本 | 未发布阶段直接删；回滚需回退代码并重新部署 |

## Migration Plan

**阶段一：缓存基础设施**

- 新增 `identity-hub-core` 模块和 `Cache` SPI。
- 在 `sso-server` 实现 `InMemoryCache`、`RedisCache`、provider 配置、`PrefixedCache`。
- 增加缓存契约测试和 Testcontainers Redis 依赖。
- 不迁移任何业务流程；现有代码继续运行。

**阶段二：宿主流程状态迁移**

- 把 login state、binding、trace、session 的读写切到缓存；删除对应表、JDBC 仓储和 `schema.sql` 片段。
- `LoginState` 增加 `authEpoch`；`LoginStateResolver` 返回 revision 上下文。
- 改写 `finishFirstAuth`、`fetchResult`、`AuthenticationCompletionService` 为单键 CAS；移除缓存写入路径上的 `@Transactional` 和 `afterCommit` cookie 钩子。
- 改写登录流程测试为并发/fail-closed 断言。
- 生产 Redis 多实例联调。

**阶段三：插件状态迁移**

- 给 `PluginBootstrap` / `ApplicationPluginBootstrap` 增加 `cacheFor`。
- 迁移 OIDC/SAML 协议上下文、邮箱/短信 challenge 与限流、OAuth2/OIDC 授权码与 token。
- 删除插件建表逻辑和对应 JDBC 仓储；保留 SAML 签名密钥的 `dataSource()` 使用。
- 改写插件测试；删除/替换 `PluginStateTransactionBoundaryTest`。

**阶段四：清理与上线**

- 删除死表（包括遗留 `oauth_code`）、死代码和旧测试。
- 生产配置切到 Redis，验证健康检查、监控、告警和容量。
- 观察一轮完整登录、OIDC/SAML 回调、验证码、OAuth2 token 兑换。

**回滚**：本 change 不做旧数据迁移，回滚等同于回退代码并重新部署旧版本；缓存中的状态会丢失，用户需要重新登录。生产切换建议在维护窗口进行；保留数据库备份用于恢复，不保留旧流程状态表、不做双写。

## Open Questions

- `fetch_result` 幂等：当前设计保持一次性语义；如果团队要求“响应丢失后可重试”，需要增加 `login-result` 缓存并明确权限/过期策略。该问题不改变本 change 的缓存抽象和单键提交点，可作为后续 change。
- OIDC 应用插件签名密钥目前是进程内生成，重启后 `kid` 变化；这与本 change 无关，但和 SAML 持久密钥策略不一致，建议另开 change 统一。
- 业务配置/用户目录的 read-through 缓存：本 change 不做；如果后续需要，复用同一 `Cache` SPI，但必须明确 DB 是真相和失效策略。

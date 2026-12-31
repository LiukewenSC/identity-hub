# 统一缓存 CAS（revision 乐观锁）机制

> 本文说明 `introduce-unified-cache` 引入的 CAS 机制：为什么需要它、它解决什么问题、在 `Cache` / `InMemoryCache` / `RedisCache` 中如何实现，以及登录流程和插件状态分别在哪些位置使用它。

## 0. 先给结论

对，`Cache.replace(key, expectedRevision, value, expiresAt)` 就是本 change 引入的 CAS。

准确地说：

- 它是**单 key 的 revision 乐观锁 CAS**，不是数据库行锁，也不是分布式锁；
- 它保证「读—改—写」期间如果同一个 key 被其他请求改过，只有一个请求能提交成功；
- 成功条件是：key 存在、未过期，且当前 revision 等于调用方传入的 `expectedRevision`；
- 成功后实现会生成新的 revision，旧 revision 立即失效；
- 失败返回 `false`，统一表示「key 不存在 / 已过期 / revision 不匹配」，调用方无法区分；
- 缓存不可用或序列化失败时抛 `CacheException`，按 fail-closed 处理，不回退数据库或内存。

核心接口在 `identity-hub-core`：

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

`CacheEntry` 只包含两个字段：

```java
public record CacheEntry<T>(T value, String revision) {
}
```

`revision` 是不透明的版本标识，当前两种实现都使用随机 UUID。调用方不应解析它，也不应假设它有序。

---

## 1. 为什么流程状态迁到缓存后需要 CAS

### 1.1 迁移前的正确性来源

迁移前，登录态、认证轨迹、会话、浏览器绑定、OIDC/SAML 上下文、验证码挑战、授权码与 access token 都依赖数据库：

- `@Transactional` 提供跨表回滚；
- 条件 `UPDATE ... WHERE status = ...` 提供行级并发控制；
- 外键和唯一索引提供约束；
- `SELECT ... FOR UPDATE` 或事务内 `SELECT + DELETE` 提供一次性消费。

这些能力让「只有一次 finish 成功」「只有一次回调成功」「授权码只能兑换一次」等语义可以由数据库事务兜底。

### 1.2 迁移后的约束

统一缓存的目标是：

- 开发/测试用 `memory`，生产用 Redis；
- 多实例共享状态；
- 不把短期流程状态继续写进业务数据库；
- 不引入跨 key 事务、2PC 或分布式锁；
- Redis 故障时 fail-closed，不降级到数据库旧状态。

一旦状态进入缓存，数据库事务和行锁都不再覆盖这些 key。于是需要一个新的、足够简单的并发提交原语：

> **每个流程只选一个权威 key，用单 key CAS 作为唯一提交点；其他状态都是可 TTL 清理的派生物。**

这就是 `replace` 的设计意图。

### 1.3 它具体防什么

| 并发场景 | 没有 CAS 的后果 | CAS 之后 |
|---|---|---|
| 两个 `finish_first_auth` 同时提交 | 两次都推进状态、两次写 Cookie | 只有一个 CAS 成功，另一个失败且不写 Cookie |
| 两个 `fetch_result` 同时兑换 | 两个请求都返回成功结果 | 只有一个 CAS 成功并返回 CSRD；失败方的协议凭据成为 TTL 孤儿 |
| 回调重放 | 同一轨迹被重复标记成功 | 轨迹 revision CAS 只有一个赢家 |
| undo 后旧 trace 被复用 | 旧认证结果完成新登录 | `authEpoch` + 登录态 CAS 拒绝旧 trace |
| 验证码并发校验 | 尝试次数被覆盖、可无限试 | 读—改—CAS 有界重试，次数准确 |
| 授权码重复兑换 | 同一授权码被多次消费 | `getAndDelete` 原子消费，最多成功一次 |

---

## 2. CAS 的基本用法

标准模式是「读快照 → 改副本 → CAS 写」：

```java
CacheEntry<LoginState> entry = loginStateStore.findById(loginStateId).orElseThrow();
LoginState state = entry.value();          // 反序列化后的快照
state.setStage(LoginStage.LOGIN_COMPLETE); // 修改副本

if (!loginStateStore.replace(state, entry.revision())) {
    // 冲突：key 不存在、已过期，或已被其他请求修改
}
```

关键点：

1. `get` 返回的是反序列化后的**副本**。直接修改它不会自动写回缓存。
2. `revision` 必须来自同一次读取或写入的返回值。
3. `replace` 成功后旧 revision 立即失效，不能再用它提交第二次。
4. `replace` **不会创建不存在的 key**；新建使用 `put` 或 `putIfAbsent`。
5. `expiresAt` 是绝对时间，不是 TTL 增量；替换成功后会同时更新过期时间。
6. 只保证单 key 原子性，不提供跨 key 事务。

### 2.1 返回值与异常的区别

| 结果 | 含义 | 调用方应该怎么做 |
|---|---|---|
| `replace` 返回 `true` | 提交成功，已生成新 revision | 继续后续不可回滚动作（写 Cookie、返回结果等） |
| `replace` 返回 `false` | key 不存在、已过期，或 revision 不匹配 | 按业务决定有界重读重试或直接失败；不能当成「未命中」静默忽略 |
| 抛 `CacheException` | 缓存不可用、序列化失败等基础设施问题 | fail-closed：向调用方报错，不回退数据库/内存，不继续推进流程 |

`false` 不区分具体原因，这是有意的：调用方不应该依赖「是过期还是冲突」来做安全判断。对登录流程来说，两者都意味着当前快照已经不能安全提交。

### 2.2 不要无限重试

CAS 冲突时是否重试，由业务决定：

- **提交型操作**（finish/fetch/回调回填）：通常直接失败，让用户重新发起或重新回调；
- **非关键更新**（例如 `list_first_authns` 写入认证源白名单）：允许**一次**重读重试；
- **验证码尝试次数**：允许最多 3 次 CAS 循环，超过后按失败处理。

代码中没有无界 `while (true)` 重试。

---

## 3. 实现原理

### 3.1 `InMemoryCache`

`InMemoryCache` 使用 `ConcurrentHashMap`，每个条目保存：

```java
private record Entry(byte[] value, String revision, Instant expiresAt) {
}
```

`replace` 的核心逻辑：

```java
Entry current = entries.get(key);
if (current == null || isExpired(current)) {
    return false;
}
if (!current.revision().equals(expectedRevision)) {
    return false;
}
return entries.replace(key, current, newEntry(encode(value), expiresAt));
```

`ConcurrentHashMap.replace(key, expected, newValue)` 只有在当前映射仍然指向 `expected` 这个对象时才替换成功。两个线程同时拿着同一个 revision 提交时，只有一个能把旧 `Entry` 换成新 `Entry`，另一个会因为映射已变化而失败。

`InMemoryCache` 的读写都经过 JSON 序列化/反序列化，因此：

- 两个读取者拿到的是互相独立的对象；
- 修改 `get` 返回的对象不会影响缓存；
- CAS 比较的是 revision，不是对象内容。

### 3.2 `RedisCache`

Redis 中每个 value 不是裸 JSON，而是带 revision 的信封：

```json
{
  "revision": "0f7c...",
  "payload": "{\"loginStateId\":\"LS_...\",\"stage\":\"WAIT_STEP1_AUTHN\"}"
}
```

`replace` 使用 Lua 脚本一次性完成「读当前值 → 解析 revision → 比较 → 写入新值并设置 TTL」：

```lua
local current = redis.call('GET', KEYS[1])
if not current then
  return 0
end
local ok, obj = pcall(cjson.decode, current)
if not ok or obj.revision ~= ARGV[1] then
  return 0
end
redis.call('SET', KEYS[1], ARGV[2], 'PX', ARGV[3])
return 1
```

为什么用 Lua：

- Redis 单线程执行脚本，脚本内部不会被其他命令插入；
- 不需要 `WATCH` / `MULTI` / 重试事务；
- 所有应用实例执行同一段脚本，CAS 语义一致；
- 比较和写入在同一个原子操作里完成，不会出现「读时匹配、写时已被改」的窗口。

`put` 会生成新 revision 并直接 `SET`；`replace` 同样生成新 revision，但只有在脚本返回 `1` 时才认为提交成功。Redis 操作异常会被统一包装成 `CacheException`，不会静默回退到 `InMemoryCache`。

### 3.3 `PrefixedCache`

`PrefixedCache` 只负责拼接 `ih:<domain>:<component>:<tenant>:<version>:` 前缀和校验业务 key，CAS 语义完全委托给底层 `Cache`。因此插件通过 `cacheFor(...)` 拿到的 scoped cache 仍然是同一套 CAS。

---

## 4. 登录流程中的 CAS 落点

### 4.1 `finishFirstAuth`：登录态 CAS 是唯一提交点

```java
LoginFlowEngine engine = new LoginFlowEngine(loginState, loginSessionStore, ...);
LoginStage newStage = engine.next(LoginStage.WAIT_STEP1_AUTHN);
loginState.setStage(newStage);

// 登录态 CAS 是唯一提交点；会话和轨迹是派生物，失败只会留下 TTL 孤儿。
if (!loginStateStore.replace(loginState, context.revision())) {
    throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED);
}

// 提交成功后才写 Cookie；trace 删除是 best effort。
```

执行顺序是：

1. 校验轨迹、账号状态、认证源白名单和 `authEpoch`；
2. `LoginFlowEngine` 创建或更新会话（会话是派生物）；
3. **登录态 CAS**；
4. CAS 成功后删除轨迹、写会话 Cookie；
5. 轨迹删除失败只记日志，不影响提交结果。

如果 CAS 失败：

- 不写 Cookie；
- 登录态仍停留在原阶段；
- 已经写入的会话成为只能靠 TTL 清理的孤儿；
- 用户需要重新发起登录。

这是有意接受的一致性权衡：**提交点只有一个，派生动作失败不回滚提交，提交失败则派生动作不生效。**

### 4.2 `fetchResult`：先生成结果，再 CAS 到 FINISHED

```java
CrossSiteRedirectDirective csrd = plugin.finishAuthorization(sessionView);

loginState.setStage(LoginStage.FINISHED);
if (!loginStateStore.replace(loginState, context.revision())) {
    throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED);
}
```

- 只有 `LOGIN_COMPLETE` 阶段可以调用；
- 并发 fetch 只有一个能把登录态 CAS 到 `FINISHED`；
- 失败方不会返回 CSRD；
- 如果 CSRD 已经生成但 CAS 失败，协议凭据（例如授权码）成为 TTL 孤儿，客户端重试会得到失败，符合当前一次性语义。

### 4.3 `undoStep1Authn`：递增 `authEpoch` 后再 CAS

```java
loginState.setAuthEpoch(loginState.getAuthEpoch() + 1);
// 清空第一步/第二步结果与白名单
if (!loginStateStore.replace(loginState, context.revision())) {
    throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED);
}
```

`authEpoch` 解决的是「undo 之后旧 trace 还能不能完成新登录」：

- trace 创建时记录当时的 `authEpoch`；
- `finishFirstAuth` 要求 `trace.authEpoch == loginState.authEpoch`；
- undo 递增登录态 `authEpoch`；
- 旧 trace 即使还在缓存里，也会因为 epoch 不匹配被拒绝。

CAS 保证 undo 本身不会被并发覆盖，`authEpoch` 保证 undo 之前产生的旧轨迹失效。

### 4.4 `listFirstAuthns`：非关键更新，允许一次有界重试

```java
if (!loginStateStore.replace(loginState, context.revision())) {
    CacheEntry<LoginState> fresh = loginStateStore.findById(loginState.getLoginStateId())
            .orElseThrow(() -> new BusinessException(LoginErrors.INVALID_LOGIN_STATE));
    fresh.value().setRequireStep1Authns(uuids);
    if (!loginStateStore.replace(fresh.value(), fresh.revision())) {
        throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED);
    }
}
```

这里的白名单是「非关键更新」：冲突时重读一次再试，失败就报错。不会无限重试，也不会覆盖掉其他字段的并发修改。

### 4.5 `ApplicationAuthorizationService` 的会话快速路径

已有会话直接进入 `LOGIN_COMPLETE` 时，应用授权入口同样使用登录态 CAS 一次性结束登录态：

```java
loginState.setStage(LoginStage.FINISHED);
if (!loginStateStore.replace(loginState, entry.revision())) {
    throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED);
}
```

### 4.6 `AuthenticationCompletionService`：轨迹 CAS 是回调的唯一提交点

```java
AuthResult result = plugin.evaluateCallback(request, PluginParamsConverter.toTraceView(trace));
if (!result.isSuccess()) {
    return result;
}
recordAuthenticated(trace, entry.revision(), result);

// recordAuthenticated 内部：
if (!authTraceStore.replace(trace, revision)) {
    throw new BusinessException(AuthenticationPluginErrors.AUTHENTICATION_FAILED);
}
```

- 轨迹在调用插件前先核验：存在、未过期、`PENDING`、pluginId 与实例匹配；
- 插件完成 token 交换、断言校验、state 一次性消费后，宿主用轨迹 revision CAS 回填身份；
- 并发回调只有一个能成功；
- 轨迹 CAS 失败视为认证失败，不会把插件返回的身份写入轨迹。

插件上下文（OIDC/SAML state）的删除失败会导致本次回调失败（fail-closed），但不会破坏轨迹 CAS 的正确性；轨迹保持 `PENDING`，残留上下文由 TTL 清理。

---

## 5. 一次性消费与原子计数器

CAS 不是唯一的原子原语。不同语义选择不同操作：

| 语义 | 使用操作 | 典型场景 |
|---|---|---|
| 条件更新 | `replace` | 登录态推进、轨迹回填 |
| 一次性消费 | `getAndDelete` | OIDC/SAML state、OAuth2 授权码 |
| 原子计数 | `increment` | 短信/邮箱验证码尝试次数、每日发送量 |
| 仅创建 | `putIfAbsent` | 需要「不存在才写入」的未来场景 |
| 无条件覆盖 | `put` | 新建登录态、会话刷新、计数器初始化 |

### 5.1 `getAndDelete`

OIDC/SAML 上下文和 OAuth2 授权码使用 `getAndDelete`：

```java
return cache.getAndDelete(key(state), OidcAuthContext.class).isPresent() ? 1 : 0;
```

Redis 实现用 Lua 先 `GET` 再 `DEL`，内存实现直接用 `ConcurrentHashMap.remove`。并发消费同一个 key 时只有一个能拿到值。

### 5.2 `increment` 不是 CAS

验证码尝试次数是「计数器」而不是「版本化对象」：

```java
cache.increment(key, 1, expiresAt);
```

`increment` 在 Redis 中由 `INCRBY` 保证原子性；`InMemoryCache` 用 `ConcurrentHashMap.compute` 保证原子性。它不比较 revision，也不适合表达「阶段只能推进一次」这类状态迁移。

短信插件的 `incrementAttempts` 在需要同时检查「是否已消费/已过期」并写回整个对象时，才使用 CAS 循环：

```java
for (int attempt = 0; attempt < 3; attempt++) {
    CacheEntry<SmsCodeChallenge> entry = cache.get(key, SmsCodeChallenge.class).orElse(null);
    if (entry == null) {
        return 0;
    }
    SmsCodeChallenge challenge = entry.value();
    if (challenge.getConsumedAt() != null || challenge.getExpiresAt() <= now) {
        return 0;
    }
    challenge.setAttempts(challenge.getAttempts() + 1);
    if (cache.replace(key, entry.revision(), challenge, expiresAt)) {
        return 1;
    }
}
return 0;
```

---

## 6. 失败语义与一致性边界

### 6.1 `false` 不是「未命中」

`replace` 返回 `false` 可能是：

- key 不存在；
- key 已过期；
- revision 不匹配。

调用方不能把它当作「缓存没读到，去数据库读」的信号。流程状态已经不在数据库里，回退数据库只会读到旧状态或读不到。

### 6.2 缓存异常必须 fail-closed

`CacheException` 表示缓存基础设施不可用或值序列化失败。此时：

- 不继续推进流程；
- 不写 Cookie；
- 不把异常吞掉当作 CAS 失败；
- 不回退 `memory` 或数据库。

### 6.3 派生数据允许成为 TTL 孤儿

以下状态是派生物，不参与唯一提交点：

- 登录会话；
- 认证轨迹（提交后删除，删除失败由 TTL 清理）；
- 插件协议上下文（消费后删除，删除失败由 TTL 清理）；
- 授权码/access token（未送达或未兑换时由 TTL 清理）。

因此 CAS 失败可能留下少量孤儿，但不会造成「两个请求都成功」的正确性问题。孤儿只能通过 TTL 消失，不能被容量淘汰静默删除。

### 6.4 不承诺跨 key 事务

例如 `finishFirstAuth` 同时涉及登录态、会话、轨迹三个 key：

- 登录态 CAS 是唯一提交点；
- 会话在 CAS 前写入，CAS 失败时是孤儿；
- 轨迹在 CAS 后删除，删除失败由 TTL 清理。

这不是「三个 key 原子提交」，而是「一个权威 key 提交 + 其他 key 可补偿/可清理」。设计上明确接受这个边界。

---

## 7. 为什么不用其他方案

| 方案 | 为什么不选 |
|---|---|
| 继续用数据库事务/行锁 | 与「流程状态迁出数据库、多实例 Redis」目标冲突，最终仍要改 |
| Redis 分布式锁 | 增加锁 TTL、续租、死锁、锁误删等故障面；单 key CAS 已足够 |
| `WATCH` + `MULTI` | 需要客户端重试事务，跨语言/跨实例行为不如 Lua 直观 |
| 2PC / 跨 key 事务 | 复杂度和运维成本远超收益 |
| 最后写入者获胜 | 会丢失并发更新，无法保证 finish/fetch 只成功一次 |
| 数据库 + 缓存双写 | 需要一致性补偿，违背「不双写」约束 |

---

## 8. 使用 CAS 的检查清单

新增或修改流程状态时，按下面顺序检查：

1. **是否只有一个权威 key？** 如果有多个 key 需要同时改变，先重新设计；不要用 CAS 拼跨 key 事务。
2. **读取时是否保留了 revision？** 不要重新 `get` 后拿新 revision 去提交旧快照。
3. **修改的是副本吗？** `get` 返回的对象不会自动写回。
4. **CAS 失败如何处理？** 提交型操作直接失败；非关键更新只允许有界重读重试。
5. **成功后是否立即丢弃旧 revision？** 不能复用。
6. **失败时是否避免写 Cookie/返回成功结果？** 提交点之前的派生动作要可 TTL 清理。
7. **是否设置了绝对 TTL？** 流程状态不允许无过期时间。
8. **缓存异常是否 fail-closed？** 不吞异常、不降级。
9. **key 是否包含明文 secret/PII？** 授权码、token、state、session id、手机号/邮箱先哈希或 HMAC。
10. **是否用 `put` 绕过了 CAS？** 只有创建或明确的无条件刷新才可以使用 `put`。

---

## 9. 测试覆盖

CAS 语义由多层测试覆盖：

- `CacheContractTest`：memory 与 Redis 跑同一套契约，覆盖 TTL、CAS 成功/失败、`getAndDelete` 一次性、`putIfAbsent`、`increment`、并发只有一个赢家。
- `InMemoryCacheTest` / `LocalRedisCacheTest`：两种实现的 CAS 行为一致；本地 Redis 测试使用随机前缀隔离。
- `LoginFinishTransactionTest`：过期 revision 不写 Cookie、并发 finish/fetch、`authEpoch`、50 并发登录冒烟。
- `RedisMultiInstanceLoginTest`：两个 Spring 上下文共享 Redis，跨实例完成 create/finish/fetch。
- `AuthenticationCompletionServiceTest`：轨迹 CAS 失败不写入身份；插件上下文消费失败时轨迹保持 `PENDING`。
- `CacheOidcAuthContextStoreTest` / `CacheSamlAuthContextStoreTest` / `CacheEmailCodeChallengeStoreTest` / `CacheSmsCodeChallengeStoreTest` / `OAuth2ProtocolSupportTest`：插件状态的 TTL、一次性消费、并发 CAS 与过期语义。
- `RedisCacheFailClosedTest`：Redis 不可用时抛 `CacheException`，不回退 memory。

---

## 10. 常见问题

**Q：`replace` 和数据库的 `UPDATE ... WHERE version = ?` 一样吗？**

语义相似，都是乐观锁。区别是 `replace` 只作用于单个缓存 key，不参与数据库事务，也不提供跨 key 回滚。

**Q：`replace` 是 Redis 的 `WATCH` 吗？**

不是。Redis 实现使用 Lua 脚本在服务端原子完成「读 revision → 比较 → 写新值」，不使用 `WATCH`/`MULTI`。

**Q：两个请求同时 `get` 到同一个 revision，谁成功？**

只有一个 `replace` 能成功。另一个返回 `false`，必须重新读取或失败。

**Q：CAS 成功后，旧 revision 还能用吗？**

不能。成功替换会生成新 revision，旧 revision 立即失效。

**Q：`replace` 会创建不存在的 key 吗？**

不会。key 不存在返回 `false`；新建使用 `put` 或 `putIfAbsent`。

**Q：CAS 能保证跨 key 一致性吗？**

不能。设计只保证单 key 原子性；跨 key 的一致性通过「一个权威 key + TTL 派生物」来收敛。

**Q：为什么会话更新不用 CAS？**

会话是派生状态，不是流程提交点；丢失或覆盖会话最多让用户重新登录。真正决定流程能否推进的是登录态 CAS，决定回调能否生效的是轨迹 CAS。

**Q：CAS 失败后可以无限重试吗？**

不可以。提交型操作通常直接失败；只有明确安全的非关键更新才允许有界重试，且次数固定。

---

## 11. 相关文档

- `docs/cache.md`：缓存 provider、key 规则、TTL、Redis 运维要求。
- `openspec/changes/introduce-unified-cache/design.md`：单键 CAS、TTL 孤儿、fail-closed 的设计决策。
- `openspec/changes/introduce-unified-cache/specs/cache-abstraction/spec.md`：缓存抽象契约。
- `platform/identity-hub-cache-api/src/main/java/com/cu/identityhub/cache/Cache.java`：CAS 接口与使用约束。
- `platform/identity-hub-cache-impl/src/main/java/com/cu/identityhub/cache/internal/RedisCache.java`：Lua CAS 实现。
- `platform/identity-hub-cache-impl/src/main/java/com/cu/identityhub/cache/internal/InMemoryCache.java`：内存 CAS 实现。

# 统一缓存运维与开发说明

本文件说明 `identity-hub` 的缓存实现选择、key 规则、过期与原子操作语义，以及 Redis 部署要求。CAS（revision 乐观锁）的完整设计说明见 [`docs/cache-cas.md`](cache-cas.md)。

## 1. 实现选择

| provider | 适用环境 | 说明 |
|---|---|---|
| `memory` | 本地开发、测试、单实例 | 进程内缓存，不跨实例共享；生产 profile 会拒绝启动 |
| `redis` | 生产、多实例 | 共享缓存，Redis 故障时 fail-closed，不降级到内存 |

缓存只承载短期流程状态：登录态、浏览器绑定、认证轨迹、登录会话、OIDC/SAML 上下文、验证码挑战、授权码与 access token。用户目录、插件实例配置等业务数据仍保存在数据库。

## 2. 配置

本地 `application.yml`：

```yaml
identity-hub:
  cache:
    provider: memory
    key-prefix: ih
    memory:
      max-entries: 10000
```

生产 `application-prod.yml`：

```yaml
spring:
  data:
    redis:
      host: ${IDENTITY_HUB_CACHE_REDIS_HOST:localhost}
      port: ${IDENTITY_HUB_CACHE_REDIS_PORT:6379}
      password: ${IDENTITY_HUB_CACHE_REDIS_PASSWORD:}
      ssl:
        enabled: ${IDENTITY_HUB_CACHE_REDIS_SSL:false}
      database: 0

identity-hub:
  cache:
    provider: redis
    key-prefix: ih
    key-hmac-secret: ${IDENTITY_HUB_CACHE_KEY_HMAC_SECRET:}

management:
  health:
    redis:
      enabled: true
```

- `provider` 缺失或非法时启动失败，不静默回退。
- 生产 profile（`prod`）下 `provider=memory` 直接拒绝启动。
- Redis 连接信息走环境变量或配置中心，不写数据库、不进仓库。
- 修改 provider 需要所有实例一起重启；不支持热切换。

## 3. Key 规则

格式：

```
{globalPrefix}:{domain}:{component}:{tenant}:{version}:{businessKey}
```

示例：

```
ih:sso:login-state:0:v1:LS_<uuid>
ih:sso:login-binding:0:v1:LS_<uuid>
ih:sso:auth-trace:0:v1:<traceId>
ih:sso:login-session:0:v1:<sha256(sessionId)>
ih:sso:user-revoked-before:0:v1:<userId>

ih:authn-plugin:system_plugin_oidc:0:v1:state:<sha256(state)>
ih:authn-plugin:system_plugin_sms_code:0:v1:challenge:<traceId>
ih:authn-plugin:system_plugin_sms_code:0:v1:daily:phone:<instance>:<sha256(phone)>:<yyyyMMdd>

ih:app-plugin:app_plugin_oauth2:0:v1:code:<applicationPluginId>:<sha256(code)>
ih:app-plugin:app_plugin_oauth2:0:v1:token:<applicationPluginId>:<sha256(token)>
```

规则：

- 授权码、access token、OIDC/SAML state、session id 等 bearer 值使用 SHA-256 后进入 key。
- 邮箱、手机号等 PII 使用 SHA-256 或 HMAC 后进入 key；`key-hmac-secret` 供需要 HMAC 的场景使用，未配置时 HMAC 调用会失败。
- `businessKey` 允许由 component 定义的 `:` 子段，但不能以 `:` 开头、包含空段、控制字符或超出长度限制。
- 插件只能通过宿主提供的 scoped cache 写入自己的命名空间，不能通过业务 key 改变前缀。

## 4. 过期与原子操作

- 写入使用绝对过期时间 `Instant`；更新不会自动续命。
- 登录会话只有显式 `touch` 才延长过期时间。
- `getAndDelete` 用于授权码、协议上下文等一次性消费；最多返回一次。
- `replace(expectedRevision)` 用于阶段推进、轨迹状态迁移；revision 不匹配返回失败。
- `increment` 用于验证码尝试次数和限流计数；首次写入设置过期时间，后续保留原过期时间。
- 缓存不承诺跨 key 事务。会话、trace、授权码是 TTL 派生物；失败按 fail-closed 处理。

## 5. 内存实现

- 读写经过序列化/反序列化，不返回共享可变对象。
- `identity-hub.cache.memory.max-entries` 控制最大条目数；达到上限时拒绝新写入并告警，不淘汰未过期条目。
- 后台线程定期清理过期条目。
- 只适用于单实例；多实例请使用 Redis。

## 6. 用户会话批量失效

用户禁用、锁定或归档时，`UserAdminService` 先写入：

```
ih:sso:user-revoked-before:0:v1:<userId>
```

再更新用户状态。读取会话时比较 `session.userId` 与 `session.createdAt`，早于或等于撤销时间戳的会话按失效处理并删除。

- 撤销写入失败时中止用户状态更新。
- 用户状态更新失败时撤销时间戳可以保留，按保守失效处理。
- 撤销 key 的 TTL 等于最大会话 TTL；不扫描 session key，也不维护用户→会话索引。

## 7. Redis 部署要求

- `maxmemory-policy noeviction`，或使用独立 Redis 实例；禁止 LRU/随机淘汰流程状态。
- 达到 `maxmemory` 时写入失败并告警，不静默淘汰。
- 开启 TLS 和 ACL；禁止公网暴露；应用只连主库。
- Redis 不可用时按 fail-closed 处理，不自动降级到内存，不读取数据库旧状态。
- 生产 profile 暴露 `/actuator/health`，Redis 健康检查开启；本地 memory provider 不探测 Redis。
- 建议通过健康检查或编排探针确认 Redis 连通性；运行期故障时停止向实例转发流量。
- 如需重启后保留会话/流程状态，按部署需要开启 AOF/RDB；清空 Redis 等价于所有用户重新登录。

## 8. 开发与测试

- 本地默认 `provider=memory`，无需 Redis。
- 运行缓存契约测试：

```bash
mvn -q -pl :identity-hub-cache-impl -am -Dtest=InMemoryCacheTest,LocalRedisCacheTest,RedisCacheTest test
```

- `LocalRedisCacheTest` 在 localhost:6379 可用时运行，使用随机前缀隔离数据；`RedisMultiInstanceLoginTest` 与 `ProductionCacheHealthTest` 也依赖本地 Redis，不可用时自动跳过。
- `RedisCacheTest` 使用 Testcontainers；本机没有 Docker 时会自动跳过。CI 应提供 Docker 并真实运行。
- 全量校验：

```bash
mvn -q verify
```

## 9. 安全注意事项

- 缓存值、token、授权码、state、nonce、验证码明文不得出现在响应、异常消息或应用日志。
- 不把明文密码、client secret、SMTP 密码写入缓存。
- 反序列化不开启 default typing；值结构变更时提升 key 的 `version`。
- SAML 签名私钥等持久密钥材料不得进入缓存，继续使用业务数据库存储。

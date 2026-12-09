# Design

## Context

见 `proposal.md` 的 Why。当前关键约束：

- `SamlIdpKeyService` 在构造函数中通过 `JdbcClient` 读写 `saml_idp_signing_key`，是 `application-plugin-saml` 唯一的数据库访问点。
- `ApplicationPluginBootstrap` 同时向插件暴露 scoped cache 和 `DataSource`；后者目前只被 SAML 使用。
- 签名密钥是 IdP entity / 租户级身份，不是 `ApplicationPluginInstance` 的配置；应用实例只保存 SP 的 ACS、NameID 等协议配置。
- SAML metadata 是全局的，entityID、SSO 地址、SP ACS 的行为都不能因为本次改动而变化。
- OIDC 应用插件使用进程内 RSA 密钥，本次不动；但它证明“签名密钥按用途隔离”是现有方向。

## Goals / Non-Goals

**Goals:**

- 应用插件不再直接访问数据库；SAML 签名密钥通过宿主提供的持久状态契约读写。
- 保持 metadata 路径、entityID、单证书、SSO 地址和 SP ACS 行为不变。
- 多实例首次启动只产生一份密钥，所有节点发布同一证书。
- 为未来的 `tenant:<id>` 作用域和密钥轮换保留契约位置，但本次只实现 `global`。

**Non-Goals:**

- 不把 JSON 配置拆成表。
- 不实现多租户、租户表或按租户的 metadata 路径。
- 不实现 SAML 多密钥滚动/重叠发布；本次仍是单密钥硬切换。
- 不持久化 OIDC 密钥，也不改变 OIDC 的进程内密钥行为。
- 不引入外部 KMS/HSM；状态存储后续可以替换实现。

## Decisions

### D1: 新增 `ApplicationPluginStateStore`，而不是把密钥放进应用实例

在 `application-plugin-core` 增加：

```java
public interface ApplicationPluginStateStore {
    Optional<String> get(String pluginId, String scope, String stateKey);
    void put(String pluginId, String scope, String stateKey, String value);
    boolean putIfAbsent(String pluginId, String scope, String stateKey, String value);
}
```

- 状态以 `pluginId + scope + stateKey` 三元组隔离；值为不透明字符串。
- `putIfAbsent` 用于首次生成密钥的并发竞争；`put` 用于未来的显式轮换。
- `scope` 当前固定 `global`；未来多租户使用 `tenant:<id>`，不需要改接口。
- 不把密钥放进 `application_plugin_instance`：密钥是全局/租户级，实例是 SP 级；放进去会导致每应用证书、per-app metadata/entityID、实例删除即换证书等问题。详细权衡见讨论记录和 `saml-application-plugin` delta。

**替代方案：**

- 保留 `SamlIdpKeyService` 直接 JDBC：拒绝，插件仍依赖数据库，测试仍需 MySQL。
- 每应用一把密钥：拒绝，除非引入 per-app entityID/metadata；这是独立的产品能力，不是本次的解耦手段。
- 进程内密钥：拒绝，重启后 SP 缓存的 metadata 失效，违反“跨重启复用”要求。

### D2: 宿主用中央 `plugin_state` 表实现状态存储

表结构：

```sql
CREATE TABLE IF NOT EXISTS plugin_state (
  id          BIGINT       NOT NULL,
  plugin_id   VARCHAR(64)  NOT NULL,
  state_scope VARCHAR(64)  NOT NULL,
  state_key   VARCHAR(128) NOT NULL,
  state_value TEXT         NOT NULL,
  create_time BIGINT       NOT NULL,
  update_time BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_plugin_state_key (plugin_id, state_scope, state_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;
```

- `state_value` 对宿主不透明；宿主不解析 JSON、密钥或协议字段。
- 唯一键保证 `putIfAbsent` 的原子性；`INSERT IGNORE` 返回 0 表示已有值。
- `put` 使用 `INSERT ... ON DUPLICATE KEY UPDATE`，单语句完成替换。
- 主键仍由宿主雪花生成器生成；表符合 `database-baseline` 的 bigint 主键、毫秒审计时间、无外键约束。
- `TEXT` 足够容纳 RSA 2048 私钥 + 自签证书（约 4KB）；未来多密钥 bundle 变大时再评估 `MEDIUMTEXT`。

宿主实现放在 `sso-server` 的持久化层：

```
MybatisApplicationPluginStateStore (implements ApplicationPluginStateStore)
  -> PluginStateRepository
      -> PluginStateMapper / PluginStateEntity
          -> plugin_state
```

`MybatisApplicationPluginStateStore` 负责参数非空/长度校验；仓储负责 SQL；插件侧只看到契约接口。

### D3: `ApplicationPluginBootstrap` 移除 `dataSource()`

```java
public final class ApplicationPluginBootstrap {
    private final Map<String, String> settings;
    private final CacheFactory cacheFactory;
    private final ApplicationPluginStateStore stateStore;

    public ApplicationPluginStateStore stateStore() { ... }
    public Cache cacheFor(String pluginId, String version) { ... }
    public String setting(String key, String defaultValue) { ... }
}
```

- 删除 `DataSource` 构造参数和 `dataSource()` 访问器。
- `ApplicationPluginRegistryConfig` 改为注入 `ApplicationPluginStateStore`。
- 目前只有 SAML 使用 `dataSource()`，其他应用插件只用 cache/settings，因此改动面可控。
- 认证/通知插件的 `PluginBootstrap` / `NotificationPluginBootstrap` 本次不动；它们的 `dataSource()` 目前也没有使用方，后续可单独清理。

### D4: SAML 密钥以 JSON bundle 存入单个 state key

`SamlIdpKeyService` 使用：

```
pluginId   = "saml"
scope      = "global"
stateKey   = "saml-idp-signing"
stateValue = {"privateKey":"<PKCS8 Base64>","certificate":"<X.509 DER Base64>"}
```

初始化流程：

```
initialize()
  existing = stateStore.get("saml", "global", "saml-idp-signing")
  if existing present: parse and return
  generated = generateRsa2048AndSelfSignedCertificate()
  inserted = stateStore.putIfAbsent(..., serialize(generated))
  if inserted: return generated
  return stateStore.get(...).map(parse).orElseThrow(...)
```

并发首次启动：

```
Node A: get -> empty -> generate K_A -> putIfAbsent(K_A) -> true  -> use K_A
Node B: get -> empty -> generate K_B -> putIfAbsent(K_B) -> false -> get -> K_A -> use K_A
```

- `putIfAbsent` 的原子性由 `plugin_state` 唯一键保证。
- 未抢到写入的节点必须读取获胜值，不能继续使用自己生成的密钥，否则 metadata 与签名会分叉。
- 解析失败只抛出归一化的 `IllegalStateException`，不输出密钥内容。

### D5: 删除 `saml_idp_signing_key`，不做数据迁移

- 项目处于开发阶段、尚未发布，按 `database-baseline` 直接删除旧表并重建开发库。
- `schema.sql` 删除 `saml_idp_signing_key`，新增 `plugin_state`；不保留兼容表或过渡双写。
- 升级后首次启动会生成新密钥，证书轮换一次；SP 必须重新拉取 metadata。`login-boot-sample` 重启或刷新 metadata 即可。
- 回滚同样意味着再次生成密钥；开发阶段可接受。

### D6: metadata / entityID / ACS 保持不变

- `GET /application/saml/metadata` 仍是单一全局端点，发布单一证书。
- entityID 仍是 `{baseUrl}/application/saml/metadata`，SSO 地址仍是 `/application/saml/authorize`。
- 每个 SP 的 ACS 仍来自 `ApplicationPluginInstance.attributes.acsUrl`；不引入实例 ID 到 IdP SSO 地址。
- 因此 `login-boot-sample` 的 `metadata-resource` 和 ACS 配置不需要改，只需要在证书轮换后重新拉取 metadata。

### D7: 签名密钥按用途隔离

- SAML 使用 `saml-idp-signing`；OIDC `id_token` 使用自己的密钥（当前进程内）。
- 即使未来 OIDC 也用 `ApplicationPluginStateStore` 持久化，也必须使用不同的 `stateKey`，不能共用私钥。
- 宿主状态存储只按 `pluginId + scope + stateKey` 存取，不提供“产品级单一签名密钥”。

## Risks / Trade-offs

- **升级后证书轮换一次，SP 信任中断** → 发布说明明确要求 SP 重新拉取 metadata；本地 e2e 脚本重启 `login-boot-sample`；文档更新轮换步骤。
- **`plugin_state` 存储私钥，数据库泄露仍会暴露** → 与当前 `saml_idp_signing_key` 风险相同；契约允许后续把实现替换为 KMS/HSM，插件代码不变。
- **状态存储不可用导致启动失败** → 与当前密钥表初始化失败一致；错误只记录归一化原因，不输出密钥内容。
- **多节点首次启动竞争** → 唯一键 + `putIfAbsent` + 读回获胜值；增加并发测试。
- **`state_value` 使用 TEXT** → RSA 2048 私钥 + 证书约 4KB，远小于 64KB；未来多密钥 bundle 若接近上限再改 `MEDIUMTEXT`。
- **删除 `ApplicationPluginBootstrap.dataSource()` 是破坏性契约变更** → 全仓只有 SAML 使用；同步更新构造函数、宿主装配和测试。
- **`plugin_state` 表名较通用** → 唯一键包含 `plugin_id`，当前应用/认证/通知插件标识全局唯一；后续若出现跨类型同名插件，可在 `plugin_id` 前加类型前缀，不改变契约。
- **多租户未实现** → `scope` 已预留，当前只写 `global`；未来加租户时需要同时设计租户级 metadata/entityID，不能只改 scope。

## Migration Plan

1. 修改 `schema.sql`：新增 `plugin_state`，删除 `saml_idp_signing_key`。
2. 删除并重建开发数据库；不迁移旧密钥。
3. 部署新版本；首次启动生成新密钥并写入 `plugin_state`。
4. 让每个 SP 重新拉取 `GET /application/saml/metadata` 并重启/刷新信任。
5. 验证 SP 发起和 IdP 发起两条链路。
6. 回滚：恢复旧代码并重建数据库；旧版本会重新生成 `saml_idp_signing_key`，SP 再次重新拉取 metadata。

## Open Questions

无。OIDC 密钥持久化和多租户 metadata 是后续独立 change，不影响本次接口、spec 和任务拆分。

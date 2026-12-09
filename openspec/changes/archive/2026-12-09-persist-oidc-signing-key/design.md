# Design

## Context

见 `proposal.md` 的 Why。当前约束：

- `OidcKeyService` 在构造函数中用 `RSAKeyGenerator` 生成 2048 位 RSA 密钥，`kid` 为随机 UUID，密钥只存在进程内。
- `OidcJwksController` 只发布当前公钥；`id_token` 的 `kid` 与 JWKS 必须匹配。
- `id_token` 默认 TTL 为 300 秒，但客户端可能缓存 JWKS、保存 `id_token` 或在离线场景验签。
- identity-hub 支持多实例，但当前每个节点的 OIDC 密钥不同，JWKS 与 token 端点可能落在不同节点。
- `ApplicationPluginStateStore` 和中央 `plugin_state` 表已存在，SAML 已使用同一机制持久化签名密钥。

## Goals / Non-Goals

**Goals:**

- OIDC `id_token` 签名密钥跨重启稳定，重启不再意外轮换。
- 多实例共享同一密钥和同一 JWKS。
- `kid` 稳定且符合 JWK 规范。
- 插件仍不直接访问数据库，不新增数据库表。

**Non-Goals:**

- 不实现多密钥 JWKS 的重叠轮换；显式轮换仍是单密钥硬切换。
- 不引入外部 KMS/HSM。
- 不实现多租户 issuer 或按应用实例分密钥。
- 不改变 discovery、JWKS、token、userinfo 的路径与响应结构。

## Decisions

### D1: 复用 `ApplicationPluginStateStore`，不新建 OIDC 专用表

状态键：

```
pluginId  = "oidc"
scope     = "global"
stateKey  = "oidc-id-token-signing"
```

- 与 SAML 的 `saml-idp-signing` 使用不同 stateKey，满足密钥用途隔离。
- 不把密钥放进 `application_plugin_instance`：OIDC 密钥是 issuer/租户级签名身份，不是单个 OIDC client 的配置。
- 不新增 `oidc_signing_key` 表：`plugin_state` 已经由宿主 schema 拥有，插件通过契约读写。

**替代方案：**

- 继续进程内生成：拒绝，重启轮换和多实例不一致。
- 直接 JDBC 写库：拒绝，重新引入插件数据库依赖。
- 外部 keystore/PEM：本次不做，状态存储实现后续可替换为 KMS/HSM。

### D2: 持久化完整 Nimbus `RSAKey` 的 JWK JSON

存储值：

```json
{
  "kty": "RSA",
  "use": "sig",
  "alg": "RS256",
  "kid": "<RFC 7638 thumbprint>",
  "n": "...",
  "e": "AQAB",
  "d": "...",
  "p": "...",
  "q": "...",
  "dp": "...",
  "dq": "...",
  "qi": "..."
}
```

- `RSAKey.toJSONString()` 包含私钥参数；`RSAKey.parse(json)` 可完整还原签名密钥。
- 宿主只把它当作不透明字符串，不解析 JWK 字段。
- 不分别存储私钥和公钥：单值写入保证原子性，也避免两行状态不一致。
- `TEXT` 足够容纳 RSA 2048 JWK（约 2KB）。

**替代方案：**

- 存储 PKCS8 + 公钥：需要自定义序列化，JWK 已经是 OIDC 原生格式。
- 只存私钥、启动时重建公钥：增加派生步骤，不必要。

### D3: `kid` 使用 RFC 7638 JWK thumbprint

生成流程：

```java
RSAKey generated = new RSAKeyGenerator(2048)
        .keyUse(KeyUse.SIGNATURE)
        .algorithm(JWSAlgorithm.RS256)
        .generate();
RSAKey key = new RSAKey.Builder(generated)
        .keyIDFromThumbprint()
        .build();
```

- `keyIDFromThumbprint()` 生成基于公钥参数的稳定标识；同一密钥永远得到同一 `kid`。
- 不再使用随机 UUID；重启、多实例、重新解析 JWK 都不会改变 `kid`。
- `id_token` 头部和 JWKS 都使用同一个 `kid`。

**替代方案：**

- 持久化随机 `kid`：也能稳定，但重启后如果密钥被重新生成（例如状态丢失），`kid` 会变化；thumbprint 更符合 JWK 标准。
- 使用证书指纹：OIDC 不需要 X.509 证书，JWK thumbprint 更直接。

### D4: 加载/生成/竞争流程与 SAML 保持一致

```java
initialize()
  existing = stateStore.get("oidc", "global", "oidc-id-token-signing")
  if existing present: return RSAKey.parse(existing)
  generated = generateKeyWithThumbprintKid()
  inserted = stateStore.putIfAbsent(..., generated.toJSONString())
  if inserted: return generated
  return stateStore.get(...).map(RSAKey::parse).orElseThrow(...)
```

并发首次启动：

```
Node A: get -> empty -> generate K_A -> putIfAbsent(K_A) -> true  -> use K_A
Node B: get -> empty -> generate K_B -> putIfAbsent(K_B) -> false -> get -> K_A -> use K_A
```

- 未抢到写入的节点必须使用获胜值，否则不同节点会发布不同 JWKS。
- 解析失败只抛出归一化的 `IllegalStateException`，不输出私钥或 JWK 内容。
- `OidcPluginAutoConfiguration` 注入 `ApplicationPluginStateStore`；Nimbus 的 JWK 解析不需要额外 JSON 处理器。

### D5: 公开端点保持不变

- `/application/oidc/jwks` 仍只发布当前公钥，字段仍为 `kty/use/kid/alg/n/e`。
- `/application/oidc/token` 仍用同一密钥签 `id_token`。
- `/application/oidc/...` 的 discovery、issuer、路径不变。
- 本次只改变密钥来源和稳定性，不改变协议响应结构。

### D6: 显式轮换仍是单密钥硬切换

- 替换 `oidc-id-token-signing` 状态值后，下次启动使用新密钥；JWKS 立即只剩新公钥。
- 旧 `id_token` 在有效期内可能无法验签；客户端需要重新拉取 JWKS。
- 多密钥 JWKS 重叠轮换是后续独立增强：需要把状态值从单 JWK 扩展为 key set，并在 JWKS 中同时发布 active/next/retired 公钥。

## Risks / Trade-offs

- **私钥进入 `plugin_state`，数据库泄露仍会暴露** → 与 SAML 相同；状态存储实现后续可替换为 KMS/HSM，插件代码不变。
- **状态存储不可用导致启动失败** → 与 SAML 一致；错误只记录归一化原因，不输出密钥材料。
- **首次升级后 JWKS 变化一次** → 旧密钥从未持久化，无法恢复；发布说明要求客户端重新拉取 JWKS。之后重启不再变化。
- **客户端缓存 JWKS** → 密钥稳定后缓存是安全的；显式轮换仍需客户端刷新。本次不新增缓存头，后续可加 `Cache-Control` 与 `ETag`。
- **多实例首次启动竞争** → 唯一键 + `putIfAbsent` + 读回获胜值；增加并发测试。
- **JWK JSON 体积** → RSA 2048 约 2KB，远小于 `TEXT` 上限；未来多密钥 key set 再评估 `MEDIUMTEXT`。
- **多租户未实现** → `scope` 已预留；未来加租户时使用 `tenant:<id>`，并同时设计租户级 issuer/JWKS。
- **`kid` 变化规则** → 使用 thumbprint 后，只有密钥材料变化才会改变 `kid`；状态丢失/显式轮换时客户端需要刷新 JWKS。

## Migration Plan

1. 部署新版本；`OidcKeyService` 首次启动读取 `plugin_state`。
2. 状态不存在时生成密钥并写入 `plugin_state`；之后重启复用。
3. 让 OIDC 客户端重新拉取一次 JWKS（首次升级会换 key）。
4. 验证多实例：任一节点签发的 `id_token` 能被其他节点 JWKS 验证。
5. 回滚：恢复旧代码会重新使用进程内密钥；`plugin_state` 中的 OIDC 行保留但不再被旧代码读取，不影响其他插件。

## Open Questions

无。多密钥 JWKS 重叠轮换、KMS/HSM 与多租户 issuer 是后续独立 change，不影响本次接口与任务拆分。

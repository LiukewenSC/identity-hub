# Proposal

## Why

`OidcKeyService` 当前在每次启动时生成新的 RSA 密钥和随机 `kid`，只保存在进程内存中。结果是每次重启都会发生一次**意外密钥轮换**：缓存了 JWKS 的客户端可能无法验签，旧 `id_token` 在有效期内也无法再用新 JWKS 验证。

多实例部署时问题更严重：每个节点各生成一把密钥，JWKS 端点和 token 端点一旦被负载均衡到不同节点，客户端拿到的公钥无法验证另一节点签发的 `id_token`。

上一变更已经引入 `ApplicationPluginStateStore` 和中央 `plugin_state` 表，OIDC 插件可以复用它们持久化签名密钥，而不重新引入数据库依赖。

## What Changes

- `OidcKeyService` 改为通过 `ApplicationPluginStateStore` 读写签名密钥，状态键为 `pluginId=oidc`、`scope=global`、`stateKey=oidc-id-token-signing`。
- 持久化 Nimbus `RSAKey` 的 JWK JSON（含 `kid` 与私钥参数）；宿主对状态值保持不透明。
- 首次启动生成密钥后使用 `putIfAbsent`；竞争失败方读取已获胜的密钥，保证多实例发布同一 JWKS。
- `kid` 改为稳定标识（RFC 7638 JWK thumbprint），重启和多实例下保持一致。
- `OidcPluginAutoConfiguration` 注入 `ApplicationPluginStateStore`；不新增数据库表，插件仍不直接访问数据库。
- 保持 discovery、JWKS、token、userinfo 的公开端点与响应格式不变；首次升级后会重新生成并持久化一把密钥，客户端需重新拉取一次 JWKS。
- **不在本次范围**：多密钥 JWKS 重叠轮换、外部 KMS/HSM、多租户 issuer、按应用实例分密钥。显式轮换仍是替换状态值后的单密钥切换。

## Capabilities

### New Capabilities

无。OIDC 签名密钥属于既有 `oidc-application-plugin` 能力，本次只补充持久化与稳定性契约。

### Modified Capabilities

- `oidc-application-plugin`：新增 `id_token` 签名密钥跨重启复用、多实例共享、并发首次生成与稳定 `kid` 的要求。

## Impact

- 模块：`application-plugin-oidc`；复用 `application-plugin-core` 的 `ApplicationPluginStateStore`。
- 代码：`OidcKeyService`、`OidcPluginAutoConfiguration`、OIDC 密钥测试与文档。
- 依赖：不新增数据库驱动或 JDBC 依赖；`plugin_state` 表已存在。
- 接口：discovery、JWKS、token、userinfo 路径与响应结构不变；JWKS 的 `kid` 在重启和多实例间保持稳定。
- 数据：新增一行 `plugin_state`（`plugin_id=oidc`、`state_scope=global`、`state_key=oidc-id-token-signing`）；无 schema 变更。
- 安全：私钥以宿主不透明状态保存，风险与 SAML 密钥一致；后续可将状态存储实现替换为 KMS/HSM。
- 兼容性：升级后的首次启动会生成并持久化新密钥，旧进程内密钥无法恢复；客户端需重新拉取一次 JWKS。之后重启不再轮换。

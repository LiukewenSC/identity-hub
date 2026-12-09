# Spec Delta

## ADDED Requirements

### Requirement: id_token 签名密钥必须持久化并可跨重启复用

系统 SHALL 通过宿主 `ApplicationPluginStateStore` 持久化 `id_token` 签名密钥，状态键 MUST 为 `pluginId=oidc`、`scope=global`、`stateKey=oidc-id-token-signing`。后续启动与所有实例 MUST 复用同一密钥和 `kid`；插件 MUST NOT 直接访问数据库。

#### Scenario: 首次启动生成并持久化密钥

- **WHEN** OIDC 插件首次在没有 `oidc-id-token-signing` 状态的状态存储上启动
- **THEN** 系统 MUST 生成 RSA 签名密钥并持久化
- **AND** JWKS MUST 发布对应公钥与 `kid`
- **AND** 之后签发的 `id_token` MUST 使用该密钥

#### Scenario: 重启复用密钥与 kid

- **WHEN** OIDC 插件在已有 `oidc-id-token-signing` 状态的状态存储上重启
- **THEN** JWKS 中的公钥与 `kid` MUST 保持不变
- **AND** 重启前签发且在有效期内的 `id_token` MUST 仍能通过 JWKS 验签

#### Scenario: 多实例共享同一 JWKS

- **WHEN** 多个 identity-hub 实例连接同一状态存储并共同提供 OIDC 端点
- **THEN** 所有实例 MUST 使用同一把 `id_token` 签名密钥
- **AND** 任一实例 token 端点签发的 `id_token` MUST 能被其他实例 JWKS 端点的响应验证

#### Scenario: 并发首次启动只产生一把密钥

- **WHEN** 多个实例同时首次启动且都没有签名密钥
- **THEN** `putIfAbsent` MUST 只允许一个实例写入密钥
- **AND** 未写入成功的实例 MUST 读取并使用已写入的密钥
- **AND** 所有实例发布的 JWKS MUST 包含相同的公钥与 `kid`

#### Scenario: 插件不直接访问数据库

- **WHEN** 检查 `application-plugin-oidc` 的源码与构建依赖
- **THEN** MUST NOT 包含 JDBC、`DataSource` 或直接 SQL
- **AND** 签名密钥 MUST 只通过 `ApplicationPluginStateStore` 读写

#### Scenario: SAML 与 OIDC 签名密钥隔离

- **WHEN** SAML 与 OIDC 同时需要签名密钥
- **THEN** OIDC MUST 使用 `oidc-id-token-signing` 用途
- **AND** SAML MUST 使用自己的 `saml-idp-signing` 用途
- **AND** 两者 MUST NOT 共用私钥材料

#### Scenario: 显式密钥轮换

- **WHEN** `oidc-id-token-signing` 状态被删除或替换
- **THEN** 下次启动 MUST 生成或加载新的签名密钥
- **AND** JWKS 中的公钥与 `kid` MUST 变化
- **AND** 客户端 MUST 重新拉取 JWKS 后才能验证新签发的 `id_token`

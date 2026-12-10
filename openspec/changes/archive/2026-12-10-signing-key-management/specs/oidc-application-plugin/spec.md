# Spec Delta

## MODIFIED Requirements

### Requirement: JWKS 必须发布当前签名公钥

系统 SHALL 提供 JWKS 端点，发布当前 `id_token` 签名密钥集中所有可验签公钥：`ACTIVE`、`NEXT` 与 `RETIRED`。每把公钥 MUST 包含 `kty=RSA`、`use=sig`、`kid` 与 `alg=RS256`，且 MUST NOT 包含私钥材料。`DISABLED` 与 `DESTROYED` 密钥 MUST NOT 出现在 JWKS 中。`id_token` MUST 使用 `ACTIVE` 密钥签名，其 `kid` MUST 对应 JWKS 中的 `ACTIVE` 公钥。

#### Scenario: SP 通过 JWKS 验签

- **WHEN** SP 拉取 discovery 中的 JWKS 地址
- **THEN** 响应 MUST 包含可用于验证 `id_token` 的 RSA 公钥
- **AND** MUST NOT 返回私钥参数

#### Scenario: 密钥标识匹配

- **WHEN** SP 使用 JWKS 验证 `id_token`
- **THEN** `id_token` 头部的 `kid` MUST 对应 JWKS 中的一把公钥
- **AND** 签名 MUST 验证通过

#### Scenario: 轮转期间发布多把公钥

- **WHEN** 密钥集同时包含 `ACTIVE`、`NEXT` 与 `RETIRED` 密钥
- **THEN** JWKS MUST 同时发布这些密钥的公钥
- **AND** 每把公钥 MUST 带有各自的 `kid`

#### Scenario: 停用后移除公钥

- **WHEN** 一把密钥被停用或销毁
- **THEN** JWKS MUST NOT 再发布该密钥的公钥
- **AND** 其他可验签公钥 MUST 保持可用

#### Scenario: 紧急轮转后只保留新公钥

- **WHEN** 管理员执行紧急轮转
- **THEN** JWKS MUST 立即只发布新 `ACTIVE` 密钥及仍处于 `NEXT`/`RETIRED` 的公钥
- **AND** 旧 `ACTIVE` 公钥 MUST NOT 再出现

### Requirement: id_token 签名密钥必须持久化并可跨重启复用

系统 SHALL 通过宿主 `ApplicationPluginStateService` 持久化 `id_token` 签名密钥集，状态键 MUST 为 `pluginId=oidc`、`scope=global`、`stateKey=oidc-id-token-signing`。密钥集 MUST 支持 `NEXT`、`ACTIVE`、`RETIRED`、`DISABLED` 与 `DESTROYED` 状态，同一时间 MUST 只有一把 `ACTIVE` 私钥用于签名。后续启动与所有实例 MUST 复用同一密钥集和相同 `kid`；插件 MUST NOT 直接访问数据库。

#### Scenario: 首次启动生成并持久化密钥

- **WHEN** OIDC 插件首次在没有 `oidc-id-token-signing` 状态的状态存储上启动
- **THEN** 系统 MUST 生成 RSA 签名密钥并持久化为单 key 的密钥集
- **AND** JWKS MUST 发布对应公钥与 `kid`
- **AND** 之后签发的 `id_token` MUST 使用该 `ACTIVE` 密钥

#### Scenario: 重启复用密钥与 kid

- **WHEN** OIDC 插件在已有 `oidc-id-token-signing` 状态的状态存储上重启
- **THEN** JWKS 中的公钥与 `kid` MUST 保持不变
- **AND** 重启前签发且在有效期内的 `id_token` MUST 仍能通过 JWKS 验签

#### Scenario: 多实例共享同一 JWKS

- **WHEN** 多个 identity-hub 实例连接同一状态存储并共同提供 OIDC 端点
- **THEN** 所有实例 MUST 使用同一密钥集
- **AND** 任一实例 token 端点签发的 `id_token` MUST 能被其他实例 JWKS 端点的响应验证

#### Scenario: 并发首次启动只产生一把密钥

- **WHEN** 多个实例同时首次启动且都没有签名密钥
- **THEN** `putIfAbsent` MUST 只允许一个实例写入密钥集
- **AND** 未写入成功的实例 MUST 读取并使用已写入的密钥集
- **AND** 所有实例发布的 JWKS MUST 包含相同的公钥与 `kid`

#### Scenario: 插件不直接访问数据库

- **WHEN** 检查 `application-plugin-oidc` 的源码与构建依赖
- **THEN** MUST NOT 包含 JDBC、`DataSource` 或直接 SQL
- **AND** 签名密钥集 MUST 只通过 `ApplicationPluginStateService` 读写

#### Scenario: SAML 与 OIDC 签名密钥隔离

- **WHEN** SAML 与 OIDC 同时需要签名密钥
- **THEN** OIDC MUST 使用 `stateKey=oidc-id-token-signing`
- **AND** SAML MUST 使用自己的 `stateKey=saml-idp-signing`
- **AND** 两者 MUST NOT 共用私钥材料

#### Scenario: 显式密钥轮换

- **WHEN** 管理员通过签名密钥管理接口执行轮转并激活新密钥
- **THEN** 轮转 MUST 先生成 `NEXT` 并在 JWKS 中发布其公钥
- **AND** 激活后新签发的 `id_token` MUST 使用新的 `ACTIVE` 密钥
- **AND** 原 `ACTIVE` MUST 转为 `RETIRED`
- **AND** JWKS MUST 同时包含新旧公钥
- **AND** 管理员 MUST 可以在宽限期后停用旧密钥

#### Scenario: 紧急轮转立即替换 ACTIVE

- **WHEN** 管理员执行紧急轮转
- **THEN** 新 `ACTIVE` 密钥 MUST 立即用于签发 `id_token`
- **AND** 旧 `ACTIVE` MUST 转为 `DISABLED` 并从 JWKS 移除
- **AND** 旧密钥签发的 `id_token` 在到期前仍可能在已缓存 JWKS 的客户端上通过验签

#### Scenario: 停用与销毁后不再签名

- **WHEN** 一把 OIDC 密钥被停用或销毁
- **THEN** 该密钥 MUST NOT 用于签发新的 `id_token`
- **AND** 其公钥 MUST NOT 出现在 JWKS 中

#### Scenario: 旧单密钥格式不再支持

- **WHEN** 插件启动时读取到旧版单密钥 JWK JSON
- **THEN** 插件启动 MUST 失败
- **AND** MUST NOT 迁移旧格式或静默生成新密钥
- **AND** 运维 MUST 删除旧状态或重建数据库后才能启动

#### Scenario: 损坏的密钥集不得静默换钥

- **WHEN** 持久化密钥集 JSON 无法解析或校验失败
- **THEN** 插件启动 MUST 失败
- **AND** MUST NOT 静默生成新密钥替换损坏状态

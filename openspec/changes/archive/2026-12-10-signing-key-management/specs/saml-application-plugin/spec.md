# Spec Delta

## MODIFIED Requirements

### Requirement: IdP metadata 必须发布可被标准 SP 消费的端点与签名证书

系统 SHALL 提供 `GET /application/saml/metadata`，返回 SAML 2.0 EntityDescriptor。文档 MUST 包含 entityID、IDPSSODescriptor、签名证书、HTTP-Redirect SingleSignOnService、NameIDFormat，并 MUST 显式声明 `WantAuthnRequestsSigned`。文档 MUST 发布密钥集中所有可验签证书（`ACTIVE`、`NEXT`、`RETIRED`），`ACTIVE` 证书 MUST 排在第一位；`DISABLED` 与 `DESTROYED` 证书 MUST NOT 发布。文档 MUST NOT 包含私钥材料；本次 MUST NOT 发布 SingleLogoutService。

#### Scenario: SP 拉取 metadata

- **WHEN** 标准 SP 访问 `/application/saml/metadata`
- **THEN** 响应 MUST 是合法 SAML 2.0 metadata XML
- **AND** `SingleSignOnService` MUST 指向 `/application/saml/authorize`
- **AND** `ACTIVE` 签名证书 MUST 与当前断言签名密钥对应

#### Scenario: metadata 不泄露私钥

- **WHEN** 任何人访问 metadata
- **THEN** 响应 MUST NOT 包含私钥、密钥库口令或对称密钥

#### Scenario: 未发布 SLO

- **WHEN** SP 解析 metadata
- **THEN** 文档 MUST NOT 包含 SingleLogoutService
- **AND** SP 的本地登出 MUST 不依赖 identity-hub 的 SLO 端点

#### Scenario: 轮转期间发布多张证书

- **WHEN** 密钥集同时包含 `ACTIVE`、`NEXT` 与 `RETIRED` 密钥
- **THEN** metadata MUST 同时发布这些密钥的证书
- **AND** `ACTIVE` 证书 MUST 排在第一位

#### Scenario: 停用后移除证书

- **WHEN** 一把 SAML 密钥被停用或销毁
- **THEN** metadata MUST NOT 再发布该密钥的证书
- **AND** 其他可验签证书 MUST 保持可用

#### Scenario: 紧急轮转后只保留新证书

- **WHEN** 管理员执行紧急轮转
- **THEN** metadata MUST 立即只发布新 `ACTIVE` 证书及仍处于 `NEXT`/`RETIRED` 的证书
- **AND** 旧 `ACTIVE` 证书 MUST NOT 再出现

### Requirement: 签名密钥必须持久化并可跨重启复用

系统 SHALL 通过宿主提供的 `ApplicationPluginStateService` 持久化 SAML IdP 签名密钥集，状态键 MUST 为 `pluginId=saml`、`scope=global`、`stateKey=saml-idp-signing`。密钥集 MUST 支持 `NEXT`、`ACTIVE`、`RETIRED`、`DISABLED` 与 `DESTROYED` 状态，同一时间 MUST 只有一把 `ACTIVE` 私钥用于签名。首次启动时如无状态 MUST 生成 RSA 2048 自签密钥与证书；后续启动与所有实例 MUST 复用同一密钥集。私钥 MUST NOT 出现在响应、日志或 metadata 中。插件 MUST NOT 直接访问数据库。该密钥集是 IdP/租户级签名身份，MUST NOT 随应用实例增删、停用或重建而变化。

#### Scenario: 首次启动生成密钥

- **WHEN** 插件首次在没有 `saml-idp-signing` 状态的状态存储上启动
- **THEN** 系统 MUST 生成 RSA 2048 密钥与自签证书并持久化为单 key 的密钥集
- **AND** metadata 与断言签名 MUST 使用该 `ACTIVE` 密钥

#### Scenario: 重启复用密钥

- **WHEN** 插件在已有 `saml-idp-signing` 状态的状态存储上重启
- **THEN** metadata 中的证书 MUST 保持不变

#### Scenario: 私钥不外泄

- **WHEN** 检查 metadata、错误响应与应用日志
- **THEN** MUST NOT 出现私钥材料或密钥库口令

#### Scenario: 并发首次启动

- **WHEN** 多个应用实例同时首次启动且都没有签名密钥
- **THEN** `putIfAbsent` MUST 只允许一个实例写入密钥集
- **AND** 其他实例 MUST 读取并使用已写入的密钥集
- **AND** 所有实例发布的 metadata 证书 MUST 相同

#### Scenario: 应用实例增删不改变签名密钥

- **WHEN** 管理员创建、停用、删除或重建 SAML 应用实例
- **THEN** 全局 `saml-idp-signing` 密钥集 MUST 保持不变
- **AND** 已发布的 metadata 证书 MUST NOT 因此变化

#### Scenario: 插件不直接访问数据库

- **WHEN** 检查 `application-plugin-saml` 的源码与构建依赖
- **THEN** MUST NOT 包含 JDBC、`DataSource`、SQL 或 `saml_idp_signing_key` 表访问
- **AND** 持久密钥集 MUST 只通过 `ApplicationPluginStateService` 读写

#### Scenario: SAML 与 OIDC 签名密钥隔离

- **WHEN** SAML 与 OIDC 同时需要签名密钥
- **THEN** SAML MUST 使用 `stateKey=saml-idp-signing`
- **AND** OIDC `id_token` MUST 使用自己的签名密钥
- **AND** 两者 MUST NOT 共用私钥材料

#### Scenario: 密钥轮换

- **WHEN** 管理员通过签名密钥管理接口执行轮转并激活新密钥
- **THEN** 轮转 MUST 先生成 `NEXT` 并在 metadata 中发布其证书
- **AND** 激活后新签发的断言 MUST 使用新的 `ACTIVE` 密钥
- **AND** 原 `ACTIVE` MUST 转为 `RETIRED`
- **AND** metadata MUST 同时包含新旧证书
- **AND** 管理员 MUST 可以在宽限期后停用旧密钥

#### Scenario: 紧急轮转立即替换 ACTIVE

- **WHEN** 管理员执行紧急轮转
- **THEN** 新 `ACTIVE` 密钥 MUST 立即用于签发断言
- **AND** 旧 `ACTIVE` MUST 转为 `DISABLED` 并从 metadata 移除
- **AND** 旧密钥签发的断言在到期前仍可能在已缓存 metadata 的 SP 上通过验签

#### Scenario: 停用与销毁后不再签名

- **WHEN** 一把 SAML 密钥被停用或销毁
- **THEN** 该密钥 MUST NOT 用于签发新的断言
- **AND** 其证书 MUST NOT 出现在 metadata 中

#### Scenario: 旧单密钥格式不再支持

- **WHEN** 插件启动时读取到旧版 `{privateKey, certificate}` 单密钥状态
- **THEN** 插件启动 MUST 失败
- **AND** MUST NOT 迁移旧格式或静默生成新密钥
- **AND** 运维 MUST 删除旧状态或重建数据库后才能启动

#### Scenario: 损坏的密钥集不得静默换钥

- **WHEN** 持久化密钥集 JSON 无法解析或校验失败
- **THEN** 插件启动 MUST 失败
- **AND** MUST NOT 静默生成新密钥替换损坏状态

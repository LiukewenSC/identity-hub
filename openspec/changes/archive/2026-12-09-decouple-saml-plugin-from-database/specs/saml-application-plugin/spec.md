# Spec Delta

## MODIFIED Requirements

### Requirement: 签名密钥必须持久化并可跨重启复用

系统 SHALL 在首次启动时生成 RSA 2048 自签签名密钥与证书，并通过宿主提供的 `ApplicationPluginStateStore` 持久化到中央 `plugin_state`；状态键 MUST 为 `pluginId=saml`、`scope=global`、`stateKey=saml-idp-signing`。后续启动 MUST 复用同一密钥；metadata 与断言签名 MUST 使用同一证书。私钥 MUST NOT 出现在响应、日志或 metadata 中。插件 MUST NOT 直接访问数据库。该密钥是 IdP/租户级签名身份，MUST NOT 随应用实例增删、停用或重建而变化。

#### Scenario: 首次启动生成密钥

- **WHEN** 插件首次在没有 `saml-idp-signing` 状态的状态存储上启动
- **THEN** 系统 MUST 生成密钥与自签证书并持久化
- **AND** metadata 与断言签名 MUST 使用该证书

#### Scenario: 重启复用密钥

- **WHEN** 插件在已有 `saml-idp-signing` 状态的状态存储上重启
- **THEN** metadata 中的证书 MUST 保持不变

#### Scenario: 私钥不外泄

- **WHEN** 检查 metadata、错误响应与应用日志
- **THEN** MUST NOT 出现私钥材料或密钥库口令

#### Scenario: 并发首次启动

- **WHEN** 多个应用实例同时首次启动且都没有签名密钥
- **THEN** `putIfAbsent` MUST 只允许一个实例写入密钥
- **AND** 其他实例 MUST 读取并使用已写入的密钥
- **AND** 所有实例发布的 metadata 证书 MUST 相同

#### Scenario: 应用实例增删不改变签名密钥

- **WHEN** 管理员创建、停用、删除或重建 SAML 应用实例
- **THEN** 全局 `saml-idp-signing` 密钥 MUST 保持不变
- **AND** 已发布的 metadata 证书 MUST NOT 因此变化

#### Scenario: 插件不直接访问数据库

- **WHEN** 检查 `application-plugin-saml` 的源码与构建依赖
- **THEN** MUST NOT 包含 JDBC、`DataSource`、SQL 或 `saml_idp_signing_key` 表访问
- **AND** 持久密钥 MUST 只通过 `ApplicationPluginStateStore` 读写

#### Scenario: SAML 与 OIDC 签名密钥隔离

- **WHEN** SAML 与 OIDC 同时需要签名密钥
- **THEN** SAML MUST 使用 `saml-idp-signing` 用途
- **AND** OIDC `id_token` MUST 使用自己的签名密钥
- **AND** 两者 MUST NOT 共用私钥材料

#### Scenario: 密钥轮换

- **WHEN** `saml-idp-signing` 状态被删除或替换
- **THEN** 下次启动 MUST 生成或加载新的签名密钥
- **AND** metadata 中的证书 MUST 变化
- **AND** SP MUST 重新拉取 metadata 后才能继续校验签名

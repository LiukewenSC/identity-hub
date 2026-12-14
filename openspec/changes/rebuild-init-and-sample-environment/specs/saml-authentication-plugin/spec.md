# Spec Delta

## MODIFIED Requirements

### Requirement: 默认 SAML 认证源必须可直接对接本地 kw-idp-simple

系统 SHALL 在 sample 初始化数据中提供一个默认启用的 SAML 认证源实例，预配置本地 `kw-idp-simple`（`http://localhost:9010`）的 `identity-hub-sp` 应用参数。实例 MUST 使用 `idpEntityId=idp-demo3`、`idpSsoUrl=http://localhost:9010/saml/sso`、`spEntityId=identity-hub-sp` 与 identity-hub 的 SAML 回调地址，并 MUST 使用该 IdP 应用当前的签名证书。默认实例 MUST 只在显式启用 sample 环境时出现，且 MUST 出现在第一步公开认证源列表，MUST NOT 暴露证书以外的私有配置。

#### Scenario: 不启用 sample 时没有默认 SAML 实例

- **WHEN** 操作者只执行基础初始化
- **THEN** 公开第一步认证源列表 MUST NOT 包含 `saml` 实例
- **AND** 管理员 MAY 通过管理端手工创建 SAML 认证源

#### Scenario: 新库启动后出现默认 SAML 认证源

- **WHEN** 操作者执行 sample 初始化并启动服务
- **THEN** 公开第一步认证源列表 MUST 包含 `saml` 实例
- **AND** 其交互类型 MUST 为跳转型
- **AND** 其 SP EntityID 与 ACS URL MUST 分别匹配 `identity-hub-sp` 与 identity-hub 的 SAML 回调地址

#### Scenario: 使用默认实例完成 kw-idp-simple 登录

- **WHEN** 用户从登录页选择 SAML 认证源并在 kw-idp-simple 使用本地账号完成登录
- **THEN** identity-hub MUST 使用该实例配置验签并回填认证轨迹
- **AND** 前端 MUST 能继续完成 `finish_first_auth` 与 `fetch_result`
- **AND** 最终本地用户 MUST 为 identity-hub 中与 NameID 匹配的账号

#### Scenario: IdP 证书轮换后的默认实例

- **WHEN** kw-idp-simple 为 `identity-hub-sp` 应用重新生成签名证书
- **THEN** 默认 SAML 实例 MUST 能通过管理端更新为新证书
- **AND** sample 种子中的证书 MUST 能按文档记录的方式同步更新

# Spec Delta

## ADDED Requirements

### Requirement: SAML 插件必须提供管理面配置 schema

SAML 插件 SHALL 随插件 JAR 提供 `META-INF/authentication-plugin/system_plugin_saml/schema.json`，声明 IdP EntityID、IdP SSO URL、SP EntityID、ACS URL、IdP 签名证书、NameID 格式与展示名属性。schema 的 `pluginId` MUST 与插件标识一致；IdP 签名证书 MUST 作为非密钥字段返回，使管理员可以查看和轮换证书。

#### Scenario: 管理端读取 SAML 配置字段

- **WHEN** 管理员选择 SAML 插件创建认证源
- **THEN** 管理页 MUST 按 schema 展示全部 SAML 配置字段
- **AND** IdP 签名证书 MUST 使用多行文本控件展示
- **AND** 必填字段 MUST 包含 IdP EntityID、IdP SSO URL、SP EntityID、ACS URL 与 IdP 签名证书

#### Scenario: 使用 schema 创建 SAML 实例

- **WHEN** 管理员提交满足 SAML schema 的配置值
- **THEN** 系统 MUST 创建实例并持久化配置
- **AND** 详情 MUST 返回证书等非密钥字段值
- **AND** 公开认证源列表 MUST NOT 包含这些配置值

#### Scenario: 缺少必填 SAML 配置

- **WHEN** 管理员创建 SAML 实例时缺少 IdP SSO URL 或签名证书
- **THEN** 系统 MUST 拒绝创建
- **AND** 错误 MUST 只标识字段与错误类型

### Requirement: 默认 SAML 认证源必须可直接对接本地 kw-idp-simple

系统 SHALL 在初始化数据中提供一个默认启用的 SAML 认证源实例，预配置本地 `kw-idp-simple`（`http://localhost:9010`）的既有 `identity-hub-sp` 应用参数。实例 MUST 使用 `idpEntityId=idp-demo3`、`idpSsoUrl=http://localhost:9010/saml/sso`、`spEntityId=identity-hub-sp` 与 identity-hub 的 SAML 回调地址，并 MUST 使用该 IdP 应用当前的签名证书。默认实例 MUST 出现在第一步公开认证源列表，且 MUST NOT 暴露证书以外的私有配置。

#### Scenario: 新库启动后出现默认 SAML 认证源

- **WHEN** 使用全新数据库启动服务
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
- **AND** 种子数据中的证书 MUST 能按文档记录的方式同步更新

# Spec Delta

## MODIFIED Requirements

### Requirement: SAML 应用必须通过独立应用插件注册

系统 SHALL 以应用插件标识 `saml` 提供 SAML IdP 能力。SAML 应用实例 MUST 以 SP entityID 作为 `applicationPluginInstanceKey`；宿主 MUST 只按插件标识与实例键做等值查找，MUST NOT 解释 `SAMLRequest`、`RelayState` 或断言字段。仅新增插件依赖与已启用应用实例 MUST 足以启用授权入口。

#### Scenario: 已注册 SAML 应用发起授权

- **WHEN** 请求访问 `/application/saml/authorize` 且携带的 SP entityID 对应一个已启用应用实例
- **THEN** 系统 MUST 把请求交给 SAML 应用插件处理
- **AND** MUST NOT 在宿主代码中解析 SAML 协议字段

#### Scenario: 未注册的 SAML 应用

- **WHEN** AuthnRequest 的 Issuer 没有对应已启用应用实例
- **THEN** 系统 MUST 拒绝授权
- **AND** MUST NOT 回退到其他应用

### Requirement: IdP 发起必须通过直接入口完成且不依赖 AuthnRequest

系统 SHALL 支持 `GET /application/saml/authorize?sp=<SP entityID>` 作为 IdP 发起入口。该入口 MUST 按 SP entityID 解析已启用应用，MUST 使用应用登记的 ACS 作为回跳目标，MAY 接受可选 `RelayState`。缺少或未知 `sp` 参数时 MUST 拒绝。

#### Scenario: IdP 直接发起

- **WHEN** 浏览器访问携带已登记 `sp` 的 IdP 发起入口
- **THEN** 系统 MUST 创建绑定该应用的登录态
- **AND** 登录完成后 MUST 向该应用 ACS 下发未请求响应

#### Scenario: 缺少 sp

- **WHEN** 访问 IdP 发起入口但没有 `SAMLRequest` 也没有 `sp` 参数
- **THEN** 系统 MUST 拒绝请求
- **AND** MUST NOT 创建登录态

#### Scenario: 未知 sp

- **WHEN** `sp` 参数没有对应已启用应用实例
- **THEN** 系统 MUST 拒绝请求
- **AND** MUST NOT 回退到其他应用

### Requirement: SP 接入必须通过真实标准 SP 验证

系统 SHALL 在管理员已创建与 `login-boot-sample` 的 Spring Security SAML SP 配置匹配（entityID 与 ACS）的应用实例时，能与该 SP 完成真实登录。SP 只通过配置接入，不修改其 Java 代码。SP 发起与 IdP 发起两种流程 MUST 都能完成，且 SP 的 `/api/me` MUST 返回登录用户。本系统不再以种子提供演示 SAML 应用实例，演示应用种子已删除。

#### Scenario: SP 发起联调成功

- **WHEN** identity-hub 与示例 SP 均已启动且已登记匹配的应用实例，浏览器从示例 SP 的 SAML 入口发起登录并完成 identity-hub 登录
- **THEN** 示例 SP MUST 通过签名、Audience、Destination 与 `InResponseTo` 校验
- **AND** `/api/me` MUST 返回 `admin`

#### Scenario: IdP 发起联调成功

- **WHEN** identity-hub 已有登录会话，浏览器访问 IdP 发起入口
- **THEN** 示例 SP MUST 接受未请求响应并建立会话
- **AND** `/api/me` MUST 返回 `admin`

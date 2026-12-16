# Spec Delta

## MODIFIED Requirements

### Requirement: 应用配置必须描述 ACS、NameID 与签名策略

每个 SAML 应用实例 MUST 提供 ACS 地址；MAY 配置 NameID 格式、NameID 属性来源、Audience 覆盖、是否签名 Response、SP 请求签名证书以及 SLO 地址（`sloUrl`）。SP 请求签名证书 MUST 为公钥证书材料，配置时 MUST 校验可解析，非法材料 MUST 拒绝该配置。NameID 属性来源 MUST 来自 `employeeNo`、`username`、`email` 或 `displayName`，MUST NOT 再接受旧的 `uuid`。配置缺失或非法时 MUST 拒绝授权，MUST NOT 回显配置内容。

#### Scenario: 合法配置

- **WHEN** 应用实例配置了合法 ACS、NameID 格式与属性来源
- **THEN** 系统 MUST 能据此校验 AuthnRequest 并生成断言

#### Scenario: ACS 缺失或非法

- **WHEN** 应用实例未配置 ACS 或 ACS 不是合法 URL
- **THEN** 系统 MUST 拒绝授权
- **AND** 错误响应 MUST NOT 包含应用配置原文

#### Scenario: 请求中的 ACS 与登记值不一致

- **WHEN** AuthnRequest 的 `AssertionConsumerServiceURL` 与应用实例登记的 ACS 不一致
- **THEN** 系统 MUST 拒绝授权
- **AND** MUST NOT 创建登录态

#### Scenario: 旧 uuid 属性来源

- **WHEN** 应用实例配置的 NameID 属性来源仍为 `uuid`
- **THEN** 系统 MUST 拒绝该配置
- **AND** MUST NOT 提示使用 `employeeNo` 或其他受支持字段

#### Scenario: SLO 地址登记

- **WHEN** 应用实例配置了合法的 `sloUrl`
- **THEN** 登出响应 MUST 以该地址为回送目标
- **AND** 未配置时 MUST 回落到该实例的 ACS 地址

#### Scenario: SP 签名证书不可解析

- **WHEN** 应用实例配置的 SP 请求签名证书不是可解析的 X.509 公钥证书
- **THEN** 系统 MUST 拒绝该配置
- **AND** MUST NOT 回显证书原文以外的配置内容

### Requirement: SP 发起的 SAML 登出必须校验 LogoutRequest 并回复 LogoutResponse

系统 SHALL 支持 SP 以 HTTP-Redirect 或 HTTP-POST 绑定把 LogoutRequest 送到 `/application/saml/logout`。插件 MUST 安全解码 XML 并校验 Version、ID、IssueInstant 时间窗口、NotOnOrAfter、Destination 与 Issuer 对应已启用实例。LogoutRequest 携带签名时 MUST 按下述分级处理：应用配置了 SP 签名证书的，签名 MUST 验签通过才可进入归属判定，验签失败 MUST 拒绝且 MUST NOT 终止会话；未配置证书的，带签名请求 MUST 明确拒绝（无可信公钥不得静默接受）。无签名请求按未验签进入归属判定。任一校验失败 MUST 拒绝且 MUST NOT 终止 IdP 会话。校验通过时 MUST 生成 LogoutResponse（回填 InResponseTo、回带 RelayState）作为终止后回跳指令发回 SP 的 SLO 地址（未登记 `sloUrl` 时回落 ACS），响应绑定 MUST 与请求绑定一致。

#### Scenario: Redirect 绑定合法 LogoutRequest 完成登出

- **WHEN** SP 以 HTTP-Redirect 绑定发送合法 LogoutRequest 且 SessionIndex 与当前 IdP 会话一致
- **THEN** 系统 MUST 终止 IdP 登录会话
- **AND** MUST 以 Redirect 绑定回送 Success 状态的 LogoutResponse 并回带 RelayState

#### Scenario: POST 绑定合法 LogoutRequest 完成登出

- **WHEN** SP 以 HTTP-POST 绑定发送合法 LogoutRequest 且 SessionIndex 与当前 IdP 会话一致
- **THEN** 系统 MUST 终止 IdP 登录会话
- **AND** MUST 以 POST 表单回送 LogoutResponse 到 SP 的 SLO 地址

#### Scenario: Destination 不匹配被拒绝

- **WHEN** LogoutRequest 的 Destination 不是当前 SAML 登出地址
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 终止 IdP 登录会话

#### Scenario: 过期请求被拒绝

- **WHEN** LogoutRequest 的 IssueInstant 超出允许窗口或 NotOnOrAfter 已过期
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 终止 IdP 登录会话

#### Scenario: 配置证书后签名无效的 LogoutRequest 被拒绝

- **WHEN** 应用已配置 SP 签名证书但 LogoutRequest 的签名验签失败
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 终止 IdP 登录会话

#### Scenario: 签名 LogoutRequest 不被静默接受

- **WHEN** 应用未配置 SP 签名证书且 LogoutRequest 携带 `Signature`/`SigAlg` 参数或 XML 内含 `Signature` 元素
- **THEN** 系统 MUST 明确拒绝该请求
- **AND** MUST NOT 终止 IdP 登录会话

#### Scenario: Issuer 未登记被拒绝

- **WHEN** LogoutRequest 的 Issuer 没有对应已启用应用实例
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 回退到其他应用或终止会话

#### Scenario: 登出失败不泄露协议材料

- **WHEN** LogoutRequest 因格式、时间或签名形态被拒绝
- **THEN** 错误响应与日志 MUST NOT 包含 `SAMLRequest` 原文
- **AND** MUST NOT 包含 `RelayState` 值

# Spec Delta

## MODIFIED Requirements

### Requirement: 应用配置必须描述 ACS、NameID 与签名策略

每个 SAML 应用实例 MUST 提供 ACS 地址；MAY 配置 NameID 格式、NameID 属性来源、Audience 覆盖、是否签名 Response 以及 SLO 地址（`sloUrl`）。NameID 属性来源 MUST 来自 `employeeNo`、`username`、`email` 或 `displayName`，MUST NOT 再接受旧的 `uuid`。配置缺失或非法时 MUST 拒绝授权，MUST NOT 回显配置内容。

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

### Requirement: IdP metadata 必须发布可被标准 SP 消费的端点与签名证书

系统 SHALL 提供 `GET /application/saml/metadata`，返回 SAML 2.0 EntityDescriptor。文档 MUST 包含 entityID、IDPSSODescriptor、签名证书、HTTP-Redirect SingleSignOnService、NameIDFormat，并 MUST 显式声明 `WantAuthnRequestsSigned`。文档 MUST 发布密钥集中所有可验签证书（`ACTIVE`、`NEXT`、`RETIRED`），`ACTIVE` 证书 MUST 排在第一位；`DISABLED` 与 `DESTROYED` 证书 MUST NOT 发布。文档 MUST NOT 包含私钥材料；文档 MUST 发布 SingleLogoutService，含 HTTP-Redirect 与 HTTP-POST 两种绑定，Location MUST 指向统一登出入口的 SAML 地址（`/application/saml/logout`）。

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
- **THEN** 文档 MUST 包含 SingleLogoutService 的 HTTP-Redirect 与 HTTP-POST 两个端点
- **AND** 两端点 Location MUST 均指向 `/application/saml/logout`
- **AND** SP 的本地登出 MUST 能把 LogoutRequest 送到该端点终止 IdP 会话
- **AND** 仍在本次发布前缓存的旧 metadata（不含 SingleLogoutService）执行本地登出的 SP MUST 不被要求调用不存在的 SLO 端点，其下次拉取 MUST 得到含 SingleLogoutService 的文档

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

## ADDED Requirements

### Requirement: SP 发起的 SAML 登出必须校验 LogoutRequest 并回复 LogoutResponse

系统 SHALL 支持 SP 以 HTTP-Redirect 或 HTTP-POST 绑定把 LogoutRequest 送到 `/application/saml/logout`。插件 MUST 安全解码 XML 并校验 Version、ID、IssueInstant 时间窗口、NotOnOrAfter、Destination 与 Issuer 对应已启用实例，签名形态请求 MUST 明确拒绝；任一校验失败 MUST 拒绝且 MUST NOT 终止 IdP 会话。校验通过时 MUST 生成 LogoutResponse（回填 InResponseTo、回带 RelayState）作为终止后回跳指令发回 SP 的 SLO 地址（未登记 `sloUrl` 时回落 ACS），响应绑定 MUST 与请求绑定一致。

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

#### Scenario: 签名 LogoutRequest 不被静默接受

- **WHEN** LogoutRequest 携带 `Signature`/`SigAlg` 参数或 XML 内含 `Signature` 元素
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

### Requirement: SAML 登出状态码必须反映会话归属判定

会话归属 MUST 以 LogoutRequest 的 SessionIndex 与当前会话标识比对为强绑定依据；SessionIndex 缺失时才以 NameID 比对兜底，且仅当该 NameID 格式可确定复算（persistent、emailAddress 或 unspecified 按配置属性源）并与当前用户一致时才视为归属一致。归属一致或浏览器已无 IdP 会话时，LogoutResponse 状态 MUST 为 Success；会话存在但归属不一致时 MUST 先经用户确认（确认前不得终止），确认后终止当前会话且 LogoutResponse 状态 MUST 为 PartialLogout。

#### Scenario: SessionIndex 命中回 Success

- **WHEN** LogoutRequest 的 SessionIndex 等于当前会话标识
- **THEN** LogoutResponse MUST 为 Success 状态
- **AND** 系统 MUST 终止该 IdP 会话

#### Scenario: 无 SessionIndex 时按可复算 NameID 命中回 Success

- **WHEN** LogoutRequest 未带 SessionIndex 且 NameID 与当前用户按其格式确定计算的值一致
- **THEN** LogoutResponse MUST 为 Success 状态

#### Scenario: 归属不一致先确认后回 PartialLogout

- **WHEN** 当前 IdP 会话存在但 LogoutRequest 的 SessionIndex 与 NameID 均不匹配当前会话
- **THEN** 系统 MUST 先呈现确认页且 MUST NOT 立即终止会话
- **AND** 用户确认后 MUST 终止当前会话并以 PartialLogout 状态回复 SP

#### Scenario: 已无会话时重复登出回 Success

- **WHEN** 浏览器已无 IdP 会话且收到合法 LogoutRequest
- **THEN** 系统 MUST 以 Success 状态回复 SP
- **AND** MUST NOT 返回错误

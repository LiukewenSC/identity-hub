# Spec Delta

## MODIFIED Requirements

### Requirement: 跳转型认证源必须通过统一扩展点接入

系统 SHALL 支持 `REDIRECT` 类型的认证源，认证主流程 MUST NOT 包含 OIDC 或 SAML 的协议分支。新增跳转型认证方式时，MUST NOT 要求修改登录状态机、会话建立或结果获取流程。通用回调入口 MUST 按 `enterpriseAuthId` 加载认证源实例并分发给对应跳转插件，MUST 支持 GET 与 POST 回调，且 MUST 将所选实例配置交给插件。

#### Scenario: 选择 OIDC 认证源后跳转外部授权地址

- **WHEN** 用户在登录页选择 OIDC 认证源并调用发起认证接口
- **THEN** 系统 MUST 返回可跳转的外部授权地址，前端 MUST 跳转该地址而非进入密码表单

#### Scenario: 未来注册 SAML 认证源不改变主流程接口

- **WHEN** 系统注册一个返回 SAML 授权地址的 `REDIRECT` 认证源
- **THEN** 登录页、发起认证、完成认证、建立会话和获取结果的接口序列 MUST 与 OIDC 登录保持一致

#### Scenario: 同一插件多个实例的回调被正确分发

- **WHEN** 两个 OIDC 实例分别收到各自 IdP 的回调
- **THEN** 系统 MUST 根据回调路径中的 `enterpriseAuthId` 加载对应实例
- **AND** MUST 使用该实例的插件配置完成回调校验

### Requirement: OIDC 授权请求必须使用授权码与完整 PKCE 保护

系统 SHALL 使用 Authorization Code 模式对接 OIDC，MUST 携带 PKCE `S256`、随机 `state` 和随机 `nonce`，MUST 使用当前认证源实例配置的精确回调 URI，并 MUST 请求该实例配置的 scope。未配置 scope 时，默认 scope MUST 为 `openid profile email`。授权端点 MUST 从当前实例 issuer 的标准 Discovery 文档获取。

#### Scenario: 发起 OIDC 授权

- **WHEN** 系统为一次有效 OIDC 认证生成授权 URL
- **THEN** URL MUST 包含 `response_type=code`、当前实例的 `client_id`、当前实例的精确 `redirect_uri`、当前实例的 `scope`、`state`、`nonce`、`code_challenge` 和 `code_challenge_method=S256`
- **AND** PKCE challenge MUST 与服务端保存的 code_verifier 对应

#### Scenario: 不同实例使用不同授权配置

- **WHEN** 两个 OIDC 实例使用不同 issuer 或客户端配置
- **THEN** 各自授权 URL MUST 使用各自 Discovery 文档中的授权端点和各自实例的客户端参数
- **AND** MUST NOT 串用另一实例的配置

#### Scenario: 回调地址未登记

- **WHEN** OIDC 授权请求使用的回调 URI 未在 IdP 客户端登记
- **THEN** 系统 MUST 将会话视为未建立，并向用户显示可理解的认证失败信息

### Requirement: OIDC 回调必须验证授权响应与 ID Token

系统 MUST 验证回调 state、授权码交换结果、ID Token 签名、issuer、audience、过期时间与 nonce。校验 MUST 使用当前认证源实例的 issuer 和 `clientId`。ID Token 的 JWKS 公钥 MUST 来自当前实例 issuer 的可信 Discovery 文档所指向的 `jwks_uri`，MUST NOT 硬编码单个密钥。Discovery 与 JWKS 缓存 MUST 按 issuer 和 `jwks_uri` 隔离，MUST NOT 导致不同 IdP 配置串用。

#### Scenario: 合法 OIDC 回调

- **WHEN** 回调携带有效 code 和 state，令牌交换成功，且 ID Token 通过全部校验
- **THEN** 系统 MUST 将对应认证轨迹标记为认证成功，并保存 `sub`、用户名、显示名等身份信息

#### Scenario: 不同实例的 ID Token audience 校验

- **WHEN** 某 OIDC 实例收到为其 `clientId` 签发的 ID Token
- **THEN** 系统 MUST 使用该实例的 `clientId` 校验 audience
- **AND** MUST NOT 使用另一实例的 `clientId`

#### Scenario: state 不匹配

- **WHEN** 回调 state 与协议上下文不匹配
- **THEN** 系统 MUST 拒绝认证，MUST NOT 回填成功身份，MUST NOT 建立会话

#### Scenario: ID Token 签名无效

- **WHEN** ID Token 无法通过当前 issuer 的 JWKS 公钥验证
- **THEN** 系统 MUST 拒绝认证，MUST NOT 建立会话

#### Scenario: ID Token issuer 或 audience 不匹配

- **WHEN** ID Token 的 issuer 不等于当前实例配置的 issuer，或 audience 不包含当前实例的 `clientId`
- **THEN** 系统 MUST 拒绝认证，MUST NOT 建立会话

#### Scenario: nonce 不匹配

- **WHEN** ID Token 中的 nonce 与协议上下文保存的 nonce 不一致
- **THEN** 系统 MUST 拒绝认证，MUST NOT 建立会话

#### Scenario: IdP 返回授权错误

- **WHEN** 回调携带 `error=access_denied` 等授权错误
- **THEN** 系统 MUST 显示认证失败或取消信息，MUST NOT 将认证轨迹标记为成功

# Spec Delta

## MODIFIED Requirements

### Requirement: OIDC 授权请求必须校验 response_type、openid scope、nonce 与回调地址

系统 SHALL 只接受 Authorization Code 模式。授权请求 MUST 包含 `response_type=code`、`client_id`、已登记的 `redirect_uri`、包含 `openid` 的 `scope` 与 `nonce`；`scope` 的每个取值 MUST 属于该应用允许的 scope 清单。任一条件不满足时 MUST 拒绝授权，且 MUST NOT 创建登录态或签发授权码。

#### Scenario: 合法 OIDC 授权请求

- **WHEN** SP 携带 `response_type=code`、`scope=openid profile email`、`state`、`nonce` 与已登记回调地址发起授权
- **THEN** 系统 MUST 创建绑定该 OIDC 应用的登录态
- **AND** MUST 保留 `state`、`scope` 与 `nonce` 供登录完成使用

#### Scenario: 缺少 openid scope

- **WHEN** 授权请求的 `scope` 不包含 `openid`
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 签发 `id_token`

#### Scenario: scope 包含允许清单之外取值

- **WHEN** 授权请求的 `scope` 含该应用未登记的取值
- **THEN** 系统 MUST 以 `invalid_scope` 拒绝该请求
- **AND** MUST NOT 创建登录态或签发授权码

#### Scenario: 缺少 nonce

- **WHEN** OIDC 授权请求没有携带 `nonce`
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 创建登录态

#### Scenario: 回调地址未登记

- **WHEN** 授权请求的 `redirect_uri` 不在该 OIDC 应用的登记列表中
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 创建登录态或签发授权码

### Requirement: OIDC 授权码必须绑定 nonce、scope、客户端与用户

系统 SHALL 为每次 OIDC 登录完成签发一次性授权码，并设置短有效期。授权码 MUST 绑定客户端 ID、用户数字 ID、回跳地址、`state`、`scope` 与 `nonce`。兑换时 MUST 使用码内保存的 `scope` 签发 access token 并决定声明过滤，MUST NOT 以应用默认或空 scope 代替。授权码 MUST 在首次成功兑换后被消费，过期或重放 MUST 返回 `invalid_grant`。数字用户 ID MUST 只用于内部兑换关联，MUST NOT 进入对外声明。

#### Scenario: 合法兑换 OIDC 授权码

- **WHEN** SP 使用有效授权码、匹配的客户端凭据与回跳地址请求 token
- **THEN** 系统 MUST 消费该授权码
- **AND** MUST 使用签发时保存的 `nonce` 与 `scope` 生成 `id_token`

#### Scenario: 重放已消费的授权码

- **WHEN** SP 尝试再次使用已经兑换过的 OIDC 授权码
- **THEN** 系统 MUST 返回 `invalid_grant`
- **AND** MUST NOT 再次签发 token 或 `id_token`

#### Scenario: 授权码过期

- **WHEN** SP 在授权码有效期之后发起 token 兑换
- **THEN** 系统 MUST 返回 `invalid_grant`
- **AND** MUST NOT 返回任何令牌

### Requirement: OIDC Token 端点必须签发 access_token 与 id_token

系统 SHALL 提供 OIDC token 端点，支持 `grant_type=authorization_code` 与 `client_secret_basic` / `client_secret_post` 客户端认证。成功响应 MUST 包含 `access_token`、`token_type=Bearer`、`expires_in`、`scope` 与 `id_token`。`id_token` MUST 使用 RS256 签名，并包含 `iss`、`sub`、`aud`、`exp`、`iat`、`nonce`；附加声明（`employee_no`、`dept_code`、`dept_codes`、`preferred_username`、`name`、`email`、`phone_number`）MUST 按授权码绑定的已授予 scope 过滤（`profile` 授予资料类声明、`email` 授予邮箱、`phone` 授予手机号）。`aud` MUST 等于客户端 ID，`sub` MUST 等于登录用户的工号。

#### Scenario: 成功兑换返回可验签的 id_token

- **WHEN** SP 使用有效授权码与客户端凭据请求 token
- **THEN** 响应 MUST 包含 access token 与 RS256 `id_token`
- **AND** SP MUST 能使用 discovery 指向的 JWKS 验证 `id_token` 签名
- **AND** `id_token` 的 `nonce` MUST 与授权请求一致
- **AND** `sub` MUST 等于登录用户的 `employee_no`

#### Scenario: id_token 包含部门和工号

- **WHEN** 用户有一个主部门和一个或多个兼职部门，且授权授予了 `profile`
- **THEN** `id_token` MUST 包含 `employee_no`
- **AND** MUST 包含主部门编码 `dept_code`
- **AND** MUST 包含包含主部门和兼职部门的 `dept_codes`
- **AND** MUST NOT 包含数字用户 ID 或数字部门 ID

#### Scenario: 未授予 profile 时 id_token 不含附加资料声明

- **WHEN** 授权仅授予 `openid` 并完成兑换
- **THEN** `id_token` MUST NOT 包含 `employee_no`、`dept_code`、`dept_codes`、`email` 或 `phone_number`
- **AND** `id_token` 标准声明（iss/sub/aud/exp/iat/nonce）MUST 完整

#### Scenario: 客户端密钥错误

- **WHEN** token 请求使用错误的客户端密钥
- **THEN** 系统 MUST 返回 `invalid_client`
- **AND** MUST NOT 消费授权码或签发 `id_token`

#### Scenario: 不支持的授权类型

- **WHEN** token 请求使用 `authorization_code` 之外的 `grant_type`
- **THEN** 系统 MUST 返回 `unsupported_grant_type`
- **AND** MUST NOT 返回任何令牌

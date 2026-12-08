# Spec Delta

## MODIFIED Requirements

### Requirement: OIDC 授权码必须绑定 nonce、scope、客户端与用户

系统 SHALL 为每次 OIDC 登录完成签发一次性授权码，并设置短有效期。授权码 MUST 绑定客户端 ID、用户数字 ID、回跳地址、`state`、`scope` 与 `nonce`。授权码 MUST 在首次成功兑换后被消费，过期或重放 MUST 返回 `invalid_grant`。数字用户 ID MUST 只用于内部兑换关联，MUST NOT 进入对外声明。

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

系统 SHALL 提供 OIDC token 端点，支持 `grant_type=authorization_code` 与 `client_secret_basic` / `client_secret_post` 客户端认证。成功响应 MUST 包含 `access_token`、`token_type=Bearer`、`expires_in` 与 `id_token`。`id_token` MUST 使用 RS256 签名，并包含 `iss`、`sub`、`aud`、`exp`、`iat`、`nonce`、`employee_no`、`dept_code` 与 `dept_codes`；`aud` MUST 等于客户端 ID，`sub` MUST 等于登录用户的工号。

#### Scenario: 成功兑换返回可验签的 id_token

- **WHEN** SP 使用有效授权码与客户端凭据请求 token
- **THEN** 响应 MUST 包含 access token 与 RS256 `id_token`
- **AND** SP MUST 能使用 discovery 指向的 JWKS 验证 `id_token` 签名
- **AND** `id_token` 的 `nonce` MUST 与授权请求一致
- **AND** `sub` MUST 等于登录用户的 `employee_no`

#### Scenario: id_token 包含部门和工号

- **WHEN** 用户有一个主部门和一个或多个兼职部门
- **THEN** `id_token` MUST 包含 `employee_no`
- **AND** MUST 包含主部门编码 `dept_code`
- **AND** MUST 包含包含主部门和兼职部门的 `dept_codes`
- **AND** MUST NOT 包含数字用户 ID 或数字部门 ID

#### Scenario: 客户端密钥错误

- **WHEN** token 请求使用错误的客户端密钥
- **THEN** 系统 MUST 返回 `invalid_client`
- **AND** MUST NOT 消费授权码或签发 `id_token`

#### Scenario: 不支持的授权类型

- **WHEN** token 请求使用 `authorization_code` 之外的 `grant_type`
- **THEN** 系统 MUST 返回 `unsupported_grant_type`
- **AND** MUST NOT 返回任何令牌

### Requirement: OIDC Userinfo 必须与 id_token 的 sub 一致

系统 SHALL 提供 userinfo 端点，使用 Bearer access token 返回用户声明。响应 MUST 至少包含 `sub`、`employee_no`、`dept_code`、`dept_codes`、`preferred_username`、`name`、`email` 与 `phone_number`，且 `sub` MUST 与同一登录签发的 `id_token` 一致。缺失、无效或过期 token MUST 返回 401 与 `invalid_token`。

#### Scenario: 合法 token 查询 userinfo

- **WHEN** SP 使用有效 Bearer access token 请求 userinfo
- **THEN** 系统 MUST 返回 `sub`、`employee_no`、`dept_code`、`dept_codes`、`preferred_username`、`name`、`email` 与 `phone_number`
- **AND** `sub` MUST 等于 `employee_no`
- **AND** `sub` MUST 与 `id_token` 中的 `sub` 一致

#### Scenario: 无效 access token

- **WHEN** userinfo 请求使用不存在、已过期或属于其他客户端的 token
- **THEN** 系统 MUST 返回 401 与 `invalid_token`
- **AND** MUST NOT 返回用户声明

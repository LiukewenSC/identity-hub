# Spec Delta

## MODIFIED Requirements

### Requirement: OAuth2 授权码必须一次性且绑定客户端与回跳地址

系统 SHALL 为每次登录完成签发一次性的 OAuth2 授权码，并设置短有效期。兑换时必须校验授权码存在、未过期、未被使用，且 `client_id` 与 `redirect_uri` 与签发时一致。授权码 MUST 绑定签发时的 `scope`，兑换签发的 access token MUST 记录该已授予 scope。授权码 MUST 在首次成功兑换后被消费，后续重放 MUST 失败。

#### Scenario: 合法兑换授权码

- **WHEN** SP 使用有效授权码、匹配的客户端凭据与回跳地址请求 token
- **THEN** 系统 MUST 消费该授权码并返回 access token
- **AND** 同一授权码再次使用时 MUST 返回 `invalid_grant`

#### Scenario: 跨客户端兑换授权码

- **WHEN** 一个客户端尝试兑换签发给另一个客户端的授权码
- **THEN** 系统 MUST 拒绝兑换
- **AND** MUST NOT 返回 access token

#### Scenario: 回跳地址不匹配

- **WHEN** token 请求携带的 `redirect_uri` 与授权码签发时不一致
- **THEN** 系统 MUST 拒绝兑换
- **AND** MUST NOT 返回 access token

#### Scenario: 无效 scope 不得签发授权码

- **WHEN** 授权请求的 `scope` 包含应用允许清单之外的取值
- **THEN** 系统 MUST 返回 `invalid_scope` 并拒绝该请求
- **AND** MUST NOT 创建登录态或签发授权码

### Requirement: Token 响应必须包含标准 OAuth2 字段

系统 SHALL 在成功兑换时返回 `access_token`、`token_type=Bearer` 与 `expires_in`，且 MUST 回带授权码绑定的已授予 `scope`。access token 的有效期 MUST 来自宿主交付的应用插件参数，并 MUST 在过期后拒绝 userinfo 查询。

#### Scenario: 成功兑换返回 token

- **WHEN** 授权码兑换成功
- **THEN** 响应 MUST 包含 `access_token`、`token_type` 与 `expires_in`
- **AND** access token MUST 记录签发给它的客户端与用户

#### Scenario: 过期 access token

- **WHEN** SP 使用已过期的 access token 查询 userinfo
- **THEN** 系统 MUST 返回 `invalid_token`
- **AND** MUST NOT 返回用户声明

### Requirement: Userinfo 必须返回用户声明

系统 SHALL 提供 userinfo 端点，使用 Bearer access token 查询 token 对应用户并返回 OIDC 风格声明。声明 MUST 按该 token 的已授予 scope 过滤：`sub` 恒返回；`profile` 授予 `preferred_username`、`name`、`employee_no`、`dept_code`、`dept_codes`；`email` 授予 `email`；`phone` 授予 `phone_number`。未授予对应 scope 的声明 MUST NOT 返回。缺失、无效或过期 token MUST 返回 401 与 `invalid_token`。

#### Scenario: 合法 access token 查询 userinfo

- **WHEN** SP 使用有效 Bearer token 请求 userinfo 且 token 授予了 `profile email phone`
- **THEN** 系统 MUST 返回该用户的 `sub`、`employee_no`、`dept_code`、`dept_codes`、`preferred_username`、`name`、`email` 与 `phone_number`
- **AND** `sub` MUST 等于工号 `employee_no`

#### Scenario: 未授予 scope 的声明不返回

- **WHEN** token 仅授予 `openid` 并请求 userinfo
- **THEN** 响应 MUST 只包含 `sub`
- **AND** MUST NOT 包含 `email`、`phone_number` 或部门类声明

#### Scenario: 用户有多个部门

- **WHEN** 用户有一个主部门和一个或多个兼职部门且 token 授予了 `profile`
- **THEN** `dept_code` MUST 等于主部门编码
- **AND** `dept_codes` MUST 包含主部门和兼职部门的完整编码集合

#### Scenario: 声明不包含内部 ID

- **WHEN** 系统生成 OAuth2 userinfo 响应
- **THEN** 响应 MUST NOT 包含数字用户 ID 或数字部门 ID
- **AND** MUST NOT 因内部 ID 变化改变对外用户标识

#### Scenario: 缺失 Bearer token

- **WHEN** userinfo 请求没有 `Authorization: Bearer` 头
- **THEN** 系统 MUST 返回 401 与 `invalid_token`
- **AND** MUST NOT 返回任何用户声明

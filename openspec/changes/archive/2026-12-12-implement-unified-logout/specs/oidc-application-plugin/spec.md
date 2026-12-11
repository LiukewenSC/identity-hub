# Spec Delta

## MODIFIED Requirements

### Requirement: OIDC Discovery 必须发布稳定 issuer 与端点

系统 SHALL 提供 `GET /.well-known/openid-configuration`。文档 MUST 包含与 SP 配置完全一致的 `issuer`，以及 `authorization_endpoint`、`token_endpoint`、`jwks_uri`、`userinfo_endpoint`、`end_session_endpoint`、`response_types_supported`、`subject_types_supported`、`id_token_signing_alg_values_supported`、`scopes_supported`、`grant_types_supported` 与 `token_endpoint_auth_methods_supported`。授权端点 MUST 指向主模块的通用应用授权入口，登出端点 MUST 指向主模块的通用登出入口（`/application/oidc/logout`）。

#### Scenario: SP 启动时拉取 Discovery

- **WHEN** OIDC SP 使用 `http://localhost:9001` 作为 issuer 拉取 discovery
- **THEN** 系统 MUST 返回合法 JSON
- **AND** `issuer` MUST 精确等于 `http://localhost:9001`
- **AND** 文档中的 token、JWKS 与 userinfo 地址 MUST 可访问

#### Scenario: Discovery 声明授权端点

- **WHEN** SP 读取 discovery 的 `authorization_endpoint`
- **THEN** 该地址 MUST 指向 `/application/oidc/authorize`
- **AND** SP 携带 OIDC 参数访问该地址时 MUST 进入通用应用授权流程

#### Scenario: Discovery 声明登出端点

- **WHEN** SP 读取 discovery 的 `end_session_endpoint`
- **THEN** 该地址 MUST 指向 `/application/oidc/logout`
- **AND** SP 退出时把浏览器送到该地址 MUST 能终止 IdP 登录会话

### Requirement: OIDC 敏感材料不得泄露

系统 MUST NOT 在响应体、错误信息或应用日志中输出 `id_token`、access token、`client_secret`、授权码、`nonce` 或 `state`。错误描述 MUST 只包含归一化原因，不得回显请求中的协议材料。

#### Scenario: OIDC 失败日志检查

- **WHEN** OIDC 授权、token 兑换或 userinfo 查询因任意原因失败
- **THEN** 应用日志 MUST NOT 包含本次 `id_token`、access token、`client_secret`、授权码、`nonce` 或 `state`

#### Scenario: 登出处理日志检查

- **WHEN** 登出请求因 hint 验签失败、回跳地址未登记或会话归属不一致进入确认或拒绝路径
- **THEN** 应用日志与错误信息 MUST NOT 包含本次 `id_token_hint`、`state` 或 `post_logout_redirect_uri` 的值

## ADDED Requirements

### Requirement: RP 发起的 OIDC 登出必须校验 hint 与已登记回跳地址

系统 SHALL 支持 RP 把浏览器以 GET 或 POST 送到登出端点请求终止 IdP 会话。携带 `id_token_hint` 时 MUST 验签并校验 `iss` 与 `aud`（允许已过期），且 `client_id` 若同时出现 MUST 与 `aud` 一致；`post_logout_redirect_uri` 若出现 MUST 精确匹配该客户端已登记的登出回跳地址，匹配时回跳 MUST 回带 `state`。任一项校验失败 MUST NOT 使用该 hint 的声明，MUST NOT 向未登记地址跳转。

#### Scenario: 合法 hint 静默终止并回跳

- **WHEN** RP 携带验签通过且属于当前会话用户的 `id_token_hint` 与已登记的 `post_logout_redirect_uri`、可选 `state` 发起登出
- **THEN** 系统 MUST 终止 IdP 登录会话并清理其 Cookie
- **AND** MUST 跳回该登记地址并原样回带 `state`

#### Scenario: 过期 hint 在会话仍有效时仍可登出

- **WHEN** `id_token_hint` 的签名、`iss`、`aud` 均有效但 `exp` 已过期，且其用户仍是当前会话用户
- **THEN** 系统 MUST 按合法 hint 终止会话
- **AND** MUST NOT 因过期拒绝登出

#### Scenario: 回跳地址未登记时绝不跳转

- **WHEN** 请求携带的 `post_logout_redirect_uri` 不在该客户端的登记列表中
- **THEN** 系统 MUST NOT 向该地址跳转
- **AND** 该请求 MUST 按未确认路径处理（见确认要求）

#### Scenario: client_id 与 aud 不一致按无效 hint 处理

- **WHEN** 请求同时携带 `client_id` 与 `id_token_hint` 且二者指向不同客户端
- **THEN** 系统 MUST 不使用该 hint 的声明作静默终止依据
- **AND** MUST NOT 向任何地址回跳

### Requirement: 无有效 hint 或归属不一致时必须先确认才终止会话

没有有效 `id_token_hint`、hint 验签失败、或 hint 用户与当前浏览器会话用户不一致时，系统 MUST 先向用户确认是否登出 IdP，用户确认后才可终止会话；确认前 MUST NOT 终止会话。确认后的回跳仅当客户端可识别且跳转地址精确登记时进行，否则停在 OP 页面。浏览器已无 IdP 会话时登出 MUST 幂等成功（hint 有效且地址已登记则直接回跳），MUST NOT 报错。

#### Scenario: 无 hint 时先确认后终止

- **WHEN** 请求未携带 `id_token_hint` 但浏览器持有有效 IdP 会话
- **THEN** 系统 MUST 先呈现确认页且 MUST NOT 立即终止会话
- **AND** 用户确认后 MUST 终止 IdP 登录会话

#### Scenario: hint 用户与当前会话用户不一致时先确认

- **WHEN** `id_token_hint` 验签有效但其用户不是当前浏览器会话用户
- **THEN** 系统 MUST 先呈现确认页
- **AND** 用户确认后 MUST 按浏览器 Cookie 终止当前会话

#### Scenario: 已登出时重复登出幂等

- **WHEN** 浏览器已无 IdP 会话且 RP 再次以合法 hint 与已登记回跳地址发起登出
- **THEN** 系统 MUST 直接回跳登记地址（或停在 OP 页面）
- **AND** MUST NOT 返回错误

### Requirement: OIDC 实例配置必须支持登记登出回跳地址

每个 OIDC 应用实例 MAY 配置 `postLogoutRedirectUris` 登记列表。未登记（缺失或为空）的实例，任何 `post_logout_redirect_uri` MUST 视为未登记而拒绝回跳；登记值 MUST 在管理面以该字段展示与编辑。配置解析失败时 MUST 归一化拒绝，MUST NOT 回显配置原文。

#### Scenario: 已登记登出地址可回跳

- **WHEN** 实例登记了 `postLogoutRedirectUris` 且登出请求的回跳地址与登记值精确一致
- **THEN** 系统 MUST 允许按该地址回跳

#### Scenario: 未配置登记时不回跳

- **WHEN** 实例未配置 `postLogoutRedirectUris` 且登出请求携带 `post_logout_redirect_uri`
- **THEN** 系统 MUST NOT 向该地址跳转

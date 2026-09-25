## ADDED Requirements

### Requirement: fetch_result 仅在 LOGIN_COMPLETE 阶段生成携带授权码的 CSRD

系统 SHALL 仅在 `LoginState.stage == LOGIN_COMPLETE` 时受理 `POST /api/open/v2.0/public/login/fetch_result`，并生成一条跨站跳转决策（CSRD，`crossSiteRedirectDirective`）。该 CSRD 的 `action` MUST 指向 SP 的 OAuth2 回调地址，`method` MUST 为 `GET`，`parameters` MUST 同时包含 `code` 与 `state` 两项：`code` 的值 MUST 以 `CO` 前缀开头且全局唯一、一次性；`state` 的值 MUST 与 SP 发起登录时携带的 `state` 逐字符一致（原样回传）。请求体中的 `loginStateId` MUST 能被解析且对应流程存在，否则系统 SHALL 返回 HTTP 400、`success=false`、`code="LOGIN_STATE_INVALID"`、`message="Invalid login state or login state expired"`。

#### Scenario: LOGIN_COMPLETE 下返回携带 code 与 state 的 GET CSRD

- **WHEN** 某 `loginStateId` 的 `stage` 已为 `LOGIN_COMPLETE`，SP 发起时携带 `state=PEEG1C1UTbuCg8JVh9emPRuvp6M13iQCN1W`，客户端以 JSON body `{ "loginStateId": "<该ID>" }` 调用 `POST /api/open/v2.0/public/login/fetch_result`
- **THEN** 系统返回 `success=true`，`data.crossSiteRedirectDirective.method == "GET"`，`action` 为该 SP 的 OAuth2 回调地址，`parameters` 含 `{ key: "code", value: "CO..." }`（值以 `CO` 前缀 + 43 字符）与 `{ key: "state", value: "PEEG1C1UTbuCg8JVh9emPRuvp6M13iQCN1W" }`（与发起时完全一致）

#### Scenario: 非 LOGIN_COMPLETE 阶段调用被拒绝

- **WHEN** 某 `loginStateId` 的 `stage` 仍为 `WAIT_STEP1_AUTHN`（尚未完成认证），客户端调用 `POST /api/open/v2.0/public/login/fetch_result`
- **THEN** 系统 SHALL 拒绝，返回 HTTP 400、`success=false`、`code="LOGIN_STATE_INVALID"`，且 MUST NOT 生成任何 `code` 或 CSRD

#### Scenario: loginStateId 缺失或无效

- **WHEN** 客户端调用 `POST /api/open/v2.0/public/login/fetch_result` 时 body 未携带 `loginStateId`，或携带的 `loginStateId` 不存在/已过期/已结束
- **THEN** 系统返回 HTTP 400、`success=false`、`code="LOGIN_STATE_INVALID"`、`message="Invalid login state or login state expired"`

---

### Requirement: fetch_result 成功后终结并删除 LoginState

系统 SHALL 在 `fetch_result` 成功生成 CSRD 后立即删除对应的 `LoginState`，以体现登录流程的一次性终结语义。删除后，任何以该 `loginStateId` 为参数的流程接口（包括 `/api/open/v2.0/public/login/query_steps`、`/api/open/v2.0/public/login/fetch_result`）MUST 失败。

#### Scenario: fetch_result 成功后 query_steps 失败

- **WHEN** 客户端对某 `loginStateId` 成功调用 `POST /api/open/v2.0/public/login/fetch_result` 拿到 CSRD 后，再以同一 `loginStateId` 调用 `GET /api/open/v2.0/public/login/query_steps`
- **THEN** 系统 SHALL 返回 HTTP 400、`success=false`、`code="LOGIN_STATE_INVALID"`、`message="Invalid login state or login state expired"`，表明 LoginState 已被删除

#### Scenario: 重复调用 fetch_result 失败

- **WHEN** 客户端对同一 `loginStateId` 连续两次调用 `POST /api/open/v2.0/public/login/fetch_result`
- **THEN** 第一次返回 `success=true` 并生成 CSRD；第二次因 LoginState 已删除 SHALL 返回 HTTP 400、`success=false`、`code="LOGIN_STATE_INVALID"`，且 MUST NOT 再次生成新的 `code`

---

### Requirement: /oauth/token 授权码模式交换

系统 SHALL 提供 `POST /oauth/token`，在 `grant_type=authorization_code` 时接受入参 `code`、`client_id`、`client_secret`、`redirect_uri`，校验通过后签发 `access_token`。校验顺序 MUST 为「先验 client 凭据，再消费 code」：client 凭据校验失败时 MUST NOT 消费 code。客户端凭据（`client_id`/`client_secret`）MUST 同时支持三种传递形态：URL query、请求 body（`application/x-www-form-urlencoded`）、以及 HTTP Basic 认证头（`Authorization: Basic base64(client_id:client_secret)`）；三种形态 SHALL 得到等价的校验结果。响应体 MUST 至少包含 `access_token`、`token_type` 与 `expires_in` 字段，其中 `expires_in` MUST 为 `3600`（1 小时）。

`access_token` MUST 为不透明随机串，以 `AT` 前缀 + 43 字符形态生成，存储于 `oauth_access_token` 表（字段：`token` PK、`user_id`、`code`、`created_at`、`expires_at`、`revoked_at`），并关联签发时所对应的用户。

#### Scenario: 正确参数换取 access_token

- **WHEN** 客户端以有效的 `grant_type=authorization_code`、由 `fetch_result` 刚签发且未使用的 `code`、正确的 `client_id`/`client_secret`、以及与发起时一致的 `redirect_uri` 调用 `POST /oauth/token`
- **THEN** 系统返回 HTTP 200，响应体含非空 `access_token`（`AT` 前缀）、`token_type`（如 `Bearer`）与 `expires_in: 3600`

#### Scenario: client 凭据以 HTTP Basic 形态传递

- **WHEN** 客户端将 `client_id`/`client_secret` 放入 `Authorization: Basic` 头（body 仅含 `grant_type`、`code`、`redirect_uri`）调用 `POST /oauth/token`，且凭据正确
- **THEN** 系统 SHALL 接受该形态并返回 HTTP 200 与 `access_token`，其结果与把凭据放在 query 或 body 时一致

#### Scenario: grant_type 非授权码模式被拒绝

- **WHEN** 客户端以 `grant_type=password`（或缺失 `grant_type`）调用 `POST /oauth/token`
- **THEN** 系统 SHALL 返回 HTTP 400，响应体 `error="unsupported_grant_type"`（缺失时为 `error="invalid_request"`），且 MUST NOT 签发 `access_token`

#### Scenario: client 凭据错误时 code 不被消费

- **WHEN** 客户端以有效 `code`、正确 `client_id` 但错误的 `client_secret` 调用 `POST /oauth/token`
- **THEN** 系统 SHALL 返回 HTTP 401、`error="invalid_client"`，且 MUST NOT 签发 `access_token`；该 `code` 在 `oauth_code` 表中 MUST 仍为 `status='UNUSED'`，可被正确凭据再次交换

---

### Requirement: 授权码 code 的一次性消费与严格校验

系统 SHALL 保证 `code` 只能被成功交换一次，并对过期、`redirect_uri` 一致性做严格校验。`code` 存储于 `oauth_code` 表（字段：`code` PK、`user_id`、`redirect_uri`、`status` TEXT CHECK(status IN ('UNUSED','USED'))、`created_at`、`expires_at`、`consumed_at`），TTL 为 5 分钟。消费采用数据库事务 + 条件 UPDATE 的 affected rows 裁决：`UPDATE oauth_code SET status='USED', consumed_at=NOW() WHERE code=? AND status='UNUSED' AND expires_at>NOW()`；若 affected rows != 1，系统 SHALL 返回 HTTP 400、`error="invalid_grant"`。任一校验失败 MUST NOT 签发 `access_token`。

#### Scenario: 同一 code 第二次交换失败

- **WHEN** 客户端用某个 `code` 成功换取 `access_token` 后，再次以完全相同的参数调用 `POST /oauth/token`
- **THEN** 第二次请求的条件 UPDATE affected rows 为 0（因 `status='USED'`），系统 SHALL 返回 HTTP 400、`error="invalid_grant"`，且 MUST NOT 签发新的 `access_token`

#### Scenario: 过期 code 交换失败

- **WHEN** 客户端使用一个已超过有效期（`expires_at < NOW()`，未被消费但已过期）的 `code` 调用 `POST /oauth/token`
- **THEN** 条件 UPDATE affected rows 为 0，系统 SHALL 返回 HTTP 400、`error="invalid_grant"`

#### Scenario: redirect_uri 与发起时不一致交换失败

- **WHEN** 客户端调用 `POST /oauth/token` 时携带的 `redirect_uri` 与 `oauth_code` 表中记录的 `redirect_uri` 不完全一致
- **THEN** 系统 SHALL 返回 HTTP 400、`error="invalid_grant"`，MUST NOT 消费该 code

---

### Requirement: /oidc/userinfo 凭 access_token 返回用户身份

系统 SHALL 提供 `GET /oidc/userinfo`，仅当请求携带有效 `access_token`（`Authorization: Bearer <token>`）时返回该令牌所代表用户的身份信息；身份信息 MUST 至少包含用户唯一标识（如 `sub`）与用户名（如 `preferred_username`）。系统 MUST 根据 `oauth_access_token` 表校验令牌：缺失令牌、令牌不存在、令牌已过期（`expires_at < NOW()`）或已撤销（`revoked_at` 非空）时 MUST 返回 HTTP 401。

#### Scenario: 有效 access_token 返回身份

- **WHEN** 客户端携带 `POST /oauth/token` 刚签发的有效 `access_token` 调用 `GET /oidc/userinfo`
- **THEN** 系统返回 HTTP 200，响应体含该用户的 `sub` 与 `preferred_username`，且与该 `code` 对应的登录用户一致

#### Scenario: 缺失 access_token 返回 401

- **WHEN** 客户端调用 `GET /oidc/userinfo` 时未携带 `Authorization` 头
- **THEN** 系统 SHALL 返回 HTTP 401，且 MUST NOT 返回任何用户身份字段

#### Scenario: 过期 access_token 返回 401

- **WHEN** 客户端携带一个 `expires_at < NOW()` 的 `access_token` 调用 `GET /oidc/userinfo`
- **THEN** 系统 SHALL 返回 HTTP 401，MUST NOT 返回用户身份信息

#### Scenario: 已撤销 access_token 返回 401

- **WHEN** 客户端携带一个 `revoked_at` 非空的 `access_token` 调用 `GET /oidc/userinfo`
- **THEN** 系统 SHALL 返回 HTTP 401，MUST NOT 返回用户身份信息

---

> CSRD 的前端消费规则见 `frontend-stage-routing` 能力规格。

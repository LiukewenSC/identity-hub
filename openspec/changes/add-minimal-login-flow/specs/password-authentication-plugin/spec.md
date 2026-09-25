## ADDED Requirements

### Requirement: 主流程通过插件 SPI 与 trace 交互，不直接依赖密码校验实现

登录主流程 MUST NOT 直接包含或调用任何密码校验实现；它 SHALL 只通过认证源插件 SPI 触发认证、并只读取 `trace` 的认证结果（是否 `AUTHENTICATED` 及其身份字段）来推进流程。新增一种认证方式 MUST NOT 要求修改主流程代码：只要新插件按 SPI 注册并在成功后回填 `trace`，全链路（begin → 插件认证 → finish → 推进状态机）即可走通。

> 注记：在 EO 中，`validate_password` 端点定义在外部插件 jar（`auth-plugin-password` 的 `PasswordAuthenticateAPIController`），BFF 主仓库只有宿主 SPI 实现 `PasswordAuthLoginServiceImpl`。Demo 的宿主回调签名为 `validatePassword(username, password)`（2 参）；EO 实际为 3 参并返回 `PasswordValidateDto`，Demo 属收窄版。

#### Scenario: 注册第二个假插件后全链路可走通而不改主流程

- **WHEN** 在不修改任何主流程代码的前提下，额外注册一个「假插件」（如恒将固定用户名置为 `AUTHENTICATED`），前端选择该插件走完 `POST /api/open/v2.0/public/login/begin_first_auth` → 插件认证 → `POST /api/open/v2.0/public/login/finish_first_auth`
- **THEN** 主流程 SHALL 正常消费该 `trace` 并推进状态机直至 `LOGIN_COMPLETE`，全流程与使用密码插件时的接口序列完全一致，MUST NOT 出现针对该插件的分支代码改动

#### Scenario: 主流程不感知具体认证方式

- **WHEN** 检查主流程 begin/finish 的行为
- **THEN** 主流程 SHALL 仅依据 `traceId` 与其认证结果字段决策，MUST NOT 读取或比对明文密码，也 MUST NOT 依赖「密码」这一具体认证方式的存在

---

### Requirement: validate_password 成功后仅回填 trace，不推进状态机、不写会话 Cookie

插件端点 `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password` 在密码校验成功后 SHALL 仅把对应 `trace` 置为 `AUTHENTICATED` 并回填身份（如用户名/用户唯一标识）。该端点 MUST NOT 推进 `LoginState` 的 `stage`，MUST NOT 建立或写入任何登录会话（Session）Cookie。状态机推进与会话建立 MUST 只由后续的 `POST /api/open/v2.0/public/login/finish_first_auth` 触发。

请求 body MUST 为 `{clientId, enterpriseAuthId, traceId, username, password}`，不含 `loginStateId`。路径变量统一为 `{enterpriseAuthId}`。`enterpriseAuthId` → `pluginId` 的映射由服务端配置决定，客户端 MUST NOT 直接传 `pluginId`。

#### Scenario: 密码正确后 trace 置 AUTHENTICATED 但 stage 不变、无 Session Cookie

- **WHEN** 某 `traceId` 处于 `PENDING`，客户端以正确用户名/密码调用 `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password`
- **THEN** 系统返回 `success=true`；该 `trace` 状态变为 `AUTHENTICATED` 且回填身份；对应 `LoginState.stage` MUST 仍为 `WAIT_STEP1_AUTHN`；响应 MUST NOT 携带任何登录会话 Cookie（如 `SS` 前缀会话）

#### Scenario: 会话仅在 finish 推进到 LOGIN_COMPLETE 后建立

- **WHEN** 在上一步 `validate_password` 成功后，客户端调用 `POST /api/open/v2.0/public/login/finish_first_auth`（携带同一 `loginStateId`、`traceId`）
- **THEN** 系统 SHALL 消费该 `trace`、推进状态机；仅当到达 `LOGIN_COMPLETE` 时才建立会话并写入会话 Cookie，`validate_password` 阶段本身 MUST NOT 已产生会话

#### Scenario: 前端 MUST 先获取 clientId 再调用 validate_password

- **WHEN** 前端启动登录流程
- **THEN** 前端 MUST 先调用 `GET /api/public/bff/v1.2/frontend/login_data` 获取 `clientId`，并在后续 `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password` 的 body 中回传该 `clientId`

---

### Requirement: validate_password 必须校验 trace 存在、未过期、未消费

`validate_password` 端点 SHALL 在处理前校验目标 `trace`：必须存在、未过期、未被消费（仍处于可认证态）。`validate_password` MUST 仅凭 `traceId` 定位 trace；trace 与 LoginState 的归属校验 MUST 留待 `POST /api/open/v2.0/public/login/finish_first_auth` 承担。任一校验失败 MUST 拒绝该次认证且 MUST NOT 回填任何身份。

#### Scenario: trace 不存在

- **WHEN** 客户端以一个不存在（或从未创建）的 `traceId` 调用 `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password`
- **THEN** 系统 SHALL 返回 `success=false`、`code="LOGIN_TRACE_ID_EXPIRED"`，且 MUST NOT 回填身份

#### Scenario: trace 已过期

- **WHEN** 客户端以一个已超过有效期（TTL）的 `traceId` 调用 `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password`，即使用户名/密码正确
- **THEN** 系统 SHALL 返回 `success=false`、`code="LOGIN_TRACE_ID_EXPIRED"`

#### Scenario: trace 已被消费

- **WHEN** 某 `traceId` 已被一次成功的 `POST /api/open/v2.0/public/login/finish_first_auth` 消费（不再处于可认证态），客户端再以该 `traceId` 调用 `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password`
- **THEN** 系统 SHALL 拒绝并返回 `success=false`、`code="LOGIN_TRACE_ID_EXPIRED"`，MUST NOT 重复回填身份

---

### Requirement: 密码错误保持 trace PENDING 并返回统一失败文案

当用户名不存在或密码错误时，系统 SHALL 返回完全一致的失败结果（相同 `code` 与相同 `message`），MUST NOT 通过响应内容区分「用户不存在」与「密码错误」。失败时对应 `trace` MUST 保持 `PENDING`（不置为 `AUTHENTICATED`），以便后续重试或被正确凭据成功认证。

#### Scenario: 用户不存在与密码错误返回相同结果

- **WHEN** 分别以「不存在的用户名 + 任意密码」和「存在的用户名 + 错误密码」调用 `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password`
- **THEN** 两次响应 SHALL 完全一致：`success=false`、`code="AUTHENTICATION_FAILED"`、`message` 为同一统一失败文案；两者 MUST NOT 泄露是哪一种情况

#### Scenario: 失败后 trace 仍为 PENDING

- **WHEN** 一次 `validate_password` 因密码错误而失败
- **THEN** 对应 `trace` 状态 MUST 仍为 `PENDING`（未置 `AUTHENTICATED`），此时调用 `POST /api/open/v2.0/public/login/finish_first_auth` SHALL 返回 `success=false`、`code="AUTHENTICATION_FAILED"`，状态机 MUST NOT 推进

---

### Requirement: 密码以 BCrypt 存储与比对，禁止明文存储或回显

用户密码 SHALL 以 BCrypt 摘要形式存储，校验时 MUST 使用 BCrypt 比对（`matches(明文, 存储摘要)`）。系统 MUST NOT 明文存储密码，也 MUST NOT 在任何接口响应、日志或错误信息中回显明文密码或可逆还原密码。

#### Scenario: 存储值为 BCrypt 摘要而非明文

- **WHEN** 检查某个种子用户的密码存储值
- **THEN** 存储值 SHALL 是 BCrypt 摘要（形如 `$2a$...`/`$2b$...` 前缀），MUST NOT 等于用户设置的明文密码

#### Scenario: 响应与日志不回显明文密码

- **WHEN** 客户端以任意（正确或错误）密码调用 `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password`
- **THEN** 响应体、响应头及服务端日志 MUST NOT 包含所提交的明文密码，也 MUST NOT 包含存储摘要

---

### Requirement: 认证源白名单只能由服务端写入，客户端无法扩大

一次认证源白名单 `requireStep1Authns` SHALL 只能由服务端在 `GET /api/open/v2.0/public/login/list_first_authns` 阶段按认证源配置写入；客户端 MUST NOT 能通过任何请求入参（query、body、header 等）新增、扩大或篡改该白名单。`POST /api/open/v2.0/public/login/begin_first_auth` / `POST /api/open/v2.0/public/login/finish_first_auth` 所选认证源 MUST 落在服务端写入的白名单内，否则拒绝。

#### Scenario: 客户端入参无法扩大白名单

- **WHEN** 客户端在 `POST /api/open/v2.0/public/login/begin_first_auth` 或 `POST /api/open/v2.0/public/login/finish_first_auth` 中额外携带试图追加认证源 UUID 的参数（例如伪造的 `requireStep1Authns`、`enterpriseAuthUuid` 列表）
- **THEN** 系统 SHALL 忽略这些客户端提供的白名单值，仅以服务端 `GET /api/open/v2.0/public/login/list_first_authns` 写入的 `requireStep1Authns` 为准，MUST NOT 因客户端入参而放宽允许范围

#### Scenario: 白名单外认证源被拒绝

- **WHEN** 客户端以一个存在但未包含在服务端 `requireStep1Authns` 白名单中的认证源发起 `POST /api/open/v2.0/public/login/begin_first_auth`（或 `POST /api/open/v2.0/public/login/finish_first_auth`）
- **THEN** 系统 SHALL 拒绝，返回 `success=false`、`code="INVALID_SP_CODE"`，MUST NOT 生成有效可推进流程的 `trace`

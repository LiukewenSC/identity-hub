## ADDED Requirements

### Requirement: LoginStage 五阶段枚举完整保留

系统 SHALL 定义且仅定义以下五个 `LoginStage` 枚举值，按 `ordinal()` 单向推进：`WAIT_STEP1_AUTHN`（待一次认证）、`WAIT_STEP2_AUTHN`（待二次认证）、`WAIT_CHANGE_PASSWORD`（待改密）、`LOGIN_COMPLETE`（登录完成）、`FINISHED`（流程终结）。

即便 Demo 的策略恒跳过 `WAIT_STEP2_AUTHN` 与 `WAIT_CHANGE_PASSWORD`，这两个枚举值本身 MUST 保留在类型定义、持久化 schema、`query_steps` 响应体、以及 `next()` 的循环判定分支中，用于证明状态机的可扩展性。任何"删掉不用阶段"的实现（例如把 `LoginStage` 简化为三值枚举）MUST 被视为违反本规格。

系统 SHALL 提供两个纯判定辅助：`isComplete(stage)` 当且仅当 `stage == LOGIN_COMPLETE` 返回真；`isFinal(stage)` 当且仅当 `stage == FINISHED` 返回真。

#### Scenario: 五阶段枚举值全部可见

- **WHEN** 客户端反射或以任意方式读取 `LoginStage` 类型的全部枚举常量
- **THEN** 系统 MUST 恰好返回 5 个值，按顺序为 `WAIT_STEP1_AUTHN`、`WAIT_STEP2_AUTHN`、`WAIT_CHANGE_PASSWORD`、`LOGIN_COMPLETE`、`FINISHED`

#### Scenario: 初始化的 LoginState 处于 WAIT_STEP1_AUTHN

- **WHEN** 客户端调用 `POST /api/open/v2.0/public/login/init_login_state`，请求体不含 `spCode` 键，且当前请求不携带有效的 `idaas_login_session` Cookie
- **THEN** 系统 MUST 返回 `success=true`，`data.loginStateId` 非空且以 `SE` 前缀开头，`data.currentSteps.stage == "WAIT_STEP1_AUTHN"`

#### Scenario: 持久化层接受 WAIT_CHANGE_PASSWORD 值

- **WHEN** 通过内部手段（测试夹具或直接写入）把某条 LoginState 的 stage 字段设为 `WAIT_CHANGE_PASSWORD` 后，客户端用该 `loginStateId` 调用 `GET /api/open/v2.0/public/login/query_steps`
- **THEN** 系统 MUST 返回 `success=true` 且 `data.currentSteps.stage == "WAIT_CHANGE_PASSWORD"`，MUST NOT 因"Demo 不实现改密"而抛出反序列化错误或降级为其他 stage

---

### Requirement: next() 循环跳过推进规则

`LoginFlowEngine.next(stage)` SHALL 按以下算法推进：若 `isComplete(stage)` 或 `isFinal(stage)` 直接返回原 stage；否则从 `stage` 出发循环取 `LoginStage.next(current)`，遇到 `FINISHED` 直接返回，遇到 `LOGIN_COMPLETE` 先建立会话再返回，遇到 `WAIT_STEP2_AUTHN` 询问"是否需要二次认证"策略，遇到 `WAIT_CHANGE_PASSWORD` 询问"是否需要改密"策略；策略返回"不需要"时把 `current` 推进到该阶段并继续下一轮循环，返回"需要"时把该阶段作为结果返回并停在此处。

Demo 的 `needStep2Authn()` 与 `needChangePassword()` 策略 MUST 恒返回"不需要"，从而从 `WAIT_STEP1_AUTHN` 出发的 `next()` 一次调用直接落到 `LOGIN_COMPLETE`，中途不返回 `WAIT_STEP2_AUTHN` 或 `WAIT_CHANGE_PASSWORD`。

`next()` MUST 是幂等的：`next(LOGIN_COMPLETE) == LOGIN_COMPLETE`，`next(FINISHED) == FINISHED`，且重复调用不再重复建立会话、不再重复发登录完成事件。

#### Scenario: 一次认证完成后直接跳到 LOGIN_COMPLETE

- **WHEN** 一个 stage 为 `WAIT_STEP1_AUTHN` 的 LoginState 在一次认证 `POST /api/open/v2.0/public/login/finish_first_auth` 成功、`step1AuthnSourceUuid` 与 `udAccountUuid` 已回填之后调用 `next(stage)`
- **THEN** 系统 MUST 返回 `LOGIN_COMPLETE`，MUST NOT 在中间返回 `WAIT_STEP2_AUTHN` 或 `WAIT_CHANGE_PASSWORD`

#### Scenario: 2FA 策略被替换为"需要"时 next() 停在 WAIT_STEP2_AUTHN

- **WHEN** 通过测试钩子把 `needStep2Authn()` 策略替换为恒返回 `need2Fa=true, authenticateUuids=["auth-uuid-otp"]`，然后对 stage 为 `WAIT_STEP1_AUTHN` 且已完成一次认证的 LoginState 调用 `next(stage)`
- **THEN** 系统 MUST 返回 `WAIT_STEP2_AUTHN`，MUST 把 `require2Fa` 置为真，MUST 把 `requireStep2Authns` 写为 `["auth-uuid-otp"]`，MUST NOT 建立会话

#### Scenario: next(LOGIN_COMPLETE) 幂等

- **WHEN** 对同一个 LoginState 连续两次调用 `next(LOGIN_COMPLETE)`
- **THEN** 两次调用 MUST 都返回 `LOGIN_COMPLETE`，第二次调用 MUST NOT 再新建 `UserLoginSession` 记录、MUST NOT 再写第二次 `Set-Cookie: idaas_login_session=...`、MUST NOT 再发布第二次登录完成事件

#### Scenario: next(FINISHED) 幂等

- **WHEN** 对同一个 LoginState 连续两次调用 `next(FINISHED)`
- **THEN** 两次调用 MUST 都返回 `FINISHED`，MUST NOT 触发任何副作用（不建会话、不发事件、不写 Cookie）

#### Scenario: 已有 SSO 会话时 init_login_state 内部推进到 LOGIN_COMPLETE

- **WHEN** 客户端在携带有效 `idaas_login_session` Cookie 的情况下调用 `POST /api/open/v2.0/public/login/init_login_state`，且当前会话对应的用户对所请求应用有访问权限，且 2FA/改密策略均返回"不需要"
- **THEN** 新建的 LoginState MUST 在响应返回前由 `next(WAIT_STEP1_AUTHN)` 一次性推进到 `LOGIN_COMPLETE`，`bindSessionId` MUST 被写为已有会话的 `userLoginSessionId`，响应中 `data.currentSteps.stage == "LOGIN_COMPLETE"`

---

### Requirement: 到达 LOGIN_COMPLETE 才建立会话

`initUserLoginSession()` 这一副作用 SHALL 仅在 `next()` 循环命中 `LOGIN_COMPLETE` 分支时执行。任何处于 `WAIT_STEP1_AUTHN`、`WAIT_STEP2_AUTHN`、`WAIT_CHANGE_PASSWORD` 的 LoginState 都 MUST NOT 触发 `UserLoginSession` 创建，也 MUST NOT 在响应中写 `Set-Cookie: idaas_login_session=...`。

`initUserLoginSession()` MUST 遵循"有 bindSessionId 则复用、无则新建"的规则；复用分支 MUST 累加 `finishAuthIds`，MUST NOT 生成新的 `userLoginSessionId`。

#### Scenario: 处于 WAIT_STEP1_AUTHN 时调 query_steps 不写会话 Cookie

- **WHEN** 客户端刚调用完 `POST /api/open/v2.0/public/login/init_login_state`（无已有 SSO 会话），拿到 `loginStateId`，随后调用 `GET /api/open/v2.0/public/login/query_steps?loginStateId=...`
- **THEN** 响应状态码 MUST 为 200，`data.currentSteps.stage == "WAIT_STEP1_AUTHN"`，响应头 MUST NOT 包含 `Set-Cookie: idaas_login_session=...`，服务端 MUST NOT 新建任何 `UserLoginSession` 记录

#### Scenario: 一次认证 finish 前不建立会话

- **WHEN** 客户端已完成 `GET /api/open/v2.0/public/login/begin_first_auth` 拿到 `traceId`，插件端点 `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password` 已回填 `authSuccess=true`，但尚未调用 `POST /api/open/v2.0/public/login/finish_first_auth`；此时用另一个请求查询该用户的会话状态
- **THEN** 系统 MUST 报告"该 loginStateId 无关联会话"，MUST NOT 存在任何以该 LoginState 为来源的 `idaas_login_session` Cookie 已下发

#### Scenario: finish_first_auth 成功推进到 LOGIN_COMPLETE 才写 Cookie

- **WHEN** 客户端调用 `POST /api/open/v2.0/public/login/finish_first_auth`，请求体 `{loginStateId, traceId}` 全部有效，认证源在白名单内，trace 处于 AUTHENTICATED 状态
- **THEN** 响应 MUST 为 `success=true`，`data.currentSteps.stage == "LOGIN_COMPLETE"`，响应头 MUST 恰好包含一次 `Set-Cookie: idaas_login_session=SS...`（`SS` 前缀 + 43 字符，无下划线分隔符），服务端 MUST 恰好新建或复用一条 `UserLoginSession` 记录

---

### Requirement: SSO 完成时 DELETE LoginState 而非落 FINISHED

`POST /api/open/v2.0/public/login/fetch_result` 成功生成最终 CSRD 之后，系统 SHALL 直接删除该 `loginStateId` 对应的 LoginState 记录，MUST NOT 把 stage 持久化为 `FINISHED`；删除之后用同一 `loginStateId` 调用 `GET /api/open/v2.0/public/login/query_steps` MUST 失败。

> EO 另有兼容跳转分支（`supportResponseCsrd()==false`），Demo 不实现。

LoginState 的存储 TTL SHALL 为 **30 分钟**（`expires_at` = 创建时间 + 30 分钟）。读取时 MUST 先判 `expires_at`：`expires_at` 早于当前时间的 LoginState MUST 被判定为无效，与"已删除"同等处理。

对已删除或已过期的 `loginStateId` 再次调用任何 `@IDaaSLoginState` 接口 SHALL 返回 400、`success=false`、`code=LOGIN_STATE_INVALID`，MUST NOT 因记录缺失而抛 500。

#### Scenario: fetch_result 成功后 DELETE LoginState

- **WHEN** 客户端在 stage=LOGIN_COMPLETE 的 LoginState 上调用 `POST /api/open/v2.0/public/login/fetch_result` 并成功返回
- **THEN** 响应 MUST 为 `success=true` 且 `data.crossSiteRedirectDirective` 非空；调用完成后，用同一 `loginStateId` 再调 `GET /api/open/v2.0/public/login/query_steps` MUST 返回 400、`success=false`、`code=LOGIN_STATE_INVALID`，MUST NOT 返回 `stage=="FINISHED"`

#### Scenario: 已删除 loginStateId 重放不返回 FINISHED

- **WHEN** 客户端对 `fetch_result` 已成功删除的 `loginStateId` 再次调用 `POST /api/open/v2.0/public/login/finish_first_auth` 或 `POST /api/open/v2.0/public/login/fetch_result`
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_STATE_INVALID`，MUST NOT 返回 200，MUST NOT 返回 `stage=="FINISHED"`

#### Scenario: LoginState 过期后调 query_steps 被拒绝

- **WHEN** 通过测试夹具把某条 LoginState 的 `expires_at` 直写为早于当前时间（LoginState TTL 为 30 分钟），客户端用该 `loginStateId` 调用 `GET /api/open/v2.0/public/login/query_steps?loginStateId=...`
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_STATE_INVALID`，MUST NOT 返回 `data.currentSteps`，MUST NOT 抛 500

---

### Requirement: undo 回退仅允许 WAIT_STEP2_AUTHN

`POST /api/open/v2.0/public/login/undo_step1_authn` SHALL 仅在当前 `stage == WAIT_STEP2_AUTHN` 时接受；成功后 MUST 把 stage 重置为 `WAIT_STEP1_AUTHN`，并清空所有中间字段：`step1AuthnSourceUuid`、`step2AuthnSourceUuid`、`require2Fa`、`require2FaReason`、`requireSetPassword`、`requireSetPasswordReason`、`udAccountUuid`、`requireStep1Authns`、`requireStep2Authns`。

在其他任何 stage（`WAIT_STEP1_AUTHN`、`WAIT_CHANGE_PASSWORD`、`LOGIN_COMPLETE`、`FINISHED`、或已删除）调用 undo MUST 返回 400、`success=false`、`code=LOGIN_STATE_INVALID`，MUST NOT 修改 LoginState 的任何字段。

`bindSessionId` 在 undo 时 MUST NOT 被清空，因为已有 SSO 会话仍需保留以支持重新选择账号后再次推进。

#### Scenario: WAIT_STEP2_AUTHN 时 undo 成功

- **WHEN** LoginState 当前 stage 为 `WAIT_STEP2_AUTHN`（由被替换为"需要 2FA"的策略推进而来），`step1AuthnSourceUuid="auth-uuid-password"`，`udAccountUuid="ud-1"`，客户端调用 `POST /api/open/v2.0/public/login/undo_step1_authn`，JSON body 含 `loginStateId`
- **THEN** 响应 MUST 为 `success=true`，`data.currentSteps.stage == "WAIT_STEP1_AUTHN"`；重新查询 LoginState 内部字段，`step1AuthnSourceUuid`、`step2AuthnSourceUuid`、`udAccountUuid`、`require2Fa`、`requireStep1Authns`、`requireStep2Authns` MUST 全部为空/假

#### Scenario: WAIT_STEP1_AUTHN 时 undo 被拒绝

- **WHEN** LoginState 当前 stage 为 `WAIT_STEP1_AUTHN`（刚 init 完成），客户端调用 `POST /api/open/v2.0/public/login/undo_step1_authn`
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_STATE_INVALID`，LoginState 的 stage MUST 仍为 `WAIT_STEP1_AUTHN`，所有字段 MUST 保持不变

#### Scenario: LOGIN_COMPLETE 后 undo 被拒绝

- **WHEN** LoginState 已推进到 `LOGIN_COMPLETE`（会话已建立），客户端调用 `POST /api/open/v2.0/public/login/undo_step1_authn`
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_STATE_INVALID`，MUST NOT 删除已建立的 `UserLoginSession`，MUST NOT 清空 `bindSessionId`

#### Scenario: undo 后 requireStep1Authns 需重新拉取

- **WHEN** undo 成功后，客户端未重新调用 `GET /api/open/v2.0/public/login/list_first_authns`，直接调用 `GET /api/open/v2.0/public/login/begin_first_auth?loginStateId=...&enterpriseAuthId=...`
- **THEN** 系统 MUST 返回 400、`success=false`、`code=AUTHENTICATION_FAILED`，因为 `requireStep1Authns` 白名单已被清空，任何认证源都不在白名单内

---

### Requirement: list_first_authns 必须校验 stage=WAIT_STEP1_AUTHN

`GET /api/open/v2.0/public/login/list_first_authns` SHALL 在处理前显式校验 `loginState.stage == WAIT_STEP1_AUTHN`；不满足时 MUST 返回 400、`success=false`、`code=LOGIN_STATE_INVALID`，MUST NOT 返回认证源列表，MUST NOT 改写 `requireStep1Authns`。

本条要求是 EO 源码缺口（§15.4 中严重度"中"的 `FirstAuthsLoader.load()` 未检查 stage）在 Demo 中的修正实现：Demo MUST 做对，MUST NOT 复制该缺口。

校验通过后，系统 SHALL 返回 `data.items: List<AuthInfoDto>` 与 `data.appSecurityLevel`，并把 `items[*].enterpriseAuthUuid` 的列表**原子地**写入 `loginState.requireStep1Authns`（数据库列 `require_step1_authns`），作为后续 `begin_first_auth` / `finish_first_auth` 的服务端白名单。

#### Scenario: WAIT_STEP1_AUTHN 时 list_first_authns 成功并写白名单

- **WHEN** LoginState 当前 stage 为 `WAIT_STEP1_AUTHN`，客户端调用 `GET /api/open/v2.0/public/login/list_first_authns?loginStateId=...`
- **THEN** 响应 MUST 为 `success=true`，`data.items` MUST 至少包含一项（内置密码插件 `system_plugin_password` 对应的认证源），`data.items[0].enterpriseAuthUuid` MUST 非空；调用完成后，LoginState 的 `requireStep1Authns` MUST 等于 `data.items` 中全部 `enterpriseAuthUuid` 的有序列表

#### Scenario: WAIT_STEP2_AUTHN 时 list_first_authns 被拒绝

- **WHEN** LoginState 当前 stage 为 `WAIT_STEP2_AUTHN`（由被替换的策略推进而来），客户端调用 `GET /api/open/v2.0/public/login/list_first_authns?loginStateId=...`
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_STATE_INVALID`，MUST NOT 返回 `data.items`，LoginState 的 `requireStep1Authns` 与 `requireStep2Authns` MUST 保持调用前的值不变

#### Scenario: LOGIN_COMPLETE 时 list_first_authns 被拒绝

- **WHEN** LoginState 已推进到 `LOGIN_COMPLETE`，客户端调用 `GET /api/open/v2.0/public/login/list_first_authns?loginStateId=...`
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_STATE_INVALID`，MUST NOT 返回认证源列表，MUST NOT 覆盖 `requireStep1Authns`（否则攻击者可在登录完成后重写白名单并诱导二次 begin）

#### Scenario: 已删除 loginStateId 时 list_first_authns 被拒绝

- **WHEN** LoginState 已被 `fetch_result` 删除，客户端用同一 `loginStateId` 调用 `GET /api/open/v2.0/public/login/list_first_authns`
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_STATE_INVALID`，MUST NOT 因记录缺失抛 500

---

### Requirement: 各接口默认拒绝的 stage 前置校验

每个读取或修改 LoginState 的接口 SHALL 显式声明其允许的 stage 集合，并采用"默认拒绝"策略：不在允许集合内一律返回 400、`success=false`、`code=LOGIN_STATE_INVALID`。允许集合 MUST 至少覆盖下表：

| 接口 | 允许 stage |
|---|---|
| `list_first_authns` | `WAIT_STEP1_AUTHN` |
| `begin_first_auth` / `finish_first_auth` | `WAIT_STEP1_AUTHN` |
| `fetch_result` | `LOGIN_COMPLETE` |
| `undo_step1_authn` | `WAIT_STEP2_AUTHN` |
| `query_steps` | 除 `FINISHED` 外任意 stage（且 `expires_at` 未过期） |

> EO 另有 `list_second_authns`、`begin_second_auth`、`finish_second_auth`、`change_password`、`list_application_users`、`submit_application_user` 等端点，Demo 不实现（EO 行为记录）。

对 `stage == FINISHED` 的 LoginState 调用任何 `@IDaaSLoginState` 接口 MUST 直接拒绝并返回 400、`success=false`、`code=LOGIN_STATE_INVALID`，MUST NOT 进入业务逻辑。

本条要求对应 §10.2 的"login-demo 要求所有会读取或修改流程状态的接口显式声明允许 stage，采用默认拒绝策略，而不是依赖前端不越序调用"。

#### Scenario: 越序调用 finish_first_auth 被拒绝

- **WHEN** LoginState 当前 stage 为 `WAIT_STEP1_AUTHN`，客户端跳过 `GET /api/open/v2.0/public/login/begin_first_auth` 直接调用 `POST /api/open/v2.0/public/login/finish_first_auth`，body 含伪造的 `traceId`
- **THEN** 响应 MUST 为 400、`success=false`，错误码 MUST 为 `LOGIN_TRACE_ID_EXPIRED`（trace 不存在）或 `AUTHENTICATION_FAILED` 之一，stage MUST 仍为 `WAIT_STEP1_AUTHN`，MUST NOT 建立会话

#### Scenario: 在 WAIT_STEP1_AUTHN 调 fetch_result 被拒绝

- **WHEN** LoginState 当前 stage 为 `WAIT_STEP1_AUTHN`，客户端调用 `POST /api/open/v2.0/public/login/fetch_result`
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_STATE_INVALID`，MUST NOT 返回 `crossSiteRedirectDirective`，MUST NOT 删除 LoginState

#### Scenario: FINISHED 后调 query_steps 被拒绝

- **WHEN** 通过测试夹具把某条 LoginState 的 stage 直写为 `FINISHED`（Demo 主链路 MUST NOT 产生该状态：`fetch_result` 成功后直接 DELETE LoginState），客户端用该 `loginStateId` 调用 `GET /api/open/v2.0/public/login/query_steps`
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_STATE_INVALID`，MUST NOT 返回 `data.currentSteps`

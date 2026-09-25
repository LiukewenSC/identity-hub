## ADDED Requirements

### Requirement: begin 创建 trace 并绑定 loginStateId

`GET /api/open/v2.0/public/login/begin_first_auth` SHALL 在通过 stage 校验（`WAIT_STEP1_AUTHN`）、认证源存在且启用校验、认证源在 `requireStep1Authns` 白名单校验之后，生成一个全局唯一的 `traceId`（UUID 格式），并持久化一条 `IDPAdapterTraceID`（表 `auth_trace`）记录，记录 MUST 至少包含以下字段：

- `traceId`：本次生成、全局唯一、不可预测
- `loginStateId`：与请求中的 `loginStateId` 完全相等
- `enterpriseAuthUuid` / `enterpriseAuthId` / `authId`：来自请求中的 `enterpriseAuthId` 经服务端查询得到的认证源实例信息，MUST NOT 信任客户端直接传入的 UUID
- `authSuccess = false`、状态为 `PENDING`
- `redirectUri`：MUST 记录来自请求的可选参数 `redirectUri`（请求未携带时为空），一次认证允许非空
- `expiresAt`：写入时间 + TTL（Demo 默认 3600 秒，对齐 EO `IDPAdapterTraceIDRepository.DEFAULT_TTL`）

响应 MUST 为 `success=true`，`data.traceId` 等于刚生成的 UUID，`data.locationURL` 指向该认证源插件的静态页地址。

对同一 `loginStateId` 连续多次调用 `GET /api/open/v2.0/public/login/begin_first_auth`（例如用户换认证源）SHALL 每次生成新的 `traceId`；旧 trace MUST 保持 `PENDING` 或按实现策略被覆盖，但 MUST NOT 被静默标记为 `AUTHENTICATED`。

#### Scenario: begin_first_auth 成功创建 PENDING trace

- **WHEN** LoginState 处于 `WAIT_STEP1_AUTHN`，`requireStep1Authns=["auth-uuid-password"]`，客户端调用 `GET /api/open/v2.0/public/login/begin_first_auth?loginStateId=SExxx&enterpriseAuthId=auth-password-01`
- **THEN** 响应 MUST 为 200、`success=true`，`data.traceId` MUST 为非空 UUID 字符串，`data.locationURL` MUST 指向 `enterpriseAuthId=auth-password-01` 所映射插件（Demo 内置密码插件 `system_plugin_password`）的静态页地址；服务端 MUST 存在一条 `IDPAdapterTraceID` 记录，其 `loginStateId=="SExxx"`、`authSuccess==false`、状态为 `PENDING`、`expiresAt` 大于当前时间

#### Scenario: 认证源不在白名单时 begin 被拒绝

- **WHEN** LoginState 处于 `WAIT_STEP1_AUTHN`，`requireStep1Authns=["auth-uuid-password"]`，客户端调用 `GET /api/open/v2.0/public/login/begin_first_auth?loginStateId=SExxx&enterpriseAuthId=auth-otp-01`，而该 `enterpriseAuthId` 解析出的 `enterpriseAuthUuid=="auth-uuid-otp"`（不在白名单）
- **THEN** 响应 MUST 为 400、`success=false`、`code=AUTHENTICATION_FAILED`，MUST NOT 生成任何 `traceId`，MUST NOT 写入任何 `IDPAdapterTraceID` 记录

#### Scenario: 错误 stage 时 begin 被拒绝

- **WHEN** LoginState 处于 `LOGIN_COMPLETE`，客户端调用 `GET /api/open/v2.0/public/login/begin_first_auth?loginStateId=SExxx&enterpriseAuthId=auth-password-01`
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_STATE_INVALID`，MUST NOT 生成 `traceId`

#### Scenario: 连续 begin 生成不同 traceId

- **WHEN** 同一 `loginStateId` 在 `WAIT_STEP1_AUTHN` 下连续两次调用 `GET /api/open/v2.0/public/login/begin_first_auth`（同一 `enterpriseAuthId`）
- **THEN** 两次响应的 `data.traceId` MUST 不相等，服务端 MUST 存在两条独立的 `IDPAdapterTraceID` 记录（或按实现策略仅保留最新一条，但旧 `traceId` MUST 不能再被 finish 成功消费）

---

### Requirement: trace 状态机 PENDING → AUTHENTICATED → CONSUMED

每条 `IDPAdapterTraceID` 记录 SHALL 具有一个内部状态字段（数据库列 `auth_trace.status`），取值严格限定为 `PENDING`、`AUTHENTICATED`、`CONSUMED` 三态之一（Demo 不实现绑定/补全/审批分支，因此不需要更多中间态）。状态迁移 MUST 严格遵循：

- `PENDING → AUTHENTICATED`：仅由插件端点 `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password` 在认证成功后回填，同时 MUST 写入 `authSuccess=true`、`username`、`udAccountUuid` 等插件产出字段
- `AUTHENTICATED → CONSUMED`：仅由 `POST /api/open/v2.0/public/login/finish_first_auth` 在全部校验通过后以原子方式执行
- 任何反向迁移（`CONSUMED → AUTHENTICATED`、`AUTHENTICATED → PENDING`）MUST 被拒绝
- 任何跳跃迁移（`PENDING → CONSUMED`，即插件未回填就直接 finish 成功）MUST 被拒绝

`POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password` 的请求 body MUST NOT 含 `loginStateId`：该端点 MUST 仅凭 `traceId` 定位 trace，trace 与 LoginState 的归属校验 MUST 留待 `POST /api/open/v2.0/public/login/finish_first_auth` 承担。路径变量统一为 `{enterpriseAuthId}`；`enterpriseAuthId` → `pluginId` 的映射由服务端配置决定，客户端 MUST NOT 直接传 `pluginId`。

消费 MUST 把该行 `status` 置为 `CONSUMED` 并保留该行（Demo 有意偏离 EO 的物理删除，便于测试断言），对外错误码仍与 EO 一致。

`PENDING` 状态的 trace 被 `POST /api/open/v2.0/public/login/finish_first_auth` 消费时 MUST 返回 `AUTHENTICATION_FAILED`；`CONSUMED` 状态的 trace 被再次消费时 MUST 返回 `LOGIN_TRACE_ID_EXPIRED`。

#### Scenario: 插件回填把 PENDING 转为 AUTHENTICATED

- **WHEN** 客户端已通过 `GET /api/open/v2.0/public/login/begin_first_auth` 拿到 `traceId=T1`（状态 PENDING），随后调用 `POST /api/bff/v2.0/public/authenticate/auth-password-01/validate_password`，body 含 `{clientId, enterpriseAuthId:"auth-password-01", traceId:"T1", username:"demo", password:"正确密码"}`（不含 `loginStateId`）
- **THEN** 响应 MUST 为 `success=true`；服务端 `T1` 的状态 MUST 变为 `AUTHENTICATED`，`authSuccess` MUST 为真，`username` MUST 为 `"demo"`，`udAccountUuid` MUST 非空

#### Scenario: 密码错误时 trace 保持 PENDING

- **WHEN** 客户端调用 `POST /api/bff/v2.0/public/authenticate/auth-password-01/validate_password`，body 含 `{clientId, enterpriseAuthId:"auth-password-01", traceId:"T1", username:"demo", password:"错误密码"}`
- **THEN** 响应 MUST 为 `success=false`、`code=AUTHENTICATION_FAILED`（Demo 不区分"用户不存在"与"密码错误"，两者返回完全一致的结果）；服务端 `T1` 的状态 MUST 仍为 `PENDING`，`authSuccess` MUST 为假

#### Scenario: PENDING 状态直接 finish 被拒绝

- **WHEN** 客户端调用 `GET /api/open/v2.0/public/login/begin_first_auth` 拿到 `traceId=T1` 后，**未**调用 `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password`，直接调用 `POST /api/open/v2.0/public/login/finish_first_auth`，body 含 `{loginStateId, traceId:"T1"}`
- **THEN** 响应 MUST 为 400、`success=false`、`code=AUTHENTICATION_FAILED`；LoginState 的 stage MUST 仍为 `WAIT_STEP1_AUTHN`，`T1` 的状态 MUST 仍为 `PENDING`（未被消费），MUST NOT 建立会话，MUST NOT 写 Cookie

#### Scenario: CONSUMED 状态不能回退

- **WHEN** `T1` 已被成功 finish 转为 `CONSUMED`，客户端通过任何内部手段尝试把 `T1` 的状态改回 `AUTHENTICATED` 后再次调用 `POST /api/open/v2.0/public/login/finish_first_auth`
- **THEN** 第二次 finish MUST 失败（返回 400、`success=false`、`code=LOGIN_TRACE_ID_EXPIRED`），因为 `CONSUMED` 记录 MUST 置为 `CONSUMED` 并保留该行、MUST NOT 再被任何路径成功消费（Demo 有意偏离 EO 的物理删除）；MUST NOT 出现"同一 traceId 两次成功推进 stage"的情况

---

### Requirement: finish 五要素校验

`POST /api/open/v2.0/public/login/finish_first_auth` SHALL 在推进状态机之前依次完成以下五项校验，任一失败 MUST 立即拒绝且不产生任何副作用（不消费 trace、不推进 stage、不建立会话、不写 Cookie）：

1. **stage 校验**：`loginState.stage == WAIT_STEP1_AUTHN`，否则返回 `LOGIN_STATE_INVALID`
2. **trace 存在性校验**：按 `traceId` 能查到未过期记录，否则返回 `LOGIN_TRACE_ID_EXPIRED`
3. **authSuccess 校验**：`trace.authSuccess == true`（等价于状态为 `AUTHENTICATED`），否则返回 `AUTHENTICATION_FAILED`
4. **归属校验**：`trace.loginStateId == 请求体中的 loginStateId`，否则返回 `LOGIN_STATE_INVALID`（防跨 LoginState 劫持 trace）
5. **白名单校验**：`trace.enterpriseAuthUuid ∈ loginState.requireStep1Authns`（数据库列 `require_step1_authns`），否则返回 `AUTHENTICATION_FAILED`（防 begin 后白名单被重写）

#### Scenario: 五要素全部满足时 finish 成功

- **WHEN** LoginState 处于 `WAIT_STEP1_AUTHN`，`requireStep1Authns=["auth-uuid-password"]`；`T1` 状态为 `AUTHENTICATED`，`T1.loginStateId==SExxx`，`T1.enterpriseAuthUuid=="auth-uuid-password"`；客户端调用 `POST /api/open/v2.0/public/login/finish_first_auth` body=`{loginStateId:"SExxx", traceId:"T1"}`
- **THEN** 响应 MUST 为 `success=true`，`data.currentSteps.stage == "LOGIN_COMPLETE"`，`T1` MUST 被置为 `CONSUMED` 并保留该行，LoginState 的 `step1AuthnSourceUuid` MUST 被写为 `"auth-uuid-password"`，`udAccountUuid` MUST 被回填

#### Scenario: 伪造 traceId 被拒绝

- **WHEN** 客户端调用 `POST /api/open/v2.0/public/login/finish_first_auth`，body 含一个服务端从未生成过的 `traceId="T_fake_000"`
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_TRACE_ID_EXPIRED`；LoginState 的 stage MUST 仍为 `WAIT_STEP1_AUTHN`，MUST NOT 建立会话

#### Scenario: 跨 LoginState 使用 trace 被拒绝

- **WHEN** 攻击者通过 `GET /api/open/v2.0/public/login/begin_first_auth` 在 `SEA` 下拿到 `T1`（`T1.loginStateId=="SEA"`），并通过 `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password` 让 `T1` 变为 `AUTHENTICATED`；随后用另一个合法但不同的 `SEB`（同样处于 `WAIT_STEP1_AUTHN`）调用 `POST /api/open/v2.0/public/login/finish_first_auth`，body=`{loginStateId:"SEB", traceId:"T1"}`
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_STATE_INVALID`；`SEB` 的 stage MUST 仍为 `WAIT_STEP1_AUTHN`，`SEA` 的 stage MUST 不变，`T1` MUST 仍处于 `AUTHENTICATED`（未被消费），MUST NOT 建立任何会话

#### Scenario: 白名单被重写后 finish 被拒绝

- **WHEN** `T1` 在 `begin` 时 `enterpriseAuthUuid=="auth-uuid-password"` 且当时在白名单内；随后通过测试钩子把 `requireStep1Authns` 改写为 `["auth-uuid-otp"]`，再调用 `POST /api/open/v2.0/public/login/finish_first_auth` body=`{loginStateId, traceId:"T1"}`
- **THEN** 响应 MUST 为 400、`success=false`、`code=AUTHENTICATION_FAILED`；`T1` MUST 未被消费，stage MUST 仍为 `WAIT_STEP1_AUTHN`

#### Scenario: 过期 trace 被拒绝

- **WHEN** `T1` 已创建但 `expiresAt` 已被推进到当前时间之前（通过测试钩子或等待 TTL 到期），客户端调用 `POST /api/open/v2.0/public/login/finish_first_auth` body=`{loginStateId, traceId:"T1"}`
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_TRACE_ID_EXPIRED`；MUST NOT 推进 stage，MUST NOT 建立会话；`T1` 记录 MUST 按实现策略被清理或保留为过期态，但 MUST NOT 再被任何路径成功消费

---

### Requirement: 成功后原子一次性消费

`POST /api/open/v2.0/public/login/finish_first_auth` 在校验全部通过之后 SHALL 以**原子方式**执行以下三步，三步 MUST 要么全部成功要么全部回滚，不允许出现"trace 已消费但 stage 未推进"或"stage 已推进但会话未建立"的中间态：

1. 把 `T1` 的状态从 `AUTHENTICATED` 迁移到 `CONSUMED`，MUST 置为 `CONSUMED` 并保留该行（Demo 有意偏离 EO 的物理删除）
2. 调用 `LoginStepFirstCompleteHandler.handle()` 回填 `step1AuthnSourceUuid`、`udAccountUuid`，并调用 `next(stage)` 推进状态机
3. 若 `next()` 命中 `LOGIN_COMPLETE`，则建立/复用 `UserLoginSession`、写 `Set-Cookie: idaas_login_session=SS...`、回填 `LoginState.bindSessionId`

原子性 MUST 通过**数据库事务 + 条件 UPDATE 的 affected rows 裁决**实现（例如 `UPDATE auth_trace SET status='CONSUMED' WHERE trace_id=? AND status='AUTHENTICATED'`，affected rows 为 0 即判定已被他人消费），MUST NOT 依赖先查后改序列。对同一 `traceId` 的第二次 `finish_first_auth` 调用 MUST 返回 `LOGIN_TRACE_ID_EXPIRED`，MUST NOT 再次推进 stage，MUST NOT 再次写 Cookie。

#### Scenario: 同一 traceId 第二次 finish 被拒绝

- **WHEN** 客户端用 `{loginStateId:"SExxx", traceId:"T1"}` 成功调用 `POST /api/open/v2.0/public/login/finish_first_auth` 一次（stage 已推进到 `LOGIN_COMPLETE`，会话已建立），随后立即用完全相同的 body 再次调用
- **THEN** 第二次响应 MUST 为 400、`success=false`、`code=LOGIN_TRACE_ID_EXPIRED`；服务端 MUST 仍只存在一条 `UserLoginSession` 记录，MUST NOT 出现第二条会话；`SExxx` 的 stage MUST 仍为 `LOGIN_COMPLETE`（未被再次推进或回退）

#### Scenario: 消费后 trace MUST NOT 再被任何路径成功消费

- **WHEN** `T1` 已被成功消费（`status='CONSUMED'` 且该行保留），客户端再用同一 `traceId` 尝试任何消费或回填路径：再次调用 `POST /api/open/v2.0/public/login/finish_first_auth` body=`{loginStateId:"SExxx", traceId:"T1"}`，或调用 `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password` 试图重新回填身份
- **THEN** 两条路径的响应 MUST 均为 `success=false`（finish 返回 400、`code=LOGIN_TRACE_ID_EXPIRED`），MUST NOT 再次推进 stage，MUST NOT 重新回填身份，MUST NOT 建立第二条会话，MUST NOT 返回任何用户信息字段

#### Scenario: 原子失败时 trace 保持 AUTHENTICATED

- **WHEN** 通过测试钩子让"推进 stage"或"建立会话"步骤抛异常，客户端调用 `POST /api/open/v2.0/public/login/finish_first_auth` body=`{loginStateId, traceId:"T1"}`
- **THEN** 响应 MUST 为 500 或 `success=false`；事务回滚后 `T1` 的状态 MUST 仍为 `AUTHENTICATED`（未被消费），`SExxx` 的 stage MUST 仍为 `WAIT_STEP1_AUTHN`，MUST NOT 存在任何新建的 `UserLoginSession`，MUST NOT 写任何 `Set-Cookie`

---

### Requirement: 并发双 finish 恰好一次成功

当两个携带**完全相同** `{loginStateId, traceId}` 的 `POST /api/open/v2.0/public/login/finish_first_auth` 请求并发到达时，系统 SHALL 保证**恰好一个**请求返回 `success=true` 并推进 stage，**另一个** MUST 返回 `success=false`、`code=LOGIN_TRACE_ID_EXPIRED`。

不允许出现以下任何一种异常结果：
- 两个请求都返回 `success=true`
- 两个请求都返回 `success=false`（导致用户无法登录）
- 服务端出现两条 `UserLoginSession` 记录
- LoginState 的 stage 被推进两次或回退

实现 MUST 依赖**数据库事务 + 条件 UPDATE 的 affected rows 裁决**，MUST NOT 依赖先查后改序列。

#### Scenario: 两并发 finish 恰好一次成功

- **WHEN** 两个客户端线程在 50ms 内同时发出 `POST /api/open/v2.0/public/login/finish_first_auth`，body 完全相同且合法（`T1` 处于 `AUTHENTICATED`）
- **THEN** 两个响应中 MUST 恰好一个为 `success=true`、`data.currentSteps.stage=="LOGIN_COMPLETE"`，另一个 MUST 为 `success=false`、`code=LOGIN_TRACE_ID_EXPIRED`；服务端 MUST 恰好存在一条与该 LoginState 关联的 `UserLoginSession` 记录；`T1` MUST 已被置为 `CONSUMED` 并保留该行，MUST NOT 再被任何路径成功消费

#### Scenario: 三并发 finish 仍恰好一次成功

- **WHEN** 三个客户端线程同时发出相同 body 的 `POST /api/open/v2.0/public/login/finish_first_auth`
- **THEN** 三个响应中 MUST 恰好一个为 `success=true`，另外两个 MUST 为 `success=false`、`code=LOGIN_TRACE_ID_EXPIRED`；服务端 MUST 恰好存在一条 `UserLoginSession`，LoginState 的 stage MUST 为 `LOGIN_COMPLETE`

#### Scenario: 并发 finish 与并发 begin 混合时白名单不被污染

- **WHEN** 一个线程正在调用 `POST /api/open/v2.0/public/login/finish_first_auth` 消费 `T1`，另一个线程同时调用 `GET /api/open/v2.0/public/login/list_first_authns` 试图重写 `requireStep1Authns`
- **THEN** finish 线程 MUST 基于消费时刻的白名单做校验：若 `GET /api/open/v2.0/public/login/list_first_authns` 因 stage 已变为 `LOGIN_COMPLETE` 而被拒绝（见 `login-state-machine` 规格），则 finish MUST 成功；若两者交错导致 finish 校验时白名单已被改写，finish MUST 失败并返回 `AUTHENTICATION_FAILED`，MUST NOT 出现"finish 成功但白名单与 trace 不匹配"的不一致态

---

### Requirement: 失败路径不删除 trace、不推进 stage、不写 Cookie

当 `POST /api/open/v2.0/public/login/finish_first_auth` 因任何原因失败（stage 错误、trace 不存在、trace 过期、`authSuccess=false`、归属不匹配、白名单不匹配、原子事务回滚）时，系统 SHALL 保证：

- `T1`（若存在且未过期）的状态 MUST 保持调用前的值，MUST NOT 被置为 `CONSUMED`
- LoginState 的 `stage`、`step1AuthnSourceUuid`、`udAccountUuid`、`bindSessionId` MUST 全部保持调用前的值
- MUST NOT 新建任何 `UserLoginSession` 记录
- 响应 MUST NOT 包含 `Set-Cookie: idaas_login_session=...`
- MUST NOT 发布"登录成功"审计事件

本条要求是 §14.5 第 10 条"错误密码、错误 stage、伪造/过期/重放 trace 均失败"的不变量落地。

#### Scenario: 认证失败时 trace 保留可重试

- **WHEN** 客户端调用 `GET /api/open/v2.0/public/login/begin_first_auth` 拿到 `T1`，调用 `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password` 但密码错误（`T1` 仍为 `PENDING`），随后调用 `POST /api/open/v2.0/public/login/finish_first_auth` body=`{loginStateId, traceId:"T1"}`
- **THEN** finish 响应 MUST 为 400、`success=false`、`code=AUTHENTICATION_FAILED`；`T1` MUST 仍存在于存储中且状态为 `PENDING`；客户端 MUST 能够再次调用 `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password`（使用正确密码）把 `T1` 转为 `AUTHENTICATED`，然后再次 finish 成功

#### Scenario: 归属不匹配时 trace 不被消费

- **WHEN** 攻击者用 `SEB` 与属于 `SEA` 的 `T1`（`AUTHENTICATED`）调用 `POST /api/open/v2.0/public/login/finish_first_auth`
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_STATE_INVALID`；`T1` MUST 仍为 `AUTHENTICATED` 且 `T1.loginStateId=="SEA"`；`SEA` 与 `SEB` 的 stage MUST 均不变；MUST NOT 写任何 Cookie

#### Scenario: 失败响应绝不包含会话 Cookie

- **WHEN** 任意失败路径的 `POST /api/open/v2.0/public/login/finish_first_auth` 响应被检查
- **THEN** 响应头集合 MUST NOT 包含任何 `Set-Cookie` 其名为 `idaas_login_session`；响应 body 的 `data` 字段 MUST 为 null 或不含 `currentSteps.stage=="LOGIN_COMPLETE"`

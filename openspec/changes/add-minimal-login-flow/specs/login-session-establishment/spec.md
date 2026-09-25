## ADDED Requirements

### Requirement: 仅 LOGIN_COMPLETE 才建立 UserLoginSession

`UserLoginSession` 记录 SHALL 仅在 `LoginFlowEngine.next()` 循环命中 `LOGIN_COMPLETE` 分支时由 `initUserLoginSession()` 创建或复用。任何处于 `WAIT_STEP1_AUTHN`、`WAIT_STEP2_AUTHN`、`WAIT_CHANGE_PASSWORD` 的 LoginState 都 MUST NOT 触发会话创建，MUST NOT 在响应中下发 `Set-Cookie: idaas_login_session=...`。

会话创建 MUST 遵循以下规则：
- 若 `LoginState.bindSessionId` 非空（SSO 快速路径或已有会话的复用场景），MUST 复用该 `userLoginSessionId` 对应的已有 `UserLoginSession`，累加 `finishAuthIds`、刷新 `lastSeenAt`，MUST NOT 生成新的会话 ID
- 若 `bindSessionId` 为空，MUST 生成新的 `userLoginSessionId`（`SS` 前缀 + 43 字符，无下划线分隔符），记录 `udAccountUuid`（Demo 中即 userId）、`finishAuthIds=[step1AuthnSourceUuid]`、`lastSeenAt`、`expiresAt`，并 MUST 把新会话 ID 回写到 `LoginState.bindSessionId`

Demo 的会话字段只保留 `finishAuthIds`、`udAccountUuid`（或 `userId`）、`lastSeenAt`、`expiresAt` 四项；EO 的 `last2FaAuthn`、`last2FaAuthnTime`、`securityLevel`、`enterpriseUuid`、`firstLoginIp`、`lastLoginIp` 在 Demo **不适用**，MUST NOT 建对应列。数据库列名与领域字段名统一为 `last_seen_at` / `lastSeenAt`，刷新方法统一为 `touch()`。

会话创建 MUST 与"消费 trace + 推进 stage"处于同一原子事务（见 `authentication-trace-lifecycle` 规格），原子性实现手段为**数据库事务 + 条件 UPDATE 的 affected rows 裁决**，MUST NOT 依赖先查后改序列；不允许出现"stage 已 LOGIN_COMPLETE 但会话未建"或"会话已建但 stage 未推进"的中间态。

#### Scenario: 一次认证 finish 成功才建立会话

- **WHEN** 客户端完成 `POST /api/open/v2.0/public/login/init_login_state` → `GET /api/open/v2.0/public/login/list_first_authns` → `GET /api/open/v2.0/public/login/begin_first_auth` → `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password`（正确密码）→ `POST /api/open/v2.0/public/login/finish_first_auth` 完整链路
- **THEN** 仅在 `POST /api/open/v2.0/public/login/finish_first_auth` 的响应中 MUST 出现 `Set-Cookie: idaas_login_session=SS...`；之前所有响应 MUST NOT 包含该 Cookie；服务端 MUST 恰好存在一条与该 LoginState 关联的 `UserLoginSession` 记录，其 `userLoginSessionId` 等于 Cookie 值、`udAccountUuid` 非空、`finishAuthIds` 包含 `step1AuthnSourceUuid`

#### Scenario: WAIT_STEP1_AUTHN 调 query_steps 不建立会话

- **WHEN** 客户端刚完成 `POST /api/open/v2.0/public/login/init_login_state`（无已有 SSO 会话），随后调用 `GET /api/open/v2.0/public/login/query_steps?loginStateId=...`
- **THEN** 响应 MUST 为 200、`data.currentSteps.stage=="WAIT_STEP1_AUTHN"`；响应头 MUST NOT 包含 `Set-Cookie: idaas_login_session=...`；服务端 MUST NOT 存在任何与该 `loginStateId` 关联的 `UserLoginSession`

#### Scenario: SSO 快速路径复用已有会话

- **WHEN** 客户端在携带有效 `idaas_login_session=SSOLD` Cookie 的情况下调用 `POST /api/open/v2.0/public/login/init_login_state`，且 2FA/改密策略均返回"不需要"
- **THEN** 新建的 LoginState MUST 在响应前被 `next()` 一次性推进到 `LOGIN_COMPLETE`，`bindSessionId` MUST 等于 `SSOLD`；服务端 MUST NOT 生成新的 `userLoginSessionId`，已有 `SSOLD` 的 `finishAuthIds` MUST 被累加（若本次有新认证源），响应 MUST NOT 包含新的 `Set-Cookie: idaas_login_session=...`（或仅包含与 `SSOLD` 相同值的 Cookie 刷新）

#### Scenario: 会话建立与 stage 推进原子性

- **WHEN** 通过测试钩子让"建立会话"步骤在 `POST /api/open/v2.0/public/login/finish_first_auth` 中抛异常
- **THEN** 事务回滚后 LoginState 的 stage MUST 仍为 `WAIT_STEP1_AUTHN`，MUST NOT 存在任何新建的 `UserLoginSession`，MUST NOT 写任何 Cookie，trace MUST 保持 `AUTHENTICATED` 可重试

---

### Requirement: Session Cookie 属性

下发 `idaas_login_session` Cookie 时，系统 SHALL 设置以下属性，且 MUST NOT 硬编码为与运行时不符的值：

- `Path=/`
- `HttpOnly=true`（防 XSS 读取）
- `Secure`：MUST 取当前请求的 `request.isSecure()`，HTTPS 请求下发 `Secure`，HTTP 请求 MUST NOT 下发 `Secure`；MUST NOT 固定写 `Secure=true`
- `SameSite`：MUST 取运行时配置（对齐 EO `IDPHolder.getSameSite()`），Demo 默认 `Lax`；MUST NOT 固定写 `None`
- 登录成功下发会话 Cookie 时 MUST NOT 设置 `Max-Age` 或 `Expires`（浏览器 Session Cookie，关闭浏览器即失效）；服务端 TTL 由数据库的 `expires_at` 承载
- Cookie 值 MUST 以 `SS` 前缀开头（形态为 `SS` + 43 字符，**无下划线分隔符**），校验规则为 `startsWith("SS")`，随机部分 MUST 不可预测

`Max-Age` 的两条规则场景不同、MUST NOT 互相矛盾：**下发**会话 Cookie（登录成功）时 MUST NOT 设置 `Max-Age`/`Expires`；**清除**会话 Cookie（logout 或会话失效）时 MUST 使用 `Max-Age=0`。

Cookie 值本身 MUST NOT 被用作身份判定的唯一依据；服务端读取 Cookie 后 MUST 按"会话读取三级"规则查存储，并校验记录存在且 `expires_at` 未过期（Demo 单租户，MUST NOT 依赖 `enterpriseUuid` 校验）。

#### Scenario: HTTPS 请求下发 Secure Cookie

- **WHEN** 客户端通过 HTTPS 完成登录，`POST /api/open/v2.0/public/login/finish_first_auth` 响应被检查
- **THEN** `Set-Cookie` 头 MUST 包含 `idaas_login_session=SS...; Path=/; HttpOnly; Secure; SameSite=Lax`（属性顺序可变），MUST NOT 包含 `Max-Age` 或 `Expires`

#### Scenario: HTTP 请求不下发 Secure

- **WHEN** 客户端通过纯 HTTP（Demo 本地开发场景）完成登录，`POST /api/open/v2.0/public/login/finish_first_auth` 响应被检查
- **THEN** `Set-Cookie` 头 MUST 包含 `idaas_login_session=SS...; Path=/; HttpOnly; SameSite=Lax`，MUST NOT 包含 `Secure` 属性，MUST NOT 包含 `Max-Age` 或 `Expires`

#### Scenario: Cookie 值以 SS 前缀且不可预测

- **WHEN** 两个不同用户分别完成登录，检查两次下发的 `idaas_login_session` Cookie 值
- **THEN** 两个值 MUST 均以 `SS` 开头且 MUST NOT 含 `SS_` 这样的下划线分隔符，MUST 不相等，MUST 不包含用户名、`udAccountUuid`、`loginStateId` 等任何可识别身份的子串（防会话固定/信息泄露）

#### Scenario: 伪造 Cookie 值不被接受

- **WHEN** 客户端在请求头中携带 `Cookie: idaas_login_session=SSfake000`（服务端从未下发过）访问受保护资源 `GET /oidc/userinfo`
- **THEN** 响应 MUST 为 401（或 302 跳登录页），MUST NOT 返回任何用户信息；服务端 MUST 按"存储中不存在"处理，并 MUST 清除该无效 Cookie（下发 `Set-Cookie: idaas_login_session=; Path=/; Max-Age=0`）

---

### Requirement: bindSessionId 非空时必须要求会话存在且 ID 完全相等

`@IDaaSLoginState` 参数解析器（以及等价的请求前置校验层）SHALL 执行以下严格规则，修正 EO 源码缺口（§15.4 严重度"高"：`IDaaSLoginStateResolver` 仅在成功加载到 session 时比较 `bindSessionId`）：

- 若 `LoginState.bindSessionId` 为空：按常规流程加载 LoginState，不强制要求会话存在
- 若 `LoginState.bindSessionId` 非空：MUST 同时满足以下三个条件，任一不满足 MUST 拒绝请求并返回 400、`success=false`、`code=LOGIN_STATE_INVALID`（会话绑定不一致）：
  1. 当前请求携带 `idaas_login_session` Cookie 且值非空
  2. 按该 Cookie 值能在存储中查到未过期的 `UserLoginSession` 记录
  3. 查到的 `userLoginSessionId` 与 `LoginState.bindSessionId` **完全相等**（字符串严格相等，MUST NOT 使用 `contains`、前缀匹配或忽略大小写）

MUST NOT 出现"LoginState 已绑定会话但请求未携带 Cookie 时仍然放行"的行为。

#### Scenario: bindSessionId 非空且 Cookie 匹配时放行

- **WHEN** LoginState 的 `bindSessionId=="SSabc"`，客户端请求携带 `Cookie: idaas_login_session=SSabc`，存储中存在 `userLoginSessionId=="SSabc"` 的未过期会话，调用 `GET /api/open/v2.0/public/login/query_steps?loginStateId=...`
- **THEN** 响应 MUST 为 200、`success=true`，`data.currentSteps` 非空

#### Scenario: bindSessionId 非空但 Cookie 缺失时拒绝

- **WHEN** LoginState 的 `bindSessionId=="SSabc"`，客户端请求**不携带**任何 `idaas_login_session` Cookie，调用 `GET /api/open/v2.0/public/login/query_steps?loginStateId=...`
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_STATE_INVALID`，MUST NOT 返回 `data.currentSteps`；MUST NOT 因"会话为空"而静默放行

#### Scenario: bindSessionId 非空但 Cookie 值不匹配时拒绝

- **WHEN** LoginState 的 `bindSessionId=="SSabc"`，客户端请求携带 `Cookie: idaas_login_session=SSxyz`（`SSxyz` 是另一合法会话，属于其他 LoginState），调用 `GET /api/open/v2.0/public/login/query_steps?loginStateId=...`
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_STATE_INVALID`；MUST NOT 返回 `data.currentSteps`；MUST NOT 把 `SSxyz` 的会话上下文注入到本次请求

#### Scenario: bindSessionId 非空但 Cookie 对应会话已过期时拒绝

- **WHEN** LoginState 的 `bindSessionId=="SSabc"`，客户端携带 `Cookie: idaas_login_session=SSabc`，但存储中 `SSabc` 的 `expiresAt` 已早于当前时间（或记录已被 logout 删除），调用 `GET /api/open/v2.0/public/login/query_steps?loginStateId=...`
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_STATE_INVALID`；服务端 MUST 清除该无效 Cookie（`Max-Age=0`）；MUST NOT 返回任何 LoginState 内部字段

#### Scenario: 字符串严格相等而非前缀匹配

- **WHEN** LoginState 的 `bindSessionId=="SSabc"`，客户端携带 `Cookie: idaas_login_session=SSabcextended`（前缀匹配但完整值不等）
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_STATE_INVALID`；MUST NOT 因 `startsWith` 或 `contains` 通过校验

---

### Requirement: 会话读取三级：Request Attribute → Cookie → 存储

`LoginSessionManager.fetchUserSession()` SHALL 按**三级顺序**读取会话，任一级命中即返回，MUST NOT 跳级：

1. **Request Attribute**：同一请求内已解析过的会话 MUST 直接复用，MUST NOT 再读 Cookie 或查存储
2. **Cookie**：读取请求的 `idaas_login_session` Cookie；值缺失、为空或不以 `SS` 开头 MUST 视为未命中
3. **存储**：按 `session_id` 查 `login_session` 表；记录不存在或 `expires_at` 早于当前时间 MUST 视为未命中

命中后 MUST 调用 `touch()` 刷新 `lastSeenAt`（回写节流规则见"2 小时滑动过期"），并 MUST 把会话对象写入 Request Attribute 供本次请求后续复用。三级全部未命中时 MUST 返回空会话、MUST 清除无效 Cookie（`Max-Age=0`）、MUST NOT 抛异常。

#### Scenario: 同一请求内第二次读取命中 Request Attribute

- **WHEN** 在一次请求处理过程中连续两次调用 `LoginSessionManager.fetchUserSession()`，第一次已由 Cookie + 存储解析出会话
- **THEN** 第二次调用 MUST 直接返回 Request Attribute 中的同一会话对象，MUST NOT 再触发存储查询（通过存储层读计数器或 mock 验证）

#### Scenario: Cookie 命中后 touch 并写入 Request Attribute

- **WHEN** 客户端携带有效 `Cookie: idaas_login_session=SSabc` 访问受保护资源 `GET /oidc/userinfo`，存储中存在未过期的 `SSabc`
- **THEN** 系统 MUST 从存储加载该会话、MUST 调用 `touch()` 把 `lastSeenAt` 刷新为当前时间、MUST 把会话写入 Request Attribute，随后 MUST 返回 200 与用户信息

#### Scenario: 三级全部未命中时返回空会话并清 Cookie

- **WHEN** 客户端携带 `Cookie: idaas_login_session=SSnotexist`（存储中无该记录）访问受保护资源 `GET /oidc/userinfo`
- **THEN** `fetchUserSession()` MUST 返回空会话且 MUST NOT 抛异常；响应 MUST 为 401，MUST 下发 `Set-Cookie: idaas_login_session=; Path=/; Max-Age=0`，MUST NOT 返回任何用户信息字段

---

### Requirement: 2 小时滑动过期

`UserLoginSession` 的存储 TTL SHALL 默认为 **2 小时**（7200 秒），对齐 EO 租户"会话不活跃时间"默认值，MUST NOT 使用固定 30 分钟。

会话 MUST 采用**滑动过期**策略：
- 每次成功读取会话（通过 `LoginSessionManager.fetchUserSession()` 三级读取：Request Attribute → Cookie → 存储）MUST 调用 `touch()` 把 `lastSeenAt`（数据库列 `last_seen_at`）刷新为当前时间
- 存储层 MUST 在 `lastSeenAt` 变化后把 `expiresAt` 重置为 `lastSeenAt + 2h`
- 为减少写压力，当 `lastSeenAt` 距当前时间**不足 60 秒**时 MUST 跳过本次回写（仅刷新内存中的 `lastSeenAt`）；超过 60 秒 MUST 把新的 `lastSeenAt` 与 `expiresAt` 一并回写到存储

MUST NOT 采用"绝对过期"（从创建起 2 小时后无论是否活跃都失效）。已过期的会话 MUST 在下次读取时被识别为无效：删除存储记录、清除 Cookie（`Max-Age=0`）、清除 Request Attribute，返回空会话。

#### Scenario: 活跃会话持续刷新不过期

- **WHEN** 客户端在登录成功后每 30 分钟访问一次受保护资源 `GET /oidc/userinfo`，持续 6 小时
- **THEN** 每次访问 MUST 返回 200 且携带有效用户信息；会话的 `expiresAt` MUST 在每次访问后被刷新到"`lastSeenAt` + 2h"；6 小时内 MUST NOT 出现因 TTL 到期而失效的情况

#### Scenario: 2 小时不活跃后会话失效

- **WHEN** 客户端登录成功后，通过测试钩子把会话的 `lastSeenAt` 与 `expiresAt` 同时推进到 2 小时零 1 秒之后，再访问受保护资源 `GET /oidc/userinfo`
- **THEN** 响应 MUST 为 401（或 302 跳登录页）；服务端 MUST 删除该 `UserLoginSession` 记录，MUST 下发清除 Cookie 的 `Set-Cookie: idaas_login_session=; Path=/; Max-Age=0` 指令；MUST NOT 返回任何用户信息

#### Scenario: lastSeenAt 距当前不足 60 秒时跳过回写

- **WHEN** 客户端在 10 秒内连续两次访问受保护资源 `GET /oidc/userinfo`（会话的 `lastSeenAt` 距当前不足 60 秒）
- **THEN** 两次响应 MUST 均为 200；第二次访问 MUST NOT 触发存储层回写（通过存储层写计数器或 mock 验证），MUST 直接返回第一次读取的会话上下文

#### Scenario: 滑动过期不是绝对过期

- **WHEN** 客户端登录成功后持续活跃 3 小时（每 30 分钟访问一次受保护资源 `GET /oidc/userinfo`），随后检查会话状态
- **THEN** 会话 MUST 仍然有效；`expiresAt` MUST 大于当前时间；MUST NOT 因"创建时间已超过 2 小时"而失效

---

### Requirement: logout 删除会话且幂等

`GET /api/bff/v2.0/public/portal/user/logout` SHALL 执行以下动作：

1. 从请求中读取 `idaas_login_session` Cookie 值
2. 若值非空且存储中存在对应记录：MUST 删除该 `UserLoginSession` 记录
3. MUST 下发清除 Cookie 的 `Set-Cookie: idaas_login_session=; Path=/; Max-Age=0` 指令（清除场景 MUST 使用 `Max-Age=0`）
4. MUST 返回 `success=true`，`data.redirectUri` 指向全局退出后重定向地址，`data.spLogoutUrls` 为各应用配置的 SP 退出地址列表（Demo 可为空数组）

logout MUST 是**幂等**的：
- 对已删除的会话再次 logout MUST 仍返回 `success=true`，MUST NOT 抛 404 或 500
- 对未携带 Cookie 的请求 logout MUST 仍返回 `success=true`（仅下发清除 Cookie 指令）
- 对伪造 Cookie 值的请求 logout MUST 仍返回 `success=true`

logout MUST NOT 删除任何 `LoginState` 记录（LoginState 生命周期独立于会话，由 `fetch_result` 或 TTL 管理）。

#### Scenario: 正常 logout 删除会话并清 Cookie

- **WHEN** 客户端携带有效 `Cookie: idaas_login_session=SSabc` 调用 `GET /api/bff/v2.0/public/portal/user/logout`
- **THEN** 响应 MUST 为 200、`success=true`，`data.redirectUri` 非空；响应头 MUST 包含 `Set-Cookie: idaas_login_session=; Path=/; Max-Age=0`；服务端 MUST 不再存在 `userLoginSessionId=="SSabc"` 的记录

#### Scenario: 重复 logout 幂等

- **WHEN** 客户端在第一次 `GET /api/bff/v2.0/public/portal/user/logout` 成功后，携带已被清除的 Cookie（或完全不携带 Cookie）再次调用 `GET /api/bff/v2.0/public/portal/user/logout`
- **THEN** 第二次响应 MUST 仍为 200、`success=true`，MUST NOT 返回 404/500，MUST NOT 抛异常；响应头 MUST 仍包含清除 Cookie 指令（`Set-Cookie: idaas_login_session=; Path=/; Max-Age=0`）

#### Scenario: logout 后重放旧 Cookie 被拒绝

- **WHEN** 客户端在 logout 成功后，从本地存储中取出旧的 `SSabc` Cookie 值，携带 `Cookie: idaas_login_session=SSabc` 访问受保护资源 `GET /oidc/userinfo`
- **THEN** 响应 MUST 为 401（或 302 跳登录页），MUST NOT 返回任何用户信息；服务端 MUST 再次下发清除 Cookie 指令（`Max-Age=0`）

#### Scenario: logout 不影响 LoginState

- **WHEN** 客户端在 stage=`LOGIN_COMPLETE` 的 LoginState 上调用 `GET /api/bff/v2.0/public/portal/user/logout`
- **THEN** 会话 MUST 被删除，但 LoginState 记录 MUST 仍然存在（stage 仍为 `LOGIN_COMPLETE`）；后续对该 `loginStateId` 的 `@IDaaSLoginState` 接口调用 MUST 因 `bindSessionId` 非空但会话不存在而被拒绝（见"bindSessionId 非空时必须要求会话存在且 ID 完全相等"）

#### Scenario: 伪造 Cookie 值 logout 仍成功

- **WHEN** 客户端携带 `Cookie: idaas_login_session=SSneverexisted` 调用 `GET /api/bff/v2.0/public/portal/user/logout`
- **THEN** 响应 MUST 为 200、`success=true`；MUST NOT 抛 500；MUST 下发清除 Cookie 指令（`Set-Cookie: idaas_login_session=; Path=/; Max-Age=0`）

---

### Requirement: 受保护资源校验会话

Demo 的受保护资源指 `GET /oidc/userinfo`（其 `access_token` 校验细则见 `authorization-code-exchange` 规格；本条约束的是会话层规则，两层凭据任一校验失败 MUST 拒绝）。受保护资源 SHALL 在返回业务数据之前完成会话校验：

1. 从请求中读取 `idaas_login_session` Cookie
2. 若 Cookie 缺失、值为空、格式非法（不以 `SS` 开头）、存储中不存在、或已过期：MUST 返回 401（或 302 跳登录页，按 Demo 统一策略），MUST NOT 返回任何用户信息字段
3. 若校验通过：MUST 把 `UserLoginSession` 注入请求上下文，调用 `touch()` 刷新 `lastSeenAt`，返回 200 与最小用户信息（至少包含 `udAccountUuid`、`username`）

`GET /api/open/v2.0/public/portal/user/index` MUST NOT 被列入受保护资源清单（它是公开端点，见"index 为公开端点"要求）；Demo MUST NOT 提供 `/api/session/me` 端点。

受保护资源 MUST NOT 接受"仅携带 `loginStateId` 而无会话 Cookie"的请求作为已登录凭据；`loginStateId` 只表示流程，不表示已登录状态。

MUST NOT 出现"stage=`WAIT_STEP1_AUTHN` 的 LoginState 能访问受保护资源"的情况。

#### Scenario: 有效会话访问受保护资源成功

- **WHEN** 客户端携带有效 `Cookie: idaas_login_session=SSabc`（并按 `authorization-code-exchange` 规格携带有效凭据）调用 `GET /oidc/userinfo`
- **THEN** 响应 MUST 为 200、`success=true`，`data` MUST 包含非空的用户标识与用户名；会话的 `lastSeenAt` MUST 被 `touch()` 刷新

#### Scenario: 无 Cookie 访问受保护资源被拒绝

- **WHEN** 客户端不携带任何 `idaas_login_session` Cookie 调用 `GET /oidc/userinfo`
- **THEN** 响应 MUST 为 401（或 302 跳登录页），`success=false`；MUST NOT 返回任何用户信息字段

#### Scenario: 仅携带 loginStateId 不足以访问受保护资源

- **WHEN** 客户端完成 `POST /api/open/v2.0/public/login/init_login_state` 拿到 `loginStateId=SExxx`（stage=`WAIT_STEP1_AUTHN`，未建立会话），携带 `Cookie: loginStateId=SExxx`（或把 `loginStateId` 放在 query）调用 `GET /oidc/userinfo`，但**不携带** `idaas_login_session`
- **THEN** 响应 MUST 为 401（或 302），MUST NOT 返回用户信息；MUST NOT 因"有 loginStateId"而放行

#### Scenario: 过期会话访问受保护资源被拒绝

- **WHEN** 客户端携带 `Cookie: idaas_login_session=SSabc`，但存储中 `SSabc` 的 `expiresAt` 已早于当前时间，调用 `GET /oidc/userinfo`
- **THEN** 响应 MUST 为 401（或 302）；服务端 MUST 删除该过期会话记录，MUST 下发清除 Cookie 指令（`Max-Age=0`）；MUST NOT 返回用户信息

#### Scenario: logout 后重放 Cookie 访问受保护资源被拒绝

- **WHEN** 客户端在 logout 成功后，从本地存储取出旧 `SSabc` 值，携带 `Cookie: idaas_login_session=SSabc` 调用 `GET /oidc/userinfo`
- **THEN** 响应 MUST 为 401，`success=false`；MUST NOT 返回任何用户信息；服务端 MUST 再次下发清除 Cookie 指令（`Max-Age=0`）

---

### Requirement: index 为公开端点

`GET /api/open/v2.0/public/portal/user/index` SHALL 是**公开端点**（登录前用于下发 CSRF Cookie），MUST NOT 要求已登录会话：

- 无会话时 MUST 仍返回 200、`success=true`，MUST 下发 `idaas_csrf_token` Cookie，MUST NOT 返回任何用户信息字段
- 持有效会话时 MAY 在响应中附带用户信息（如 `udAccountUuid`、`username`）
- 持无效或伪造的会话 Cookie 时 MUST 返回 200（MUST NOT 返回 401），MUST NOT 返回任何用户信息字段，并 MUST 清除该无效会话 Cookie（`Set-Cookie: idaas_login_session=; Path=/; Max-Age=0`）

`GET /api/open/v2.0/public/portal/user/index` MUST NOT 被当作受保护资源，MUST NOT 因缺少会话而返回 401。

#### Scenario: 不携带会话 Cookie 调 index 仍返回 200 并下发 CSRF Cookie

- **WHEN** 客户端不携带任何 `idaas_login_session` Cookie 调用 `GET /api/open/v2.0/public/portal/user/index`
- **THEN** 响应 MUST 为 200、`success=true`，MUST 包含 `Set-Cookie: idaas_csrf_token=CT...`，MUST NOT 返回任何用户信息字段，MUST NOT 返回 401

#### Scenario: 持有效会话调 index MAY 附带用户信息

- **WHEN** 客户端携带有效 `Cookie: idaas_login_session=SSabc` 调用 `GET /api/open/v2.0/public/portal/user/index`
- **THEN** 响应 MUST 为 200、`success=true`，MAY 附带该会话对应的用户信息字段；MUST 仍下发 `idaas_csrf_token` Cookie

#### Scenario: 持无效或伪造会话 Cookie 调 index 返回 200 并清除该 Cookie

- **WHEN** 客户端携带 `Cookie: idaas_login_session=SSfake000`（服务端从未下发过，或已过期/已 logout）调用 `GET /api/open/v2.0/public/portal/user/index`
- **THEN** 响应 MUST 为 200，MUST NOT 返回任何用户信息字段，MUST 清除该无效会话 Cookie（下发 `Set-Cookie: idaas_login_session=; Path=/; Max-Age=0`），MUST NOT 返回 401

---

### Requirement: CSRF Token 下发与校验

`GET /api/open/v2.0/public/portal/user/index` SHALL 下发名为 `idaas_csrf_token` 的 Cookie，其值 MUST 以 `CT` 前缀开头（形态为 `CT` + 43 字符，无下划线分隔符，校验规则为 `startsWith("CT")`），且 MUST 满足 `HttpOnly=false`（即 MUST NOT 输出 `HttpOnly` 属性，保证前端 JS 可读取后回传）；同一响应 MUST **恰好写一次**该 `Set-Cookie`，MUST NOT 复刻 EO 的重复写行为。

所有登录接口（`/api/open/v2.0/public/login/*` 与插件认证端点）MUST 要求请求 **query** 携带 `__csrf_token` 参数——即使方法是 POST 也 MUST 从 query 读取，MUST NOT 仅从 body 或 header 读取：

- `__csrf_token` 缺失 → MUST 返回 400、`success=false`，MUST NOT 进入业务逻辑
- `__csrf_token` 与请求携带的 `idaas_csrf_token` Cookie 值不相等 → MUST 返回 400、`success=false`，MUST NOT 进入业务逻辑

> 本变更各规格的示例 URL 为聚焦各自语义而省略了 `__csrf_token`，MUST NOT 据此推断该参数可选。

#### Scenario: index 响应恰好包含一个 idaas_csrf_token 的 Set-Cookie 且 HttpOnly=false

- **WHEN** 客户端调用 `GET /api/open/v2.0/public/portal/user/index` 并检查全部响应头
- **THEN** 响应头 MUST 恰好包含**一个**名为 `idaas_csrf_token` 的 `Set-Cookie`，其值 MUST 以 `CT` 开头，MUST 包含 `Path=/`，且 MUST 满足 `HttpOnly=false`（MUST NOT 出现 `HttpOnly` 属性）

#### Scenario: 登录接口缺少 __csrf_token 被拒绝

- **WHEN** 客户端携带 `Cookie: idaas_csrf_token=CTaaa` 调用 `POST /api/open/v2.0/public/login/init_login_state`，但 query 中**不含** `__csrf_token`
- **THEN** 响应 MUST 为 400、`success=false`，MUST NOT 创建任何 LoginState，MUST NOT 返回 `data.loginStateId`

#### Scenario: __csrf_token 与 Cookie 值不等被拒绝（POST 也从 query 读）

- **WHEN** 客户端携带 `Cookie: idaas_csrf_token=CTaaa`，调用 `POST /api/open/v2.0/public/login/init_login_state?__csrf_token=CTbbb`（`__csrf_token` 位于 query 而非 body）
- **THEN** 响应 MUST 为 400、`success=false`，MUST NOT 创建任何 LoginState；服务端 MUST 从 query 而非 body 读取该参数

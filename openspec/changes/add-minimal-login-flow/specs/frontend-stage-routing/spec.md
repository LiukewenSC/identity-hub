## ADDED Requirements

### Requirement: 四级优先级恢复 loginStateId

登录页前端 SHALL 按固定优先级确定本次使用的 `loginStateId`，优先级从高到低为：① URL（hash）中有效的 `loginStateId`；② sessionStorage 中有效的 `loginStateId`；③ URL 中的 `sp_code`（以其为 `spCode` 调用初始化接口新建流程）；④ 以上皆无时默认新建一个普通用户门户流程。较高优先级来源存在且有效时 MUST 被采用，MUST NOT 被较低优先级来源覆盖。

#### Scenario: URL 携带有效 loginStateId

- **WHEN** 登录页 URL hash 中含有效的 `loginStateId=SExxx`，同时 sessionStorage 中也存有另一个 `loginStateId=SEyyy`
- **THEN** 前端 SHALL 采用 URL 中的 `SExxx`，MUST NOT 使用 sessionStorage 的 `SEyyy`，也不新建流程

#### Scenario: URL 无、sessionStorage 有效

- **WHEN** URL hash 未携带 `loginStateId`，但 sessionStorage 中存有有效的 `loginStateId=SEyyy`
- **THEN** 前端 SHALL 采用 sessionStorage 中的 `SEyyy` 继续流程

#### Scenario: 前两者皆无但 URL 有 sp_code

- **WHEN** URL 与 sessionStorage 均无有效 `loginStateId`，但 URL hash 携带 `sp_code=<密文>`
- **THEN** 前端 SHALL 以该 `sp_code` 作为 `spCode` 调用初始化接口新建流程，并使用返回的 `loginStateId`

#### Scenario: 全部缺失时默认新建

- **WHEN** URL 无 `loginStateId`、sessionStorage 无 `loginStateId`、URL 也无 `sp_code`
- **THEN** 前端 SHALL 调用初始化接口默认新建一个流程（普通用户门户），并使用返回的 `loginStateId`

---

### Requirement: 成功获取 loginStateId 后写入 sessionStorage 并同步 URL hash

前端 SHALL 在成功获得一个有效 `loginStateId`（无论来自新建还是恢复）后，立即把它写入 sessionStorage，并同步到 URL hash，使刷新与分享链接都能定位到同一流程。写入 sessionStorage 与同步 hash 的值 MUST 一致。

#### Scenario: 新建后写入 sessionStorage

- **WHEN** 前端通过初始化接口新建流程拿到 `loginStateId=SEnew`
- **THEN** 前端 SHALL 把 `SEnew` 写入 sessionStorage（同一键），后续恢复优先级②可读取到该值

#### Scenario: 同步到 URL hash

- **WHEN** 前端拿到有效 `loginStateId=SEnew`
- **THEN** 前端 SHALL 把 URL hash 更新为包含 `loginStateId=SEnew`，且 hash 中的值与写入 sessionStorage 的值完全相同

---

### Requirement: 前端启动时获取 clientId 与 CSRF Token

前端启动时 MUST 先调用 `GET /api/public/bff/v1.2/frontend/login_data` 获取 `clientId`，并在后续 `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password` 的 body 中回传该 `clientId`。同时，`GET /api/open/v2.0/public/portal/user/index` 为公开端点，登录前即下发 `idaas_csrf_token` Cookie（HttpOnly=false），前端 MUST 从该 Cookie 读取 `__csrf_token` 值并附加在每个请求的 query 参数中（即使 POST 请求也 MUST 将 `__csrf_token` 放在 query 而非 body）。

#### Scenario: 启动时获取 clientId

- **WHEN** 登录页加载完成
- **THEN** 前端 MUST 调用 `GET /api/public/bff/v1.2/frontend/login_data`，从响应中提取 `clientId` 并缓存，后续 `validate_password` 请求 body 中 MUST 携带该 `clientId`

#### Scenario: 每个请求携带 CSRF Token

- **WHEN** 前端发起任何 API 请求（GET 或 POST）
- **THEN** 请求 URL MUST 附加 `?__csrf_token=<value>`（从 `idaas_csrf_token` Cookie 读取），即使 POST 也 MUST 放在 query 而非 body

---

### Requirement: stage 驱动路由采用同路径 Callback / 异路径跳转

前端路由 SHALL 由服务端返回的 `stage` 驱动。当推进前后的目标页面对应同一路由路径时，前端 MUST 走 Callback（在当前页面内回调/局部刷新，不重新跳转整页）；仅当目标页面对应不同路由路径时，前端才 SHALL 发起路径跳转。前端 MUST NOT 在每次 `stage` 变化时都无条件重新跳转整页。

#### Scenario: 同路径推进走 Callback

- **WHEN** 一次操作使 `stage` 在映射到同一路由路径的范围内变化（例如仍停留在认证页路径内的子状态切换）
- **THEN** 前端 SHALL 通过 Callback 在当前页面内更新，MUST NOT 触发整页重新跳转

#### Scenario: 异路径变化才跳转

- **WHEN** `stage` 变化导致目标页面映射到与当前不同的路由路径（例如从认证源列表路径切换到完成跳转路径）
- **THEN** 前端 SHALL 发起一次到目标路径的跳转，且仅跳转一次

---

### Requirement: 直接渲染 init 返回的 currentSteps.stage，不额外调用 query_steps

初始化接口（`init_login_state`）的响应已包含 `currentSteps.stage`。前端 SHALL 直接使用该 `stage` 渲染对应页面，MUST NOT 在初始化之后再对同一 `loginStateId` 追加调用一次 `GET /api/open/v2.0/public/login/query_steps` 来获取本已返回的 `stage`。

#### Scenario: init 返回 stage 后直接渲染

- **WHEN** 前端调用初始化接口，响应 `currentSteps.stage=WAIT_STEP1_AUTHN`
- **THEN** 前端 SHALL 直接渲染认证源列表/密码表单页，且 MUST NOT 紧跟着再发起一次 `GET /api/open/v2.0/public/login/query_steps` 请求

---

### Requirement: stage 到页面映射与未知 stage 兜底

前端 SHALL 依据 `stage` 映射到确定页面：`WAIT_STEP1_AUTHN` → 认证源列表与密码表单页；`LOGIN_COMPLETE` → 调用 `POST /api/open/v2.0/public/login/fetch_result` 并按返回的 CSRD 跳转回 SP。对于任何未在映射表中定义的未知 `stage`，前端 MUST 显示明确的错误提示，MUST NOT 出现白屏或无提示的空页面。

> 注记：EO 前端对未知 stage 无兜底（静默 no-op），此为 Demo 的主动改进。

#### Scenario: WAIT_STEP1_AUTHN 渲染认证页

- **WHEN** 当前 `stage == WAIT_STEP1_AUTHN`
- **THEN** 前端 SHALL 渲染认证源列表及密码输入表单，供用户选择认证源并提交凭据

#### Scenario: LOGIN_COMPLETE 调 fetch_result 并按 CSRD 跳转

- **WHEN** 当前 `stage == LOGIN_COMPLETE`
- **THEN** 前端 SHALL 调用 `POST /api/open/v2.0/public/login/fetch_result` 获取 `crossSiteRedirectDirective`，并按其 `method` 消费 CSRD：`method=GET` 时使用 `new URL(action)` + `searchParams.append` 拼接参数后重定向；`method=POST` 时动态创建 `<form>` + hidden inputs + `submit()` 提交。复刻 EO 的 `if (param.key && param.value)` 逻辑——空值参数 SHALL 被静默丢弃。MUST NOT 停留在登录页

#### Scenario: 未知 stage 显示明确错误而非白屏

- **WHEN** 服务端返回一个前端映射表未覆盖的 `stage` 值（例如未来新增的阶段）
- **THEN** 前端 SHALL 渲染明确的错误提示文案（可见文本），MUST NOT 呈现白屏或空白无提示页面

---

### Requirement: 页面刷新后从 URL 或 sessionStorage 恢复并重建正确页面

前端 SHALL 支持在页面刷新（F5）后恢复登录流程：优先从 URL hash 的 `loginStateId` 恢复，其次从 sessionStorage 恢复，并据恢复到的流程重新向服务端确认 `stage` 后重建到正确页面。刷新 MUST NOT 丢失正在进行的流程而错误地新建流程（当 URL 或 sessionStorage 存在有效 `loginStateId` 时）。

#### Scenario: 刷新后从 URL 恢复

- **WHEN** 用户在认证页刷新浏览器（F5），URL hash 仍含有效 `loginStateId=SExxx`
- **THEN** 前端 SHALL 用 `SExxx` 恢复流程，确认其 `stage` 后重建到与刷新前一致的页面，MUST NOT 新建流程

#### Scenario: URL 无 hash 时从 sessionStorage 恢复

- **WHEN** 用户刷新页面，URL hash 未携带 `loginStateId`，但 sessionStorage 存有有效的 `loginStateId=SEyyy`
- **THEN** 前端 SHALL 用 `SEyyy` 恢复流程并重建正确页面

---

> 受保护资源的会话校验规则见 `login-session-establishment` 能力规格。

---

### Requirement: fetch_result 后不得再调用 query_steps

`POST /api/open/v2.0/public/login/fetch_result` 成功后 `LoginState` 已被删除（流程终结）。前端 SHALL 在成功调用 `fetch_result` 并拿到 CSRD 后进入跳转，MUST NOT 再以同一 `loginStateId` 调用 `GET /api/open/v2.0/public/login/query_steps` 或其它流程接口。

#### Scenario: 拿到 CSRD 后直接跳转不再查询

- **WHEN** 前端成功调用 `POST /api/open/v2.0/public/login/fetch_result` 得到 `crossSiteRedirectDirective`
- **THEN** 前端 SHALL 直接按 CSRD 跳转，MUST NOT 再对同一 `loginStateId` 发起 `GET /api/open/v2.0/public/login/query_steps`（若发起，服务端将因 LoginState 已删除返回 `code="LOGIN_STATE_INVALID"` 失败）

---

### Requirement: logout 后跳回登录页并重新初始化

前端调用 `GET /api/bff/v2.0/public/portal/user/logout` 成功后 MUST 跳回登录页并重新执行初始化流程（获取 `clientId`、新建或恢复 `loginStateId`），形成完整的登录-登出闭环。

#### Scenario: logout 后回到登录页重新 init

- **WHEN** 用户点击登出，前端调用 `GET /api/bff/v2.0/public/portal/user/logout` 且响应成功
- **THEN** 前端 MUST 导航回登录页，清除 sessionStorage 中的 `loginStateId`，并重新调用 `GET /api/public/bff/v1.2/frontend/login_data` 与初始化接口，MUST NOT 停留在已登出的空白页面

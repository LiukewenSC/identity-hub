## ADDED Requirements

### Requirement: 拦截 SP 发起地址并 302 跳登录页

Demo MUST 只实现 `GET /oauth/authorize?client_id={ClientId}` 一条拦截规则；EO 的其余 SP 发起地址（OIDC `/oidc/authorize`、JWT `/enduser/sp/sso/{应用ID}`、SAML `/enduser/api/application/plugin_saml/{应用ID}/sp_sso`、CAS `/enduser/api/application/plugin_cas_apereo/{应用ID}/login`、非标准协议 `/enduser/application/{应用ID}/`、IDP 发起公共地址 `/api/bff/v1.2/enduser/portal/sso/go_{应用UUID}`）MAY 以配置项占位且默认禁用，MUST NOT 在 Demo 首版被启用。

拦截后 `SecuritySSOFilter` MUST 按以下顺序执行：
1. 解析请求得到目标应用信息（`applicationId`、`enterpriseId`）与原始请求（`action`、`method`、`parameters`、`postParameters`）
2. 生成自包含密文 `spCode`（见下条要求）
3. 调用 `initLoginState()` 创建 LoginState，初始 stage=`WAIT_STEP1_AUTHN`，把 `spCode` 解析出的原始请求写入 `LoginState.loginRequestCsrd`；若当前请求已携带有效 `idaas_login_session` Cookie，MUST 按 SSO 快速路径立即绑定 `bindSessionId` 并调用 `next()` 推进
4. MUST 返回 **302** 重定向到前端登录页 `#/login?loginStateId={loginStateId}&sp_code={spCode}`（hash 参数顺序统一为 `loginStateId` 在前、`sp_code` 在后；hash 参数名 `sp_code` 与 `POST /api/open/v2.0/public/login/init_login_state` JSON body 的 `spCode` 区分）

Filter 拦截后 MUST 302 到前端登录页，由前端读到 `stage=="LOGIN_COMPLETE"` 后再调用 `POST /api/open/v2.0/public/login/fetch_result`。Filter MUST NOT 直接放行到协议插件；MUST NOT 返回 200；MUST NOT 自行进入 `fetch_result` 流程；MUST NOT 把原始请求参数明文暴露在重定向 URL 中（仅允许出现在加密后的 `sp_code` 内）。

已有会话走 SSO 快速路径时，302 的 `Location` MUST NOT 把 `sp_code` 附加到前端 URL，MUST 仅附加 `loginStateId`。

#### Scenario: 未登录用户访问 /oauth/authorize 被拦截并 302

- **WHEN** 客户端不携带任何 `idaas_login_session` Cookie，请求 `GET /oauth/authorize?client_id=demo_app&redirect_uri=https://sp.example.com/callback&response_type=code&state=xyz123`
- **THEN** 响应 MUST 为 302，`Location` 头 MUST 指向前端登录页且 hash 中依次包含 `loginStateId=` 与 `sp_code=` 两个参数；服务端 MUST 新建一条 LoginState，其 `stage=="WAIT_STEP1_AUTHN"`、`loginRequestCsrd.action` 等于原始 `/oauth/authorize` 完整 URL、`loginRequestCsrd.method=="GET"`、`loginRequestCsrd.parameters` 包含 `client_id/redirect_uri/response_type/state` 四项；MUST NOT 直接放行到 OAuth2 协议插件

#### Scenario: 已登录用户访问 /oauth/authorize 走 SSO 快速路径

- **WHEN** 客户端携带有效 `Cookie: idaas_login_session=SSabc`，请求 `GET /oauth/authorize?client_id=demo_app&...`，且 2FA/改密策略均返回"不需要"
- **THEN** Filter MUST 生成 `spCode`、创建 LoginState、立即绑定 `bindSessionId="SSabc"`、调用 `next()` 一次性推进到 `LOGIN_COMPLETE`；随后 MUST 302 重定向到前端登录页，且 `Location` MUST 仅附加 `loginStateId`、MUST NOT 附加 `sp_code`；由前端读到 `stage=="LOGIN_COMPLETE"` 后再调用 `POST /api/open/v2.0/public/login/fetch_result`，MUST NOT 要求用户再次输入密码

#### Scenario: 非 SP 发起地址不被 Filter 拦截

- **WHEN** 客户端直接请求 `GET /api/open/v2.0/public/login/query_steps?loginStateId=...` 或 `GET /api/open/v2.0/public/portal/user/index`
- **THEN** Filter MUST NOT 拦截，请求 MUST 直接到达对应 Controller；MUST NOT 生成 `spCode`，MUST NOT 创建 LoginState

#### Scenario: 原始请求参数不出现在明文 URL

- **WHEN** 检查 Filter 返回的 302 `Location` 头
- **THEN** `Location` MUST NOT 出现明文的原始 query 参数（`client_id`、`redirect_uri`、`state`、`response_type`），这些参数 MUST 仅以加密形式存在于 `sp_code` 内；允许出现 `_t` 时间戳等与业务无关的缓存穿透参数

---

### Requirement: spCode 为自包含密文

`spCode` SHALL 是一个**自包含**的加密字符串，不依赖服务端缓存 TTL，其明文 MUST 是一个 JSON 对象，至少包含以下字段（对齐 EO `SPLoginSessionCode`）：

| 字段 | 类型 | 含义 |
|---|---|---|
| `uuid` | string | 对象初始化时的随机 UUID；加密完成后对外 `spCode` MUST 覆盖该字段值（防重放关联） |
| `spRedirectUrl` | string | SP 请求的 action 地址（完整 URL，含 query） |
| `applicationId` | string | 应用 purchaseId |
| `enterpriseId` | string | 企业 ID；解析后 MUST 与当前企业一致（Demo 单租户场景下退化为固定值校验） |
| `httpMethod` | string | 提交方式，默认 `GET`，可为 `POST` |
| `parameters` | List\<KeyAndValue\> | Query 参数键值对列表 |
| `postParameters` | List\<KeyAndValue\> | POST 表单体键值对列表（GET 请求时为空数组） |

加密 MUST 使用租户级密钥（Demo 可使用固定对称密钥），算法 MUST 为带完整性的 AEAD（如 AES-GCM）或等价的"加密 + MAC"组合，MUST NOT 使用无完整性保护的 ECB/CBC 裸模式；输出 MUST 为 **URL-Safe Base64 无填充**编码（`Base64.getUrlEncoder().withoutPadding()`），MUST 只包含 `[A-Za-z0-9_-]` 字符，MUST NOT 包含 `=` 填充。

`spCode` MUST 是不可预测、不可伪造的：攻击者在不知道密钥的情况下 MUST NOT 能构造出服务端接受的 `spCode`，MUST NOT 能修改密文中的任何字段（如 `applicationId`、`spRedirectUrl`）而不被检测到。

#### Scenario: spCode 解密后包含完整原始请求

- **WHEN** Filter 拦截 `GET /oauth/authorize?client_id=demo_app&redirect_uri=https://sp.example.com/callback&response_type=code&state=xyz123` 后生成 `spCode`，测试代码用服务端密钥解密
- **THEN** 解密后的 JSON MUST 包含：`applicationId=="demo_app_purchase_id"`、`enterpriseId` 非空、`httpMethod=="GET"`、`spRedirectUrl` 等于原始完整 URL、`parameters` 列表 MUST 恰好包含 `{client_id,demo_app}`、`{redirect_uri,https://sp.example.com/callback}`、`{response_type,code}`、`{state,xyz123}` 四项、`postParameters==[]`、`uuid` 非空

#### Scenario: spCode 为 URL-Safe Base64 无填充

- **WHEN** 检查 Filter 302 `Location` 头中的 `sp_code` 参数值
- **THEN** 该值 MUST 仅包含 `[A-Za-z0-9_-]` 字符（URL-Safe Base64 字母表），MUST NOT 包含 `+`、`/`、`=` 等需要再次编码的字符；MUST 能被服务端直接解码而无需 URL decode 之外的预处理

#### Scenario: 篡改 spCode 被检测到

- **WHEN** 攻击者拿到合法 `spCode` 后，翻转其中若干比特位（或修改 Base64 中任意一个字符），把篡改后的值作为 `sp_code` 参数请求登录页，前端再用该值调 `POST /api/open/v2.0/public/login/init_login_state` body=`{spCode:"篡改值"}`
- **THEN** 服务端解密 MUST 失败（AEAD 完整性校验不通过），MUST 按"严格拒绝"策略处理（见下条要求）；MUST NOT 接受篡改后的 `applicationId` 或 `spRedirectUrl`

---

### Requirement: 企业不匹配或解密失败的回退策略

当 `POST /api/open/v2.0/public/login/init_login_state` 收到的 `spCode` 出现以下任一异常时，系统 SHALL 按**显式声明的单一策略**处理，MUST NOT 同时保留"严格拒绝"与"安全回退"两种语义（对齐 §6.4 对 EO 源码缺口的修正要求）：

异常情形（两类 MUST 严格区分，MUST NOT 混为一谈）：
- 请求 body 中**显式包含** `spCode` 键但值为空串（`{"spCode":""}`）或 null
- `spCode` 解密失败（密钥不匹配、Base64 非法、AEAD 完整性校验失败）
- 解密后的 `enterpriseId` 与当前请求上下文的企业不一致
- 解密后的 JSON 缺少必填字段（`applicationId`、`spRedirectUrl`、`httpMethod`）

**Demo 选择的策略**：严格拒绝。上述任一情形系统 MUST 返回 400、`success=false`、`code=INVALID_SP_CODE`（对齐 §7.12 中"若 login-demo 选择严格模式，可新增 `InvalidSPCode`"），MUST NOT 创建任何 LoginState，MUST NOT 回退到普通用户门户。

请求 body **不含** `spCode` 键 MUST NOT 触发本条策略：该情形属普通门户流程，MUST 返回 200、`success=true` 并成功创建普通门户 LoginState，MUST NOT 返回 `INVALID_SP_CODE`（见"spCode 不参与状态推进，仅用于恢复原始请求"要求）。

> 说明：EO 当前源码在上述异常时回退到普通用户门户（`iap_user_portal`），该行为掩盖了 SP 发起方的真实意图并可能导致用户登录后落到错误应用。Demo MUST 做对，MUST NOT 复制该缺口。若未来产品策略要求"安全回退"，MUST 通过配置项显式切换，且 MUST 在切换时记录 WARN 日志。

#### Scenario: 显式传空串 spCode 被严格拒绝

- **WHEN** 客户端调用 `POST /api/open/v2.0/public/login/init_login_state`，body **显式包含** `spCode` 键且值为空串（body=`{spCode:""}`）或 null
- **THEN** 响应 MUST 为 400、`success=false`、`code=INVALID_SP_CODE`；服务端 MUST NOT 创建任何 LoginState；MUST NOT 返回 `data.loginStateId`

#### Scenario: 解密失败被严格拒绝

- **WHEN** 客户端调用 `POST /api/open/v2.0/public/login/init_login_state`，body 含一个用错误密钥加密的 `spCode`（或随机字符串）
- **THEN** 响应 MUST 为 400、`success=false`、`code=INVALID_SP_CODE`；MUST NOT 创建 LoginState；MUST NOT 回退到用户门户

#### Scenario: 企业不匹配被严格拒绝

- **WHEN** 客户端用一个合法但 `enterpriseId=="ent_other"` 的 `spCode`（来自其他租户）调用 `POST /api/open/v2.0/public/login/init_login_state`，当前请求上下文企业为 `ent_demo`
- **THEN** 响应 MUST 为 400、`success=false`、`code=INVALID_SP_CODE`；MUST NOT 创建 LoginState；MUST NOT 把 `ent_other` 的应用信息写入任何服务端状态

#### Scenario: 缺失必填字段被严格拒绝

- **WHEN** 客户端用一个解密后 JSON 缺少 `applicationId` 字段的 `spCode` 调用 `POST /api/open/v2.0/public/login/init_login_state`
- **THEN** 响应 MUST 为 400、`success=false`、`code=INVALID_SP_CODE`；MUST NOT 创建 LoginState

#### Scenario: 合法 spCode 成功初始化并恢复原始请求

- **WHEN** 客户端用 Filter 生成的合法 `spCode` 调用 `POST /api/open/v2.0/public/login/init_login_state`
- **THEN** 响应 MUST 为 200、`success=true`，`data.loginStateId` 非空且以 `SE` 前缀开头，`data.currentSteps.stage=="WAIT_STEP1_AUTHN"`；新建 LoginState 的 `loginRequestCsrd` MUST 完整还原 `spCode` 中的 `action`、`method`、`parameters`、`postParameters`、`applicationId`

---

### Requirement: spCode 不参与状态推进，仅用于恢复原始请求

`spCode` 的解析结果 SHALL 仅写入 `LoginState.loginRequestCsrd`（以及 `applicationId`、`applicationUuid`、`applicationName` 等展示字段），MUST NOT 影响 `LoginFlowEngine.next()` 的推进逻辑。具体而言：

- 有无 `spCode` MUST NOT 改变 2FA/改密策略的返回值
- 有无 `spCode` MUST NOT 改变 stage 前置校验规则
- 有无 `spCode` MUST NOT 改变 `begin_first_auth` / `finish_first_auth` 的白名单校验
- 请求 body **不含** `spCode` 键时（普通用户门户场景），LoginState MUST 仍能被成功创建（200），`loginRequestCsrd` MUST 为 null 或指向默认门户地址，状态机 MUST 按相同规则推进，MUST NOT 返回 `INVALID_SP_CODE`

`spCode` MUST NOT 被用作"已登录"凭据；MUST NOT 替代 `idaas_login_session` Cookie；MUST NOT 替代 `loginStateId` 作为流程标识。

#### Scenario: body 不含 spCode 键时 init_login_state 仍成功

- **WHEN** 客户端调用 `POST /api/open/v2.0/public/login/init_login_state`，body=`{}`（**不含** `spCode` 键），且不携带 `idaas_login_session` Cookie
- **THEN** 响应 MUST 为 200、`success=true`，`data.loginStateId` 非空且以 `SE` 前缀开头，`data.currentSteps.stage=="WAIT_STEP1_AUTHN"`；LoginState 的 `loginRequestCsrd` MUST 为 null 或默认门户 CSRD；MUST NOT 返回 400，MUST NOT 返回 `code=INVALID_SP_CODE`

#### Scenario: 有无 spCode 不影响 finish_first_auth 校验

- **WHEN** 两个 LoginState `SEwith_sp`（含 spCode）与 `SEno_sp`（不含 spCode）均处于 `WAIT_STEP1_AUTHN`，分别用各自合法的 `traceId` 调用 `POST /api/open/v2.0/public/login/finish_first_auth`
- **THEN** 两个请求 MUST 按完全相同的规则校验（stage、trace 存在、authSuccess、归属、白名单）；MUST NOT 因"有 spCode"而放宽或加严任何校验；两个 LoginState MUST 均推进到 `LOGIN_COMPLETE`

#### Scenario: spCode 不能替代会话 Cookie

- **WHEN** 客户端携带一个合法 `spCode`（来自 Filter 拦截）但**不携带** `idaas_login_session` Cookie，直接访问受保护资源 `GET /oidc/userinfo`
- **THEN** 响应 MUST 为 401（或 302 跳登录页），MUST NOT 返回用户信息；`spCode` MUST NOT 被当作已登录凭据接受

#### Scenario: spCode 不能替代 loginStateId

- **WHEN** 客户端调用 `GET /api/open/v2.0/public/login/query_steps?spCode={合法spCode}`（不传 `loginStateId`）
- **THEN** 响应 MUST 为 400、`success=false`、`code=LOGIN_STATE_INVALID`；MUST NOT 用 `spCode` 反查或创建 LoginState 后返回其 stage

---

### Requirement: 登录后 CSRD 必须严格还原原始请求

当 LoginState 推进到 `LOGIN_COMPLETE` 且客户端调用 `POST /api/open/v2.0/public/login/fetch_result` 时，系统 SHALL 基于 `LoginState.loginRequestCsrd`（由 `spCode` 恢复而来）生成最终 CSRD，并 MUST 满足以下严格还原要求（对齐 §15.6 对 EO 兼容 CSRD 校验的升级）：

- `crossSiteRedirectDirective.action` MUST 与 `loginRequestCsrd.action` **规范化后精确相等**（规范化包括：小写 scheme 与 host、去除默认端口、按字典序排序 query 参数、去除末尾多余 `/`），MUST NOT 使用 `contains` 或前缀匹配
- `crossSiteRedirectDirective.method` MUST 与 `loginRequestCsrd.method` 完全相等（`GET` 或 `POST`）
- `crossSiteRedirectDirective.parameters` MUST 与 `loginRequestCsrd.parameters` **双向相等**：原始请求的每一项 MUST 出现在 CSRD 中，CSRD 的每一项 MUST 出现在原始请求中（允许 CSRD 额外注入 `code`、`state` 等协议要求字段，但 MUST NOT 丢失任何原始字段）
- `crossSiteRedirectDirective.postParameters` MUST 与 `loginRequestCsrd.postParameters` 双向相等（GET 请求时两者均为空数组）
- `crossSiteRedirectDirective.postContentType` MUST 与原始请求的 `Content-Type` 一致（POST 场景）

对 OAuth2 授权码场景，`fetch_result` MUST 在 CSRD 的 `parameters` 中注入 `code`（`CO` 前缀 + 43 字符的一次性授权码）与 `state`（原样透传 `spCode` 中记录的 `state` 值），MUST NOT 修改或丢失原始 `state`。

`fetch_result` 成功之后 MUST DELETE 该 LoginState（见 `login-state-machine` 规格）。

> EO 另有兼容跳转分支（`supportResponseCsrd()==false`，浏览器回跳时由 Filter 严格校验后一次性删除 LoginState），Demo 不实现。

#### Scenario: OAuth2 授权码场景 CSRD 严格还原原始请求

- **WHEN** Filter 拦截 `GET /oauth/authorize?client_id=demo_app&redirect_uri=https://sp.example.com/callback&response_type=code&state=xyz123`，用户完成登录后客户端调用 `POST /api/open/v2.0/public/login/fetch_result`
- **THEN** 响应 MUST 为 200、`success=true`，`data.crossSiteRedirectDirective.action` MUST 规范化后等于 `https://sp.example.com/callback`（即原始 `redirect_uri`），`method=="GET"`，`parameters` MUST 包含 `{code, CO...}`（`CO` 前缀、非空）、`{state, xyz123}`（与原始 `state` 完全相等）；MUST NOT 丢失原始 `state`；MUST NOT 出现原始请求中不存在的多余参数（除协议要求的 `code` 外）

#### Scenario: action 包含关系不被接受

- **WHEN** 攻击者通过测试钩子把 `LoginState.loginRequestCsrd.action` 改为 `https://sp.example.com/callback/extended`（原 action 的超集），随后调用 `POST /api/open/v2.0/public/login/fetch_result`
- **THEN** 若 Demo 实现为"以 spCode 解密结果为准"，则 `fetch_result` MUST 基于原始 `spCode` 中的 action 生成 CSRD，MUST 拒绝被篡改的 `loginRequestCsrd`；若无法检测篡改，MUST 返回 400、`success=false`；MUST NOT 生成指向 `https://sp.example.com/callback/extended` 的 CSRD

#### Scenario: 原始 state 丢失时拒绝生成 CSRD

- **WHEN** 通过测试钩子把 `LoginState.loginRequestCsrd.parameters` 中的 `state` 项删除，随后调用 `POST /api/open/v2.0/public/login/fetch_result`
- **THEN** 响应 MUST 为 400、`success=false`（或返回的 CSRD 中 `state` 为空但 MUST 记录 WARN 日志），MUST NOT 生成一个"看起来合法但 state 缺失"的 CSRD 让 OAuth2 协议回调无法关联

#### Scenario: POST 原始请求的 postParameters 被还原

- **WHEN** Filter 拦截的原始请求为 `POST`，`postParameters=[{username,demo},{token,abc}]`，用户完成登录后调用 `POST /api/open/v2.0/public/login/fetch_result`
- **THEN** `data.crossSiteRedirectDirective.method=="POST"`，`postParameters` MUST 双向等于 `[{username,demo},{token,abc}]`，`postContentType` MUST 与原始请求一致；MUST NOT 退化为 GET 或丢失任何 POST 字段

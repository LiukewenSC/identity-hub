## 1. 项目骨架与构建

- [ ] 1.1 创建 `pom.xml`：Spring Boot 3 parent、Java 17、依赖 `spring-boot-starter-web`、`spring-boot-starter-jdbc`、`org.xerial:sqlite-jdbc`、`spring-security-crypto`（仅 BCrypt）、`spring-boot-starter-test`
- [ ] 1.2 创建启动类 `LoginDemoApplication`，确认 `mvn spring-boot:run` 可启动
- [ ] 1.3 创建 `application.yml`：SQLite 数据源 URL（含 `journal_mode=WAL&busy_timeout=5000&foreign_keys=true`）、`hikari.maximum-pool-size: 4`、`spring.sql.init.mode: always`、`server.forward-headers-strategy: framework`
- [ ] 1.4 在 `.gitignore` 追加 `data/`，确认 SQLite 库文件与 `-wal`/`-shm` 伴随文件不入库
- [ ] 1.5 启动时打印数据库文件的 `Path.toAbsolutePath()`，避免 IDE 与 `java -jar` 因 CWD 不同连到不同的库

## 2. 数据库 Schema 与种子数据

- [ ] 2.1 编写 `db/schema.sql`：`demo_user`、`login_state`、`auth_trace`、`login_session`、`oauth_code`、`oauth_access_token` 六张表（DDL 见 design.md D3），全部时间列 `INTEGER`、枚举列 `TEXT` + `CHECK`
- [ ] 2.2 为 `login_state`、`auth_trace`、`login_session`、`oauth_code`、`oauth_access_token` 建 `expires_at` 索引；为 `auth_trace.login_state_id`、`login_session.user_id`、`oauth_access_token.user_id` 建索引
- [ ] 2.3 确认 `login_state.bind_session_id` **不建外键**（避免与 `login_session` 循环外键），并加注释说明存在性由业务层校验
- [ ] 2.4 本地用 `BCryptPasswordEncoder` 生成固定账号哈希，编写 `db/data.sql`（`INSERT OR IGNORE`，SQL 中不得出现明文密码）
- [ ] 2.5 启动后验证六张表已建、种子账号存在；删除 `.db` 文件后重启可完整重建

## 3. 标识生成器

- [ ] 3.1 实现 `IdAndToken` 风格生成器：`SE`（loginStateId）、`SS`（sessionId）、`CO`（authorization code）、`AT`（access_token）、`CT`（CSRF token）五种前缀
- [ ] 3.2 生成规则统一为 `前缀 + 43 字符随机串`（对齐 EO：32 位 hex + 11 位随机；注意 EO 的 `RAND_24` 类型只是元数据，`createToken()` 不使用它，故 CT 也是 43 字符），随机源用 `SecureRandom`
- [ ] 3.3 实现 `matches(token)` / `mismatch(token)`，语义为 `非空 && startsWith(prefix)`
- [ ] 3.4 单测：五种前缀各自生成、长度正确、`matches` 对错误前缀返回 false、对 null/空串返回 false

## 4. Repository 层（SQLite + JdbcClient）

- [ ] 4.1 定义 `UserRepository`、`LoginStateRepository`、`AuthTraceRepository`、`LoginSessionRepository`、`OAuthCodeRepository`、`AccessTokenRepository` 六个接口
- [ ] 4.2 实现 `JdbcUserRepository`：按 username 查用户（用于密码校验）
- [ ] 4.3 实现 `JdbcLoginStateRepository`：`save`/`findById`/`updateStage`/`delete`；**所有读取必须先判 `expires_at > now`**，过期视为不存在
- [ ] 4.4 实现 `JdbcAuthTraceRepository`：`save`/`findById`/`markAuthenticated`/`consume`；`consume` 为条件 UPDATE（见 4.5）。**不物理删除**：消费后置 `status='CONSUMED'` 并保留该行（有意偏离 EO 的物理删除，便于测试断言，加注释说明）；如需空间回收另设清理任务，不在消费路径删行
- [ ] 4.5 `consume` 的 SQL 必须是单条条件更新并返回 affected rows：`UPDATE auth_trace SET status='CONSUMED', consumed_at=? WHERE trace_id=? AND status='AUTHENTICATED' AND login_state_id=? AND expires_at>?`
- [ ] 4.6 实现 `JdbcLoginSessionRepository`：`save`/`findById`/`touch`/`delete`；`touch` 滑动续期重算 `expires_at = now + 2h`，且**距上次 `last_seen_at` 不足 60 秒则跳过回写**（对齐 EO 的 1 分钟节流）
- [ ] 4.7 实现 `JdbcOAuthCodeRepository`：`save`/`consume`（条件 UPDATE `WHERE code=? AND status='UNUSED' AND expires_at>?` 返回 affected rows）
- [ ] 4.7b 实现 `JdbcAccessTokenRepository`：`save`/`findByToken`（读取先判 `expires_at > now` 且 `revoked_at IS NULL`）/`revoke`
- [ ] 4.8 所有 `RowMapper` 统一用 `rs.getLong()` 读时间并转 `Instant`；**禁用** `getDate`/`getTimestamp`/`setObject(LocalDateTime)`
- [ ] 4.9 枚举读写统一用 `name()`，读取时对非法值抛领域异常（不用 `ordinal()`）
- [ ] 4.10 集成测试（用临时文件库，**不用** `:memory:`）：各 Repository 的 CRUD、过期判定、条件更新的 affected rows 语义

## 5. 登录状态机

- [ ] 5.1 实现 `LoginStage` 枚举：完整保留 `WAIT_STEP1_AUTHN`、`WAIT_STEP2_AUTHN`、`WAIT_CHANGE_PASSWORD`、`LOGIN_COMPLETE`、`FINISHED` 五个值
- [ ] 5.2 实现 `LoginStage.next(current)`（按 ordinal 单向 +1，`FINISHED` 保持不变，越界返回 `LOGIN_COMPLETE`）、`isComplete`、`isFinal`
- [ ] 5.3 实现 `LoginFlowEngine.next(stage)`：复刻 EO 的循环跳过算法，含入口守卫 `isComplete || isFinal → 原样返回`
- [ ] 5.4 保留 EO 中实际不可达的 `if (isFinal(nextStage)) return nextStage;` 防御分支，并加注释说明其不可达原因
- [ ] 5.5 实现 `needStep2Authn()` 与 `needChangePassword()` 策略接口，Demo 默认实现恒返回"不需要"
- [ ] 5.6 到达 `LOGIN_COMPLETE` 时触发 `initUserLoginSession()`（建会话 + 写 Cookie）；**这是唯一建会话点**
- [ ] 5.7 单测状态机：`next(WAIT_STEP1_AUTHN) == LOGIN_COMPLETE`（默认策略）；`next(LOGIN_COMPLETE)` 与 `next(FINISHED)` 幂等；注入"需要改密"策略后 `next(WAIT_STEP1_AUTHN) == WAIT_CHANGE_PASSWORD`，证明阶段可停靠
- [ ] 5.8 实现 `LoginStateTool`：`buildLoginState`（初始 stage=`WAIT_STEP1_AUTHN`）、`loadLoginState`、`writeLoginState`、`removeLoginState`、`generateSteps`（投影为对外的 `LoginSteps`）
- [ ] 5.9 确认 `generateSteps` **不暴露**内部安全字段（认证源白名单等），只暴露 `stage`、`applicationId`、`bindSessionId` 等展示字段
- [ ] 5.10 实现 `undoStep1Authn`：仅允许 `stage=WAIT_STEP2_AUTHN`，重置为 `WAIT_STEP1_AUTHN` 并清空中间字段

## 6. 认证源插件 SPI

- [ ] 6.1 定义 `AuthenticationPlugin` SPI：`pluginId()`、`displayName()`、`enabled()`、`begin(BeginContext)`、`authenticate(AuthenticateContext)`
- [ ] 6.2 定义宿主侧回调接口 `PasswordValidationService`：`validatePassword(username, password)`（对应 EO 的 `PasswordAuthLoginService`）
- [ ] 6.3 实现 `PluginRegistry`：收集所有 `AuthenticationPlugin` Spring Bean，按 `pluginId` 索引
- [ ] 6.4 实现 `PasswordPlugin`（`pluginId = "system_plugin_password"`）：`authenticate` 回调宿主的 `validatePassword`，成功后**只回填 trace**（置 `AUTHENTICATED` + username），不推进状态机、不写 Cookie
- [ ] 6.5 实现宿主侧 `validatePassword`：按 username 查 `demo_user`、BCrypt 比对；失败返回统一文案（**不区分**"用户不存在"与"密码错误"）
- [ ] 6.6 架构断言测试：`LoginService`/`LoginFlowEngine` 的依赖中不出现 `PasswordPlugin` 具体类型，只依赖 SPI 接口
- [ ] 6.7 可扩展性测试：注册第二个假插件（如 `FakeOtpPlugin`）后，`list_first_authns` → `begin` → `authenticate` → `finish` 全链路无需改动主流程代码即可走通

## 7. loginStateId 提取与多重校验

- [ ] 7.1 实现 `@LoginState` 注解 + `HandlerMethodArgumentResolver`（对应 EO 的 `@IDaaSLoginState`）
- [ ] 7.2 提取规则：GET/非 POST 从 query 读 `loginStateId`；POST 仅当 Content-Type 被 `application/json` 包含时从 JSON body 读
- [ ] 7.3 校验链：非空 → `SE` 前缀 `matches` → 加载 LoginState（含 `expires_at` 判定）→ `stage != FINISHED` 否则拒绝
- [ ] 7.4 **修复 EO 缺口**：`bindSessionId` 非空时，必须要求会话存在**且** `sessionId` 与 `bindSessionId` 完全相等，否则拒绝（EO 仅在成功读到会话时才比较）
- [ ] 7.5 校验通过后把 LoginState 与会话放入请求上下文
- [ ] 7.6 实现会话读取三级顺序：Request Attribute → Cookie → 存储；命中后 `touch`（含 60 秒节流）；任一层失败向下回退，全失败则清 Cookie 返回空
- [ ] 7.7 为 GET/query 与 POST/JSON 两种形态分别编写契约测试（含 POST 表单、POST 只把 loginStateId 放 query 的失败用例）

## 8. 核心登录接口

- [ ] 8.1 实现 `GET /api/open/v2.0/public/portal/user/index`：下发 `idaas_csrf_token` Cookie（`CT` 前缀，HttpOnly=false），**只写一次** Set-Cookie（不复刻 EO 的重复写 bug）
- [ ] 8.2 实现 CSRF 校验：所有登录接口要求 query 带 `__csrf_token` 且与 Cookie 值相等
- [ ] 8.3 实现 `GET /api/public/bff/v1.2/frontend/login_data`：返回固定 `clientId`
- [ ] 8.4 实现 `POST /api/open/v2.0/public/login/init_login_state`：body 可空 `{}`；返回 `{ loginStateId, currentSteps }`；**不得建立会话**
- [ ] 8.5 实现 `GET /api/open/v2.0/public/login/query_steps`：query 带 `loginStateId`；只读投影，调用前后 stage 不变
- [ ] 8.6 实现 `GET /api/open/v2.0/public/login/list_first_authns`：**补上 stage 校验**（要求 `WAIT_STEP1_AUTHN`，EO 缺失）；把返回项的认证源标识写入 `login_state.require_step1_authns`（服务端写入，客户端无法扩大）
- [ ] 8.7 实现 `GET /api/open/v2.0/public/login/begin_first_auth`：校验 stage、插件已注册且启用、在白名单内；创建 `PENDING` trace；返回 `{ locationURL, traceId }`
- [ ] 8.8 实现 `POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password`：body 含 `clientId`、`enterpriseAuthId`、`traceId`、`username`、`password`；委派插件；**不推进状态机**
- [ ] 8.9 实现 `POST /api/open/v2.0/public/login/finish_first_auth`：body 含 `traceId`、`loginStateId`；按 design.md D7 的校验链与事务模板实现
- [ ] 8.10 `finish` 事务内顺序：① 条件 UPDATE 消费 trace（affected!=1 则回查区分错误码并回滚）→ ② 条件 UPDATE 推进 stage（`WHERE stage='WAIT_STEP1_AUTHN'`）→ ③ 若到 `LOGIN_COMPLETE` 则 INSERT session + 回写 `bind_session_id`；**Set-Cookie 在事务提交后**
- [ ] 8.11 实现 `GET /api/bff/v2.0/public/portal/user/logout`：删除会话行 + 清 Cookie；**幂等**（重复调用不报错）
- [ ] 8.12 统一异常处理：所有业务错误返回 `{ success:false, code, message }`，错误码集中定义为常量并对齐 design.md D16 错误码表（`LOGIN_STATE_INVALID`、`INVALID_STAGE`、`LOGIN_TRACE_ID_EXPIRED`、`AUTHENTICATION_FAILED`、`INVALID_SP_CODE`、`INVALID_CSRF_TOKEN` 等）；Demo 不实现账户锁定，故不含 `USER_IS_LOCKED`
- [ ] 8.13 集成测试：完整正路径 init → query_steps → list_first_authns → begin → validate_password → finish，断言最终 `stage=LOGIN_COMPLETE` 且响应带 Set-Cookie
- [ ] 8.14 实现 `POST /api/open/v2.0/public/login/undo_step1_authn`：`loginStateId` 从 JSON body 读；仅允许 `stage=WAIT_STEP2_AUTHN`（Demo 主链路不产生该 stage，端点仍须存在并正确校验）；成功重置为 `WAIT_STEP1_AUTHN` 并清空中间字段

## 9. SP 发起、sp_code 与 CSRD

- [ ] 9.1 实现 `SpCodeCipher`：`SPLoginSessionCode` → JSON → AES/GCM（配置中的固定密钥）→ Base64；及反向解密
- [ ] 9.2 实现 `SPLoginSessionCode` 模型：`uuid`、`spRedirectUrl`、`applicationId`、`enterpriseId`、`httpMethod`、`parameters`、`postParameters`
- [ ] 9.3 实现 `SecuritySSOFilter`：拦截 `/oauth/authorize`；解析原始请求为 CSRD；生成 sp_code；创建 LoginState；302 到 `/frontend/login/?_t=<ts>#/login?loginStateId=SE...&sp_code=...`
- [ ] 9.4 **已有会话时不把 sp_code 附加到前端 URL**（对齐 EO），但 LoginState 仍绑定会话并立即调用 `next()` 推进（SSO 快速路径）
- [ ] 9.5 实现 `init_login_state` 的 sp_code 解析分支：解密 → 校验 `enterpriseId` 一致 → 恢复目标应用与原始 CSRD 写入 `login_state`
- [ ] 9.6 **偏离 EO**：sp_code 解密失败或企业不匹配时返回 `INVALID_SP_CODE` 严格拒绝（EO 是静默回退用户门户），并加注释说明偏离理由
- [ ] 9.7 实现 `POST /api/open/v2.0/public/login/fetch_result`：校验 `stage=LOGIN_COMPLETE`；生成 `CO` 前缀 code 入库（5 分钟过期，绑定 user 与 redirect_uri）；组装 CSRD（`action` 取自原始请求的 `redirect_uri`，`parameters` 含 `code` 与原样回传的 `state`）；**DELETE LoginState**
- [ ] 9.8 确认 `fetch_result` 之后再调 `query_steps` 必然失败（LoginState 已删除），并写成测试
- [ ] 9.9 集成测试：SP 发起 → 拦截 → 登录 → fetch_result → 断言 CSRD 的 action/method/parameters 正确、LoginState 已删除、code 已入库

## 10. OAuth2 授权码闭环

- [ ] 10.1 实现 `POST /oauth/token`：`grant_type=authorization_code` 分支；`client_id`/`client_secret` 支持 query、body、HTTP Basic 三种形态（Basic 优先从 `Authorization` 头解析）
- [ ] 10.2 校验顺序：**先验 client 凭据，再消费 code**；凭据错误返回 401 `invalid_client` 且**不得消费 code**（防止用错误密钥探测/耗尽授权码）
- [ ] 10.3 code 消费用条件 UPDATE（`WHERE code=? AND status='UNUSED' AND expires_at>?`），affected!=1 → 400 `invalid_grant`
- [ ] 10.4 校验 `redirect_uri` 与发起时一致，不一致 → 400 `invalid_grant`
- [ ] 10.5 生成不透明 `access_token`（`AT` 前缀随机串）写入 `oauth_access_token` 表并关联 user，返回 `{ access_token, token_type: "Bearer", expires_in: 3600 }`
- [ ] 10.6 实现 `GET /oidc/userinfo`：从 `Authorization: Bearer` 取 token，校验有效性，返回用户身份 Claims（`sub`、`name`、`preferred_username`）；无 token 或无效 → 401
- [ ] 10.7 不支持的 `grant_type` → 400 `unsupported_grant_type`
- [ ] 10.8 集成测试：正路径换 token + userinfo；负路径覆盖 code 重放、code 过期、client_secret 错误（断言 code 未被消费）、redirect_uri 不匹配、无 token 访问 userinfo

## 11. 前端登录页 SPA

- [ ] 11.1 创建 `frontend-cdn/frontend/login/index.html`：Hash 路由外壳，`<div id="app">`，原生 JS（零构建步骤）
- [ ] 11.2 实现四级优先级恢复 `loginStateId`：URL > sessionStorage > `sp_code` > 调 `init_login_state`
- [ ] 11.3 成功获取后 `sessionStorage.setItem('loginStateId', ...)`，并把 URL 推成 `#/login?loginStateId=SE...&sp_code=...`
- [ ] 11.4 实现「同路径 Callback / 异路径跳转」路由模式：已在目标路径则原地重绘，否则 `history.push`
- [ ] 11.5 实现 stage → 视图映射：`WAIT_STEP1_AUTHN` → 认证源列表 ↔ 密码表单（同一路由内两个子视图，`traceId` 不进 URL）；`LOGIN_COMPLETE` → 调 `fetch_result` 后按 CSRD 跳转
- [ ] 11.6 `init_login_state` 返回的 `currentSteps.stage` **直接用于渲染**，不再多调一次 `query_steps`
- [ ] 11.7 实现 default 分支：未知 stage 显示明确错误并跳 `#/systemError`，**不得白屏**（注：EO 前端对未知 stage 无兜底、静默 no-op，此为 Demo 主动改进，见 proposal 偏离项 9）
- [ ] 11.8 实现 `handleCsrdRedirect`：`method=GET` 用 `new URL(action)` + `searchParams.append`；`method=POST` 动态建 `<form>` + hidden inputs + `submit()`；复刻 EO 的 `if (param.key && param.value)` 静默丢弃空值行为并加注释
- [ ] 11.9 每个请求带 `?__csrf_token=`（从 Cookie 读取）；密码错误时**留在密码子视图**显示错误，不跳走、不调 finish
- [ ] 11.10 手动验证 F5 刷新：在认证源列表、密码表单两个子视图分别刷新，断言能从 URL/sessionStorage 恢复且不产生孤儿状态

## 12. 模拟 SP 应用与 Nginx

- [ ] 12.1 创建 `frontend-cdn/sp/index.html`：一个"使用 IDaaS 登录"按钮，点击后跳 `/oauth/authorize?client_id=...&redirect_uri=/sp/callback&response_type=code&state=<随机>`
- [ ] 12.2 创建 `frontend-cdn/sp/callback.html`：从 URL 取 `code` 与 `state`，**校验 state 与发起时一致**，再调 `/oauth/token` 换 token，然后调 `/oidc/userinfo` 展示"已登录：alice"
- [ ] 12.3 编写 `nginx.conf`：`/frontend/`、`/static/`、`/sp/` 静态直服；`/api/`、`/oauth/`、`/oidc/`、`/enduser/` 代理到 `127.0.0.1:8080`
- [ ] 12.4 本地起 Nginx + Spring Boot，跑通完整闭环：SP 发起 → 登录页 → 认证 → 回跳 → 展示身份 → logout → 再访问受保护资源失败
- [ ] 12.5 验证 Cookie 在 Nginx 同源下正常写入与读取（`SameSite=Lax`、本地 HTTP 下 `Secure` 为 false）

## 13. 核心不变量验收测试

- [ ] 13.1 三对象分离：删除 session 行后 LoginState/trace 仍可独立读取；仅持有中间态 LoginState（未完成登录、无 access_token）访问受保护资源 `/oidc/userinfo` → 401
- [ ] 13.2 trace 与 LoginState 绑定：用 A 的 traceId 配 B 的 loginStateId 调 finish → 拒绝，且 trace 状态不变
- [ ] 13.3 trace 一次性消费：**并发双 finish**（线程 + `CountDownLatch`）恰好一次成功；串行重放 finish 失败且 stage 不变
- [ ] 13.4 trace 未认证：只 begin 不调 validate_password 直接 finish → `AUTHENTICATION_FAILED`，trace 仍 `PENDING`
- [ ] 13.5 trace 过期：把 `expires_at` 改成过去 → `LOGIN_TRACE_ID_EXPIRED`，且 trace **未被消费**
- [ ] 13.6 阶段前置校验矩阵：`list_first_authns`/`begin`/`finish` 在非 `WAIT_STEP1_AUTHN` 调用 → 拒绝；`fetch_result` 在非 `LOGIN_COMPLETE` 调用 → 拒绝
- [ ] 13.7 失败路径不回滚副作用：finish 因 stage 错误失败时，断言 trace 仍为 `AUTHENTICATED`（可重试）、未建 session、未写 Cookie
- [ ] 13.8 登录完成才建会话：`init`/`query_steps`/`list_first_authns`/`begin`/`validate_password` 五个响应**均无** Set-Cookie；仅 `finish` 到 `LOGIN_COMPLETE` 的响应有
- [ ] 13.9 bindSessionId 绑定：LoginState 已绑定但 Cookie 缺失 → 拒绝；Cookie 与 bindSessionId 不一致 → 拒绝
- [ ] 13.10 授权码一次性：并发双 `/oauth/token` 恰好一次成功；重放 code → `invalid_grant`；过期 code → `invalid_grant`
- [ ] 13.11 sp_code 完整性：篡改密文 → `INVALID_SP_CODE`；企业不匹配 → `INVALID_SP_CODE`；显式传空串 `{"spCode":""}` → `INVALID_SP_CODE`；body **不含** spCode 键 → 走默认门户分支（200，不报错）
- [ ] 13.12 logout 后重放旧 Cookie → 401；重复 logout 幂等
- [ ] 13.13 白名单不可被客户端扩大：尝试通过任何入参让 `begin` 接受未列出的认证源 → 拒绝
- [ ] 13.14 LoginState 过期：把 `login_state.expires_at` 改成过去 → `query_steps`/`begin`/`finish` 等流程接口均拒绝并返回 `LOGIN_STATE_INVALID`
- [ ] 13.15 CSRF：登录接口缺 `__csrf_token` 或与 Cookie 不等 → 400 `INVALID_CSRF_TOKEN`（POST 也从 query 读）

## 14. 文档与收尾

- [ ] 14.1 编写 `README.md`：环境要求、启动步骤（Spring Boot + Nginx）、固定账号、完整闭环的手工验证脚本（可参照 EO 的 `check_start_health.py` 形态）
- [ ] 14.2 在 README 中记录 9 项相对 EO 的已知偏离（见 proposal.md「已知偏离项」）及理由
- [ ] 14.3 核对 `docs/登录系统设计方案.md` 第 14 章与最终实现一致，若实现中有新决策则回写文档
- [ ] 14.4 运行 `openspec validate add-minimal-login-flow`（注意：位置参数，不是 `--change`），确认 artifact 校验通过

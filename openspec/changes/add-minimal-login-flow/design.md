## Context

login-demo 当前只有 `docs/登录系统设计方案.md`，无任何可运行代码。本变更要落地一个最小但**契约保真**的登录系统，用来验证 EO 的核心架构：服务端驱动的多步骤状态机 + 认证源插件化 + 三类标识分离 + 一次性凭据消费。

**基准来源（全部经源码或构建产物实证）**

| 证据 | 用途 |
|---|---|
| `IDP4-BFF-Code-AmericanEO/src/main/java/.../v20/login/impl/*Controller.java` | 接口路径、参数位置、DTO 字段 |
| `.../login/business/LoginFlowEngine.java`、`LoginStateTool.java`、`FirstAuth*Loader.java` | 状态机推进、trace 生命周期 |
| `.../web/common/resolver/IDaaSLoginStateResolver.java` | loginStateId 提取与多重校验 |
| `.../web/common/filter/IDPSecuritySSOFilter.java` | SP 拦截、spCode 生成、前端跳转 URL 形态 |
| `APP-META/.../bin/check_start_health.py` | **可执行的完整调用序列**（权威契约参照） |
| `idp4_cdn.tar.gz` 内 `frontend/login/.../console.min.js` | 前端 stage 路由、四级优先级、CSRD 消费 |
| `core-4.24.3-*.jar` 反编译 `IDPApplication`、`CsrdRequest` | CSRD 生成契约 |
| `idp-plugin-jwt-4.0.4.jar` 反编译 `BFFJWTCSRDLoader` | 插件侧 CSRD 实现范式 |
| `idp-commons-1.9.2.jar` 反编译 `IdAndToken` | 标识前缀与生成规则 |
| `auth-plugin-password-*.jar` 的 `PasswordAuthenticateAPIController` | `validate_password` 端点定义（**不在 BFF 主仓库**；主仓库只有宿主 SPI 实现 `PasswordAuthLoginServiceImpl`） |

**约束**

- 技术栈：Spring Boot 3 + Jakarta EE + Java 17 + Maven（环境已确认：Corretto 17.0.18、Maven 3.9.14，无 Gradle）
- 持久化：SQLite（用户指定），替代 EO 的 Redis
- 所有接口路径、参数位置、字段名、枚举值、响应结构对齐 EO；不得自定义更"现代"的风格
- 单租户、单应用、单认证源；业务能力可收窄，**契约形态不可收窄**

## Goals / Non-Goals

**Goals**

1. 跑通端到端闭环：SP 发起 → 拦截生成 spCode → 登录页 → 认证 → 状态机推进 → 建会话 → fetch_result 出 code → SP 换 token → 取身份。
2. 保留完整 `LoginStage` 五阶段与 `next()` 跳过逻辑，证明状态机可扩展（2FA/改密阶段存在但被策略跳过）。
3. 认证方式完全经插件 SPI，主流程不出现任何密码校验代码。
4. 两处一次性消费（trace、authorization code）均具备并发安全的原子语义。
5. 修复 EO 已知缺口而非复制（见 Decisions D14）。
6. 前端可由 Nginx 直服，与后端 API 同源，无需 CORS。

**Non-Goals**

见 proposal.md「明确不做」。补充三条易误解项：

- **不追求** EO 的 DTO 字段全集；只保留驱动流程与断言所需字段。
- **不追求** 性能与容量指标；SQLite 单写者模型在 Demo 负载下足够。
- **不实现** 存储降级（EO 的 Redis 异常回落数据库）——SQLite 本身就是主存，无降级目标。

## Decisions

### D1：持久化用 SQLite，而非内存 Map

**决策**：`org.xerial:sqlite-jdbc` + `spring-boot-starter-jdbc`，6 张表，库文件 `./data/login-demo.db`。

**理由**：`expires_at` 列是「过期 trace 必须失败」「过期 LoginState 必须失败」这两条核心不变量的前提。内存 Map 要表达 TTL 必须自己写时间戳判断，等于在应用层重造 SQLite 已有的能力；且内存方案无法把「消费 trace + 推进 stage + 建会话」三步包进一个事务。

**备选与拒绝理由**

- 内存 `ConcurrentHashMap`（设计文档 §14.1 原方案）：拒绝。无法自然表达 TTL，且三步副作用无事务边界。
- Redis：拒绝。引入外部进程，违背"简单 Demo"。
- H2 文件模式：可行，但用户明确指定 SQLite。

**连接配置要点**

```
url: jdbc:sqlite:./data/login-demo.db?journal_mode=WAL&busy_timeout=5000&foreign_keys=true
hikari.maximum-pool-size: 4        # SQLite 单写者，池大只增加锁等待
spring.sql.init.mode: always       # ★ SQLite 不在 Boot 的 embedded 检测名单内，
                                   #   默认 embedded 时 schema.sql/data.sql 不执行
```

`journal_mode=WAL` 持久化到库文件（设一次永久生效）；`busy_timeout`、`foreign_keys` 是连接级，必须走 URL 参数让每个新连接都设置。

**禁用 `jdbc:sqlite::memory:`**：每个连接各自一个独立内存库，连接池多连接下数据会"凭空消失"。测试并发用例必须用临时文件库。

### D2：数据访问用 JdbcClient，不用 ORM

**决策**：`spring-boot-starter-jdbc` 的 `JdbcClient`，手写 SQL + `RowMapper`。Repository 以接口隔离（`LoginStateRepository` 等），实现类为 `Jdbc*Repository`。

**理由**：本 Demo 的验收核心是**条件 UPDATE 的 affected rows**（一次性消费的裁决点）。`JdbcClient.sql(...).update()` 直接返回行数，就是裁决依据。JPA / MyBatis-Plus / spring-data-jdbc 最终都要绕回原生 SQL 才能表达这个语义，等于白背一层抽象；且 SQLite 在三大 ORM 中都是非一等公民（JPA 需社区方言，有版本断裂风险）。

**备选与拒绝理由**

- JPA + Hibernate：拒绝。`@Version` 乐观锁语义与需求错位，`EnumType.ORDINAL` 默认值是陷阱，SQLite 需社区方言。
- MyBatis-Plus：可行但依赖树明显变大，6 张表约 15 条 SQL 的场景收益为零。
- spring-data-jdbc：可行，但 SQLite 非核心支持矩阵，分页/方言行为随版本有差异。

### D3：表结构与 TTL

6 张表，全部时间列用 `INTEGER`（epoch millis, UTC），业务主键用 `TEXT`，枚举列用 `TEXT` + `CHECK` 存 `name()`。

```
demo_user          user_id PK / username / password_hash(BCrypt) / status / created_at
login_state        login_state_id PK（SE 前缀）/ stage / application_id /
                   require_step1_authns(JSON) / step1_authn_plugin_id / user_id /
                   bind_session_id / login_request_csrd(JSON) / created_at /
                   expires_at = created_at + 1_800_000      （30 分钟，对齐 EO）
auth_trace         trace_id PK / login_state_id / plugin_id / enterprise_auth_id /
                   status(PENDING/AUTHENTICATED/CONSUMED) / username / redirect_uri /
                   created_at / authenticated_at / consumed_at /
                   expires_at = created_at + 3_600_000      （3600 秒，对齐 EO）
login_session      session_id PK（SS 前缀）/ user_id / finish_auth_ids(JSON) /
                   created_at / last_seen_at /
                   expires_at = last_seen_at + 7_200_000    （2 小时滑动，对齐 EO 默认）
oauth_code         code PK（CO 前缀）/ user_id / redirect_uri /
                   status(UNUSED/USED) / created_at / consumed_at /
                   expires_at = created_at + 300_000        （5 分钟，OAuth2 惯例）
oauth_access_token token PK（AT 前缀）/ user_id / code / created_at / revoked_at /
                   expires_at = created_at + 3_600_000      （1 小时，expires_in=3600）
```

**关键设计点**

- `login_state.bind_session_id` **不建外键**：避免与 `login_session` 形成循环外键和插入顺序问题，存在性由业务层校验。
- `auth_trace` 保留 `CONSUMED` 状态列而非物理删除：EO 是删除（导致"已消费"与"过期"都报 `LOGIN_TRACE_ID_EXPIRED`，无法区分）。Demo 保留三态以便测试断言，但**对外错误码仍与 EO 一致**。此项须在实现时加注释说明是有意偏离。
- 不建 EO 的伪状态列：`complete_time`、`finish_time`、`is_relay_session` 在 EO 主链路从未赋值（§15.4 低危项），Demo 不复制。
- `sp_code` **不需要表**：它是自包含密文（见 D8）。

**TTL 的判定方式**：读取时**永远先判 `expires_at`**（这是正确性来源）；清理任务只负责空间回收，不承担正确性。Demo 可不实现清理任务。

### D4：标识前缀与生成规则（对齐 EO `IdAndToken`）

| 标识 | 前缀 | 生成 | 校验 |
|---|---|---|---|
| `loginStateId` | `SE` | `SE` + 43 字符 | `startsWith("SE")` |
| `userLoginSessionId` | `SS` | `SS` + 43 字符 | `startsWith("SS")` |
| authorization code | `CO` | `CO` + 43 字符 | `startsWith("CO")` |
| access_token | `AT` | `AT` + 43 字符 | `startsWith("AT")` |
| CSRF token | `CT` | `CT` + 43 字符 | `startsWith("CT")` |

EO 的 `createToken()` 实现为 `prefix + UUIDGenerator.generate()`，`UUIDGenerator.generate()` = `UUID(ThreadLocalRandom).toString().replaceAll("-","")`（32 位 hex）+ 11 位随机串 = 43 字符——**不是标准 `UUID.randomUUID()`**。注意 EO 的 `IdAndTokenType`（如 CSRF 标注的 `RAND_24`）只是元数据，`createToken()` 并不使用它，所以 CT 实际也是 43 字符而非 24。Demo 用 `SecureRandom` 生成等长随机串即可，但**前缀与 `startsWith` 校验规则必须保留**，因为 resolver 的前缀校验是 EO 的第一道防线。

### D5：状态机保留全部 5 个 stage，用策略跳过

**决策**：`LoginStage` 枚举完整保留 `WAIT_STEP1_AUTHN / WAIT_STEP2_AUTHN / WAIT_CHANGE_PASSWORD / LOGIN_COMPLETE / FINISHED`。`next()` 复刻 EO 的循环跳过算法。Demo 的 `needStep2Authn()` 与 `needChangePassword()` 恒返回 false。

**理由**：若直接删掉两个阶段，就丢失了"状态机可扩展"这一核心演示价值；而保留阶段 + 策略跳过，恰好复刻了 EO 降级模式的行为形态（EO 用 `!isNormal()` 跳过，Demo 用策略跳过）。

**必须注意**：EO 有两种"降级"语义，不可混淆——
- 业务降级（`!IDPHolder.getSystemInfo().isNormal()` → 跳过 2FA/改密）
- 存储降级（Redis 异常 → 回落数据库仓储）

Demo 只模拟前者的**效果**（跳过），且**不实现后者**（SQLite 就是主存）。

**`next()` 的不可达分支**：EO 源码中 `if (isFinal(nextStage)) return nextStage;` 实际不可达，原因是**入口守卫 `isComplete(stage)||isFinal(stage)` 与循环内 `isComplete(nextStage)` 的提前返回共同作用**——`next()` 返回 `FINISHED` 的唯一输入是 `current=LOGIN_COMPLETE`，而 `LOGIN_COMPLETE` 要么被入口守卫挡掉，要么在循环里被 `isComplete(nextStage)` 提前 return，故 `current` 永不变成 `LOGIN_COMPLETE`。Demo 保留该防御分支并加注释说明其不可达原因，不删。

### D6：状态终结语义——LOGIN_COMPLETE 后 DELETE LoginState

**决策**：`fetch_result` 成功生成 CSRD 后 **DELETE** LoginState 行，不写 `FINISHED`。与 EO `LoginStepSSOCompleteHandler` 一致。

**后果（必须在测试中显式断言）**

- `fetch_result` 之后再调 `query_steps` → 必须失败（LoginState 已不存在）。
- `FINISHED` 枚举值保留，但主链路**永不落库**；仅当未来实现改密强制重登时才会用到。
- 前端在收到 `LOGIN_COMPLETE` 后**不得再调 `query_steps`**，只能调 `fetch_result` 然后按 CSRD 跳转。

### D7：trace 三态与原子一次性消费

**决策**：`auth_trace.status` 三态 `PENDING → AUTHENTICATED → CONSUMED`。消费用单条条件 UPDATE 的 affected rows 裁决，**不用"先查后改"**。

```sql
-- finish 事务内第一条语句必须是写（规避 SQLite 读后锁升级死锁）
UPDATE auth_trace
   SET status = 'CONSUMED', consumed_at = :now
 WHERE trace_id = :traceId
   AND status = 'AUTHENTICATED'
   AND login_state_id = :loginStateId
   AND expires_at > :now;
-- affected != 1 → 事务内回查一行区分错误码，然后抛业务异常回滚
```

**错误码映射**（对外与 EO 一致）

| 回查结果 | 错误码 |
|---|---|
| 行不存在 / `status='CONSUMED'` / 已过期 | `LOGIN_TRACE_ID_EXPIRED` |
| `status='PENDING'` | `AUTHENTICATION_FAILED` |
| `login_state_id` 不匹配 | 参数无效错误 |

**事务边界**：消费 trace、推进 stage、建 Session、写 `bind_session_id` 四步在**同一事务**内；`Set-Cookie` 在事务**提交之后**才写，避免回滚后错发 Cookie。

**为什么不用悲观锁**：SQLite 没有 `SELECT ... FOR UPDATE`（写了直接语法报错）。等价物是 `BEGIN IMMEDIATE`（xerial 驱动 URL 参数 `transaction_mode=IMMEDIATE`）。Demo 采用「写语句打头」规则即可规避，无需 IMMEDIATE。

### D8：sp_code 是自包含密文，不入库

**决策**：复刻 EO 的 `SPLoginSessionCodeRepositoryEncrypt` 语义——`JSON → AES 加密 → Base64`，密文本身即 spCode，**服务端不存储**。

```
SPLoginSessionCode {
    uuid           // 加密后被密文覆盖
    spRedirectUrl  // 原始 action
    applicationId  // 应用 purchaseId
    enterpriseId   // 单租户固定值
    httpMethod     // GET / POST
    parameters     // List<KeyAndValue>
    postParameters // List<KeyAndValue>
}
```

**加密取舍**：EO 用租户级密钥，调用链为 `IDPEncryptDecryptKeyUtil.encrypt(json, enterpriseUuid)` → `IDPDigestUtils.aesEncryptInEnterprise(...)`（enterpriseUuid 级密钥）。Demo 用配置文件中的固定密钥 + AES/GCM。**加密本身必须保留**，不能退化成纯 Base64——否则 spCode 失去防篡改语义，"收藏登录页仍能回原应用"的演示就没意义。

**无效 spCode 策略：严格拒绝**

EO 当前行为是回退到用户门户（§6.4、§15.3）。设计文档明确要求"二选一，不要同时保留两种语义"。**Demo 选择严格拒绝**，返回专用错误码 `INVALID_SP_CODE`。

理由：回退会让"篡改 spCode"与"spCode 缺失"表现相同，无法测试；且 Demo 的 SP 是唯一的，回退到门户没有业务意义。

### D9：CSRD 与 OAuth2 授权码闭环

**决策**：`fetch_result` 生成的 CSRD 采用**授权码模式**（方案 A），而非 JWT 插件的 token 直传（方案 B）。

```json
{
  "action": "/sp/callback",
  "method": "GET",
  "parameters": [
    { "key": "code",  "value": "CO<43>" },
    { "key": "state", "value": "<原样回传>" }
  ],
  "postParameters": []
}
```

**理由**：EO 同时支持两种（JWT 插件直传 token、OIDC 插件走 code 交换，均已反编译实证）。选授权码模式是因为它让 Demo 出现**两处一次性消费**（trace + code），呼应 EO 的核心设计味道；且 `/oauth/token` 交换步骤能顺带演示客户端密钥校验。

**端点契约（全部实证自 EO）**

```
GET  /oauth/authorize     ← 被 SecuritySSOFilter 拦截，成为 SP 发起入口
POST /oauth/token         grant_type=authorization_code, code, client_id,
                          client_secret, redirect_uri
                          client_id/secret 支持 query、body、HTTP Basic 三种形态
GET  /oidc/userinfo       Authorization: Bearer <access_token>
```

**`invalid_client` 用 401 而非 400**：RFC 6749 允许两者，Demo 选 401 并额外规定**密钥校验失败不得消费 code**（防止用错误密钥探测或耗尽授权码）。实现时必须显式区分「凭据校验」与「code 消费」的先后顺序。

**CSRD 的 POST 形态**：Demo 主链路用 GET，但前端 `handleCsrdRedirect` 必须同时实现 POST 分支（动态建 `<form>` + hidden inputs + `submit()`），因为这是 EO 前端的既有行为，且 SAML 等协议依赖它。

**注意 EO 前端的一个真实行为**：`if (param.key && param.value)` —— value 为空的参数会被静默丢弃。Demo 复刻此行为并加注释，避免后续调试困惑。

### D10：会话与 Cookie

**决策**：单一 Session Cookie，名 `idaas_login_session`，值 `SS<43>`，HttpOnly，Path=/。

**属性取值（对齐 EO 的运行时逻辑，不写死）**

| 属性 | EO 行为 | Demo 取值 |
|---|---|---|
| `HttpOnly` | 恒 true | true |
| `Secure` | `request.isSecure()` | 跟随请求（本地 HTTP 开发即 false） |
| `SameSite` | `IDPHolder.getSameSite()`；BFF 源码内该静态字段默认 null、无 setter 调用，实际值由 core jar/外部配置注入（且仅在 `request.isSecure()` 为真时才写入响应头）——"默认 None"无 BFF 源码直接证据 | **配置项，默认 `Lax`** |
| `Max-Age` | 不设置（浏览器会话 Cookie） | 不设置 |

**为什么 Demo 默认 `Lax` 而非 EO 的 `None`**：浏览器规则要求 `SameSite=None` 必须搭配 `Secure`，否则 Cookie 被直接丢弃。本地 HTTP 开发下若照搬 `None`，登录态永远存不住，`/oidc/userinfo` 恒 401，会误判为代码 bug。因 Nginx 已把前后端收敛为同源，`Lax` 足够。生产对齐时把配置改成 `None` + HTTPS 即可。

**EO 的一个已实证 bug 不复制**：`CookieUtils.buildCSRFCookie` 调用了两次 `processCookie`，导致同一响应输出两个同名 `Set-Cookie`（第一个 HttpOnly=true，第二个 HttpOnly=false）。Demo 只写一次。

**bindSessionId 绑定校验（修复 EO 缺口）**：EO 的 resolver 只在**成功读到会话时**才比较 `userLoginSessionId == bindSessionId`；若 LoginState 已有非空 `bindSessionId` 但 Cookie 缺失/失效，EO **不拒绝**。Demo 必须改为：`bindSessionId` 非空时，要求会话存在**且** ID 完全相等，否则拒绝。

### D11：CSRF 处理

**决策**：复刻 EO 的下发链路，但简化校验强度。

```
GET /api/open/v2.0/public/portal/user/index
    → Set-Cookie: idaas_csrf_token=CT<43>   （HttpOnly=false，供前端读取）
前端每个请求带 ?__csrf_token=CT<43>
```

`__csrf_token` 在 EO 中一律位于 **query**（即使 POST 也是），这是实证行为，Demo 保留。

**校验强度**：Demo 做「存在性 + 与 Cookie 值相等」校验即可，不实现 EO 的全局拦截器体系。因前后端经 Nginx 同源，CSRF 风险本身较低；保留该链路主要是为了**契约保真**（前端每个请求都带这个参数）。

### D12：前端形态与 stage 路由

**决策**：Hash 路由 SPA，由 Nginx 直服 `/frontend/login/`，不进 Java。技术栈自由（原生 JS 即可），但**行为契约对齐 EO**。

**四级优先级恢复 `loginStateId`（实证自 console.min.js）**

```
① URL 里的 loginStateId
② sessionStorage 里的 loginStateId
③ URL 里的 sp_code → 作为 body.spCode 调 init_login_state
④ 直接调 init_login_state（空 body）
```

成功获取后：`sessionStorage.setItem('loginStateId', ...)`，并把 URL 推成 `#/login?loginStateId=SE...&sp_code=...`。

**stage 路由采用「同路径 Callback / 异路径跳转」模式（实证）**

EO 不是简单 `switch(stage)` 后无条件跳转，而是先判断当前是否已在目标路径：

```javascript
if (stage === 'WAIT_STEP1_AUTHN') {
    location.href.includes('/login')
        ? callbacks.WAIT_STEP1_AUTHN_Callback(steps)      // 已在目标页 → 原地重绘
        : history.push('/login?loginStateId=' + id);      // 否则跳转
}
```

这个模式天然解决 F5 刷新：刷新后 URL 已在 `#/login`，直接走 Callback 原地重绘，而不是再跳一次。

**Demo 的 stage → 路由映射表**

| stage | Demo 路由 | 页面职责 | EO 对应路由 |
|---|---|---|---|
| `WAIT_STEP1_AUTHN` | `#/login` | 认证源列表 ↔ 密码表单（同一路由内两个子视图） | `#/login` |
| `WAIT_STEP2_AUTHN` | 不实现，落 default | — | `#/second/auth` |
| `WAIT_CHANGE_PASSWORD` | 不实现，落 default | — | `#/modify-password` |
| `LOGIN_COMPLETE` | 无路由，直接调 `fetch_result` 后按 CSRD 跳转 | — | 同 |
| 未知 / 查询失败 | `#/systemError` | 错误提示 + 重新开始 | `#/systemError`、`#/401`、`#/404` |

**`WAIT_STEP1_AUTHN` 对应两个子视图但只有一个 stage**：因为 `begin_first_auth` 不推进状态机。子视图切换由前端组件内状态管理，`traceId` **不进 URL**（F5 后回到认证源列表重新 begin，旧 trace 靠过期回收）。

**default 分支必须存在（Demo 主动改进，非复刻 EO）**：实测 EO 前端 `tt()` 路由链是 `q?…:G?…:V?…:W&&(…)` 形式，**没有 else/default 兜底**——未知 stage 时 `===W&&…` 短路为 false，静默 no-op（白屏风险）；console.min.js 中不存在 `unknown_login_stage`/`Modal.showError` 字样。Demo **主动新增** default 分支显式报错并跳 `#/systemError`，避免未来后端加回 2FA 时前端静默白屏。此为相对 EO 的改进，已列入 proposal 偏离项。

**`init` 返回的 stage 直接用于渲染**，不得再多调一次 `query_steps`（EO 的 `LoginInitStepResponse extends ResponseWithCurrentSteps`，两者结构相同）。

### D13：Nginx 拓扑

```nginx
server {
    listen 80;
    root /path/to/login-demo/frontend-cdn;

    # 前端静态资源：Nginx 直服，不经过 Java（对齐 EO）
    location ^~ /frontend/  { try_files $uri $uri/ /frontend/login/index.html; }
    location ^~ /static/    { }
    location ^~ /sp/        { try_files $uri $uri/ =404; }

    # 后端：代理到 Spring Boot
    location /api/       { proxy_pass http://127.0.0.1:8080; ... }
    location /oauth/     { proxy_pass http://127.0.0.1:8080; ... }
    location /oidc/      { proxy_pass http://127.0.0.1:8080; ... }
    location /enduser/   { proxy_pass http://127.0.0.1:8080; ... }
}
```

**关键**：`/frontend/**` 静态直服、`/enduser/**` 与 `/oauth/**` 打到 Java 被 Filter 拦截——这个分工与 EO 一致，这样"SP 发起 → 拦截 → 生成 spCode → 跳登录页"才是真走了一遍。

EO 生产用 `proxy_set_header X-Forwarded-Proto`，但仓库内**没有** `server.forward-headers-strategy` 配置，导致 `request.isSecure()` 可能为 false、Cookie 的 Secure/SameSite 根本不下发（已标记为 EO 的运行时风险）。Demo 显式配置 `server.forward-headers-strategy: framework` 以避免同一陷阱。

### D14：修复 EO 已知缺口，而非复制

设计文档 §15.4 列出了 EO 当前源码的缺口。本变更涉及其中 5 项，**全部按"做对"实现**：

| EO 缺口 | Demo 处理 |
|---|---|
| `bindSessionId` 非空但 Cookie 缺失时 resolver 不拒绝 | 拒绝（见 D10） |
| `list_first_authns` 无 stage 校验 | 校验 `stage=WAIT_STEP1_AUTHN` |
| 兼容 CSRD 校验用 `action.contains()`、只查参数子集、不核对 postParameters | Demo 不做兼容分支；主链路 CSRD 由服务端生成，无需回校 |
| 子账户归属校验被注释 | Demo 不实现子账户，不适用 |
| 改密阶段无全局门禁 | Demo 跳过改密阶段，不适用 |

**不修复但须注释说明的偏离**：`auth_trace` 保留 `CONSUMED` 行（EO 是物理删除），见 D3。

### D15：认证源插件 SPI

**决策**：定义精简 SPI，主流程只依赖接口。

```
AuthenticationPlugin（SPI）
    String pluginId();                 // "system_plugin_password"
    String displayName();
    boolean enabled();
    AuthBeginResult begin(BeginContext);        // 创建 trace 前的插件侧准备
    void authenticate(AuthenticateContext);     // 校验凭据并回填 trace
```

**宿主侧回调**（对应 EO 的 `PasswordAuthLoginService`）：插件不直接查用户表，而是回调宿主提供的 `validatePassword`。EO 实际签名为三参 `validatePassword(String username, String password, String sm2Code)` 并返回 `PasswordValidateDto`；Demo 收窄为两参 `validatePassword(username, password)`（无 SM2）。这复刻了 EO「插件收凭据、宿主做校验」的职责边界。

**注册方式**：Spring Bean 扫描（`PluginRegistry` 收集所有 `AuthenticationPlugin` Bean），**不实现** EO 的 JAR 动态加载 / MANIFEST 扫描 / ClassLoader / 静态资源挂载。但 SPI 接口形态保留，未来可替换为 JAR 加载。

**可测试性要求**：注册第二个假插件后，全链路无需改动主流程代码即可走通。这是"认证方式插件化"不变量的验收方式。

### D16：错误码表（统一契约）

登录流程接口用 `BFFDataAPIResult` 风格 `{ success:false, code, message }`；OAuth2/OIDC 协议端点用 RFC 6749 标准错误码。specs 与 tasks 引用以下码，实现时集中定义为常量：

| code | HTTP | 触发场景 |
|---|---|---|
| `LOGIN_STATE_INVALID` | 400 | loginStateId 缺失/前缀不符/过期/已删除/`stage=FINISHED`/`bindSessionId` 与会话不一致 |
| `INVALID_STAGE` | 400 | 接口在错误 stage 调用（如非 `WAIT_STEP1_AUTHN` 调 begin） |
| `LOGIN_TRACE_ID_EXPIRED` | 400 | trace 不存在/已消费/已过期 |
| `AUTHENTICATION_FAILED` | 400 | trace 仍 `PENDING`（插件未认证成功）；或密码错误 |
| `INVALID_SP_CODE` | 400 | sp_code 显式空串/解密失败/企业不匹配/缺必填字段 |
| `INVALID_CSRF_TOKEN` | 400 | `__csrf_token` 缺失或与 Cookie 不等 |
| `APPLICATION_PERMISSION_DENIED` | 400 | 应用访问权限校验失败（对齐 EO；Demo 默认放行） |
| `invalid_client` | 401 | `/oauth/token` 客户端凭据错误（**不消费 code**） |
| `invalid_grant` | 400 | code 无效/已用/过期，或 `redirect_uri` 不匹配 |
| `unsupported_grant_type` | 400 | `grant_type` 非 `authorization_code` |
| `invalid_request` | 400 | 协议端点缺必填参数 |
| （401，无 body code） | 401 | `/oidc/userinfo` 缺失/无效/过期/已撤销 access_token |

**`/oidc/userinfo` 的保护模型**：它由 **Bearer access_token** 保护，**不是**由 `idaas_login_session` Cookie 保护。Demo 中"受保护资源"即指此端点——会话 Cookie 的作用是驱动 SSO 快速路径与 LoginState 绑定校验，而非直接作为资源守卫。specs/login-session-establishment 与 specs/authorization-code-exchange 对 userinfo 的 401 断言据此对齐。

## Risks / Trade-offs

| 风险 | 缓解 |
|---|---|
| **SQLite 单写者，并发写返回 `SQLITE_BUSY`**；busy handler 不解决读后锁升级死锁 | WAL + `busy_timeout=5000` + 连接池 ≤4 + 「写语句打头」规则；写事务保持短小 |
| **本地 HTTP 下 Cookie 存不住**（若照搬 EO 的 `SameSite=None`） | D10：默认 `Lax`，`Secure` 跟随请求；配置项可切换 |
| **`spring.sql.init.mode` 默认 `embedded`，SQLite 不在检测名单 → schema.sql 静默不执行** | 显式设 `mode: always`；启动日志打印实际库文件绝对路径 |
| **相对路径 URL 在 IDE 与 `java -jar` 下 CWD 不同 → 连到不同的库** | 启动时打印 `Path.toAbsolutePath()`；文档固定运行目录；`data/` 加入 `.gitignore` |
| **SQLite 类型亲和性不强制，写错类型静默存储** | DDL 全部显式声明类型 + `CHECK` 约束；枚举存 `name()` 而非 `ordinal()` |
| **时间类型混用导致读回错乱**（xerial 对 `Date` 与 `LocalDateTime` 物理形态不同） | 统一 `INTEGER` epoch millis + `rs.getLong()`；领域层用 `Instant`；禁用 `getDate/getTimestamp` |
| **trace 保留 CONSUMED 行与 EO 删除语义不同**，可能让人误以为行为一致 | D3/D14 显式标注为有意偏离 + 代码注释；对外错误码仍与 EO 一致 |
| **`FINISHED` 永不落库**，未来加改密强制重登时容易踩空 | D6 明确记录；`LoginStage` 枚举保留该值 |
| **前端 default 分支缺失 → 后端加回 2FA 时静默白屏** | D12 要求 default 分支必须存在并可见报错 |
| **OAuth2 授权码闭环超出早期设计文档 §14.4 表述** | 已由 docs §14.4 决策 7 承接、第 14 章同步更新，不再是偏离项 |
| **CSRD 的 `param.value` 为空时被前端静默丢弃**（EO 真实行为） | D9 要求复刻并加注释，避免后续误判为丢参 bug |

## Migration Plan

本变更为**全新项目首次实现**，无既有代码迁移，无回滚需求（删除 `data/login-demo.db` 即重置）。

**实施顺序**（详细任务见 tasks.md）

```
阶段 1  骨架：pom + application.yml + schema.sql + data.sql + 启动类
阶段 2  标识与仓储：IdAndToken 风格生成器 + 6 个 Repository（含 expires_at 判定）
阶段 3  状态机：LoginStage + LoginFlowEngine + LoginStateTool（纯逻辑，可单测）
阶段 4  插件：AuthenticationPlugin SPI + PluginRegistry + PasswordPlugin + 宿主回调
阶段 5  核心接口：init/query_steps/list_first_authns/begin/validate_password/finish
阶段 6  会话：Session 建立 + Cookie + resolver 风格的 loginStateId 提取与多重校验
阶段 7  SP 闭环：SecuritySSOFilter + sp_code 加解密 + fetch_result + CSRD
阶段 8  OAuth2：oauth_code 表 + /oauth/authorize + /oauth/token + /oidc/userinfo
阶段 9  前端：登录页 SPA + 模拟 SP 页面 + Nginx 配置
阶段 10 测试：147 个 Scenario 中挑选核心不变量对应的用例落地
```

**文档同步状态**

`docs/登录系统设计方案.md` 第 14 章**已随本变更同步更新完成**：§14.1 内存 Map → SQLite（含 `spring.sql.init.mode: always`、`forward-headers-strategy`）、§14.2 第三阶段改为 SP 发起 + 授权码闭环必做、§14.3 目录结构补 nginx.conf/frontend-cdn/data、§14.4 OAuth2 授权码闭环与 CSRD 双 method 移入必做、§14.5 不变量扩为 12 条、§14.7 替换为 EO 对齐的 14 端点表。实施收尾仅需按 tasks 14.3 再核对一次实现与文档一致。

## Open Questions

1. **测试是否进 CI**：并发一次性消费用例（双 `finish_first_auth`、双 `/oauth/token`）需线程 + `CountDownLatch`。倾向要求进 CI，因为这是本变更最核心的验收点（对应 tasks 13.3、13.10）。**待用户确认 CI 归属**。

## Resolved Questions（原 Open Questions，已在 tasks/specs 中定案）

1. **`/oidc/userinfo` 响应结构** → 标准 OIDC Claims（`sub`/`name`/`preferred_username`），非 `BFFDataAPIResult` 包装。理由：它是协议端点，EO 在 `ForbiddenBackendFilter` 中将其单列为"需 token 验证的接口"，与 BFF 接口不同族。见 tasks 10.6、specs/authorization-code-exchange。
2. **`access_token` 形态** → 不透明随机串（`AT` 前缀）存 `oauth_access_token` 表 + `/oidc/userinfo` 验证；不用自包含 JWT（免签名密钥与 JWKS）。见 D3、tasks 10.5。
3. **`state` 参数** → 模拟 SP 生成并在回调时校验（CSRF 防护标准动作，成本极低）。见 tasks 12.1/12.2。
4. **前端技术栈** → 原生 HTML/JS，零构建步骤，便于阅读调试。见 tasks 11.1。

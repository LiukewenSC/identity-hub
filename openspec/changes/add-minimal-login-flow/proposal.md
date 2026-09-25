## Why

login-demo 目前只有一份设计文档，没有任何可运行代码。需要一个**可运行、可验证、可调试**的最小实现来证明「服务端驱动多步骤登录状态机 + 认证源插件化」这套架构真的跑得通，而不是停留在纸面。

所有设计决策以 EO（IDP4-BFF-Code-AmericanEO）当前源码为唯一基准，接口路径、参数位置、字段名、stage 枚举值、响应结构一律对齐 EO；仅业务复杂度收窄（单租户、单应用、单认证源）。

## What Changes

- **新增** 完整的 v2.0 登录 API 链路（14 个端点：11 个登录/门户接口 + 3 个 OAuth2/OIDC 协议接口），路径与参数位置完全对齐 EO
- **新增** 服务端登录状态机 `LoginFlowEngine`，保留全部 5 个 `LoginStage` 枚举值；Demo 策略恒跳过 2FA 与改密阶段，但阶段本身不删除，以证明可扩展性
- **新增** 认证源插件 SPI 抽象 + 唯一的内置 `system_plugin_password` 插件实现
- **新增** `loginStateId`（流程）/ `traceId`（单次认证）/ `userLoginSessionId`（会话）三类标识的严格分离与一次性消费语义
- **新增** SQLite 持久化（6 张表：demo_user / login_state / auth_trace / login_session / oauth_code / oauth_access_token），替代 EO 的 Redis 缓存；`expires_at` 列承载 TTL 语义
- **新增** `SecuritySSOFilter`：拦截 SP 发起地址，生成自包含密文 `sp_code`，创建 LoginState 并 302 跳登录页
- **新增** OAuth2 授权码闭环：`/oauth/authorize` 发起、`fetch_result` 生成携带 `code` 的 CSRD、`/oauth/token` 一次性交换、`/oidc/userinfo` 取身份
- **新增** 前端 Hash 路由登录页 SPA（`/frontend/login/`），由 Nginx 直服，四级优先级恢复 `loginStateId`
- **新增** 模拟 SP 应用页面（`/sp/`）演示完整回跳闭环
- **新增** Nginx 配置将前后端收敛为同源

### 明确不做（非目标）

- 二次认证 / 条件访问 / 强制改密 / 忘记密码门户
- 子账户选择与审批 / 账户自动绑定与自动创建 / 用户信息补全
- 动态 JAR 插件加载、ClassLoader、MANIFEST 扫描、插件静态资源挂载
- 多租户、企业隔离、根租户、SM2/KMS 加解密、验证码、账户锁定、弱密码检测
- OAuth2/OIDC/SAML/CAS 全协议矩阵、JWKS、token 撤销与自省、refresh_token
- 审计事件、UEBA 风险分析、Hook 扩展、主权云 AMDP 审批、微应用直登、会话接力
- Redis、MySQL、灾备数据库降级、Quartz 定时清理任务

## Capabilities

### New Capabilities

- `login-state-machine`: `LoginStage` 五阶段枚举、`next()` 循环跳过推进规则、阶段前置校验、回退（undo）、状态终结语义（LOGIN_COMPLETE 后 DELETE LoginState）。
- `authentication-trace-lifecycle`: begin 创建 trace、插件回填认证结果、finish 原子消费 trace 三段式生命周期；trace 与 LoginState 绑定校验、认证源白名单校验、过期与一次性消费语义。
- `login-session-establishment`: 仅 LOGIN_COMPLETE 才建会话、SS Cookie 写入与读取、bindSessionId 绑定校验、2 小时滑动过期、logout 删除会话、受保护资源的会话校验。
- `sp-code-initiation`: `SecuritySSOFilter` 拦截 SP 发起地址、生成自包含 AES 密文 `sp_code`（含原始请求、应用 ID、企业 ID、method、参数）、创建 LoginState 并 302 跳登录页、无效 sp_code 的回退策略。
- `authorization-code-exchange`: `fetch_result` 生成携带 `code`（`CO` 前缀）与 `state` 的 CSRD、`/oauth/token` 授权码模式一次性交换、客户端密钥校验（query/body/Basic 三种形态）、`/oidc/userinfo` 凭 access_token 取用户身份。
- `password-authentication-plugin`: 认证源插件 SPI 抽象、`system_plugin_password` 内置实现、宿主侧凭据校验回调、BCrypt 密码比对、登录失败统一文案、插件不推进状态机。
- `frontend-stage-routing`: 登录页四级优先级恢复 `loginStateId`（URL > sessionStorage > sp_code > 默认）、stage 驱动的「同路径 Callback / 异路径跳转」路由模式、CSRD 消费（GET 拼 query / POST 建表单）、未知 stage 兜底。

### Modified Capabilities

无。`openspec/specs/` 当前为空，本变更全部为新增能力。

## Impact

**新增代码（当前仓库为零代码，全部为新增）**

| 区域 | 内容 |
|---|---|
| 后端 Java | `src/main/java/com/example/login/` 下 controller / service / business / model / plugin / repository / filter / config |
| 数据库 | `src/main/resources/db/schema.sql`（6 张表 DDL）、`data.sql`（固定账号种子） |
| 配置 | `application.yml`（SQLite 数据源、`spring.sql.init.mode=always`）、`nginx.conf` |
| 前端 | `frontend-cdn/frontend/login/`（SPA）、`frontend-cdn/sp/`（模拟 SP 页面） |
| 构建 | `pom.xml`（Spring Boot 3 + Java 17 + sqlite-jdbc + spring-security-crypto） |

**新增依赖**：`org.xerial:sqlite-jdbc`、`spring-boot-starter-jdbc`、`spring-boot-starter-web`、`spring-security-crypto`（仅 BCrypt，不引入完整 Spring Security）。

**新增 API 端点**（全部对齐 EO 路径）：

```
GET  /api/open/v2.0/public/portal/user/index                       下发 CSRF Cookie
GET  /api/public/bff/v1.2/frontend/login_data                      返回 clientId
POST /api/open/v2.0/public/login/init_login_state                  创建 LoginState
GET  /api/open/v2.0/public/login/query_steps                       查询 stage
GET  /api/open/v2.0/public/login/list_first_authns                 认证源列表 + 写白名单
GET  /api/open/v2.0/public/login/begin_first_auth                  创建 trace
POST /api/bff/v2.0/public/authenticate/{enterpriseAuthId}/validate_password  插件认证端点
POST /api/open/v2.0/public/login/finish_first_auth                 消费 trace + 推进状态机
POST /api/open/v2.0/public/login/undo_step1_authn                  回退一次认证（换账号）
POST /api/open/v2.0/public/login/fetch_result                      生成 CSRD + 删 LoginState
GET  /oauth/authorize                                              SP 发起（被 Filter 拦截）
POST /oauth/token                                                  授权码交换
GET  /oidc/userinfo                                                凭 token 取身份
GET  /api/bff/v2.0/public/portal/user/logout                       退出（EO 实证为 GET）
```

**与既有文档的关系**：本变更实现 `docs/登录系统设计方案.md` 第十四章「Demo 最小实施范围」。该文档第 14 章已随本变更同步更新（SQLite 持久化、EO 对齐接口表、OAuth2 授权码闭环纳入必做范围）。文档 §15.4 记录的 EO 当前源码缺口，本变更**不复制**，而是按其"login-demo 处理"列的要求实现正确行为（详见 design.md D14）。

**已知偏离项（相对 EO，须显式声明）**

1. **持久化用 SQLite 替代 Redis**：`expires_at` 列承载 TTL 语义，是「过期 trace / 过期 LoginState 必须失败」这两条不变量的前提；SQLite 的事务能力同时让「消费 trace + 推进 stage + 建会话」三步可原子化。
2. **`auth_trace` 保留 `CONSUMED` 状态行，而 EO 是物理删除**：便于测试断言区分「已消费」与「过期」。对外错误码仍与 EO 一致（两者都返回 `LOGIN_TRACE_ID_EXPIRED`）。
3. **无效 `sp_code` 严格拒绝，而 EO 是静默回退用户门户**：回退会让"篡改"与"缺失"表现相同、无法测试；且 Demo 的 SP 唯一，回退无业务意义。新增错误码 `INVALID_SP_CODE`。
4. **Session Cookie 默认 `SameSite=Lax`，而 EO 默认 `None`**：浏览器要求 `None` 必须搭配 `Secure`，本地 HTTP 开发下照搬会导致 Cookie 被丢弃、登录态永远存不住。因 Nginx 已收敛为同源，`Lax` 足够；配置项可切换以对齐生产。
5. **修复 EO 的 `bindSessionId` 校验缺口**：EO 的 resolver 仅在成功读到会话时才比较 ID，LoginState 已绑定但 Cookie 缺失时不拒绝。Demo 改为强制要求会话存在且 ID 完全相等。
6. **`list_first_authns` 补上 stage 校验**：EO 当前缺失，Demo 要求 `stage=WAIT_STEP1_AUTHN`。
7. **显式配置 `server.forward-headers-strategy: framework`**：EO 仓库内经全量检索无此配置，导致 Nginx 反代下 `request.isSecure()` 可能为 false、Cookie 的 Secure/SameSite 不下发。Demo 主动补上以避免同一陷阱。
8. **CSRF Cookie 只写一次 `Set-Cookie`**：EO 的 `CookieUtils.buildCSRFCookie` 因调用两次 `processCookie` 会输出两个同名 `Set-Cookie`（已实证的 bug），Demo 不复刻，只写一次。
9. **前端新增未知 stage 的 default 兜底分支**：EO 前端路由链对未知 stage 无 else/default（静默 no-op，有白屏风险），Demo 主动补显式报错并跳 `#/systemError`。


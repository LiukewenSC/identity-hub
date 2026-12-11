# Design

## Context

现状与约束详见 `proposal.md`。代码层面的关键事实：`sso-server` 是唯一可运行模块（端口 9001），其 `admin/**` 与核心包同进程且核心从不反向引用 `admin` 包；OIDC 授权码全链路（`/application/oidc/authorize`、登录状态机、token/userinfo/JWKS）已存在且只支持机密客户端；登录页列认证源当前不按应用过滤；插件与库模块均经 `@AutoConfiguration` 注册，宿主自身组件靠主类包 `com.cu.sso.server` 扫描。本设计在单进程、不保留双入口、标准换码、不做权限判定四项已确认决策下展开。

## Goals / Non-Goals

**Goals:**

- 管理端与用户端以 OIDC 应用实例身份登录，端内会话定位到登录人（`id_token` 的 `sub` 即工号），取代静态令牌门禁与默认应用直接登录。
- 后台拆为 `admin-web` / `portal-web` / `identity-hub-starter` / `sso-server` 四模块单进程装配，迁移路径保持每一步可编译可测。
- 为后续应用授权与门户跳转预留接缝：认证源列表保留按应用过滤的注入点，门户列表先行、跳转后置。

**Non-Goals:**

- 不做任何权限/角色判定（含管理端菜单过滤），任意已认证用户可进入两端。
- 不做门户跳转单点登录（用户端应用列表本期只展示），SAML IdP 发起入口已由现行规格定义、不在本变更实现门户侧跳转。
- 不做应用与认证源绑定、不支持 public client/PKCE、不做单点登出（OIDC RP-initiated logout 后置）。
- 不改动认证源：现有认证源种子与认证插件原样保留，内部登录联调直接使用现有密码认证源（种子 `20001`），不依赖 OIDC/SAML 认证源环境。

## Decisions

### D1: 模块图与依赖方向

```
identity-hub-starter（唯一可运行: 启动类 + 完整 application.yml + 打包插件）
    |---> admin-web  ----+
    +---> portal-web ----+--> sso-server（IdP 核心库, 无启动类）
                                   |---> user-directory / permission-system / notification
                                   +---> 各应用/认证/通知插件（@AutoConfiguration）
```

- 依赖方向单向：`*-web` 依赖 `sso-server` 复用其仓储与宿主服务，`sso-server` 不得反向依赖任一 `*-web`；已验证核心代码无对 `admin` 包的引用，搬迁无循环风险。
- 命名定为 `admin-web` / `portal-web` 而非 `*-bff`：两模块持有端点实现本身（非转发代理）、RP 会话与静态资源托管，`web` 层命名覆盖三项职责且成对对称。
- 包名不变以最小化搬迁面：管理端继续使用 `com.cu.sso.server.admin.*`，门户新包 `com.cu.sso.server.portal.*`；starter 启动类置于 `com.cu.sso.server` 包（类名 `IdentityHubStarterApp`），其默认组件扫描覆盖核心与两个 web 模块。禁止放宽扫描到 `com.cu.sso` 根包（历史上会误扫插件实现包）。
- `sso-server` 删除 `@SpringBootApplication` 启动类与 spring-boot 打包插件，降为普通 jar；`application.yml` 只在 starter 主资源出现一份。`sso-server` 各测试需要全上下文时，在自身 `src/test` 提供测试启动类与 `src/test/resources/application.yml`，不回流主代码。

备选的"三进程独立部署"已否决（决策 B 单进程）；"保留双入口"已否决（测试配置性价比不足以支撑双入口维护）。

### D2: 模块归属划分

| 模块 | 归属内容 |
| --- | --- |
| `sso-server`（保留） | `login/`、`authentication/` 编排、`application/`（授权入口、注册表、实例仓储）、`cache/`、`web/`（统一响应、异常、CSRF/缓存过滤器）、`error/`、`config/`（删 `adminToken`）、通知设置仓储、内部应用登录客户端共享实现（D3）、登录页静态资源 |
| `admin-web`（迁入） | 原 `admin/**` 全部控制器/服务/DTO/schema 与其测试；静态资源目录改为本模块 `static/frontend/admin`；删除 `AdminTokenFilter`，新增管理会话过滤器与 `/api/admin/v1/auth/*` 端点 |
| `portal-web`（新增） | `portal` 包：会话过滤器、`/api/portal/v1/auth/*`、`/api/portal/v1/applications`；静态资源 `static/frontend/portal` |
| `identity-hub-starter`（新增） | 启动类、完整 `application.yml`（含回环 issuer 配置）、spring-boot 打包插件、装配冒烟测试 |

前端构建目录相应调整：`vite.admin.config.js` 输出指向 `admin-web` 资源；新增 `vite.portal.config.js`（base `/frontend/portal/`、dev 端口 5175）输出指向 `portal-web` 资源；登录页构建不变。

### D3: 内部应用登录客户端（共享实现、两端薄封装）

换码与验签逻辑两端完全一致，实现放在 `sso-server` 的共享包（`internalclient`），`admin-web` 与 `portal-web` 只提供各自端点、会话 Cookie 与过滤器路径的薄封装。共享实现包含：按系统应用实例读取客户端配置、以基本认证回环调用 token 端点、经 discovery/JWKS 验签 `id_token` 并校验 `iss`/`aud`/`exp`/`nonce`、按端名读写会话缓存。拒绝在两端各写一份实现（校验逻辑漂移风险大于抽象成本）；拒绝直调 token 服务 Bean 的捷径（绕过客户端认证与端点语义，见已确认决策 2）。

回环地址配置为 `identity-hub.internal-app.issuer-base-url`（环境变量 `IDENTITY_HUB_ISSUER_BASE_URL`，默认 `http://localhost:9001`）；dev 环境下前端在 Vite 端口发起授权、回调仍回落到 9001 静态资源或 Vite 代理，登记的 `redirectUris` 同时包含相对路径与 Vite dev 绝对地址两种取值（见 D5）。

### D4: 授权发起、回调与会话

发起由端前端 SPA 驱动（沿用现有演示 SP 的成熟模式）：前端生成 `state`/`nonce` 存入 `sessionStorage`、把当前页面存为登录前页面，整页跳转 `/application/oidc/authorize`，不在后端增加跳转端点。回调路由为各端 hash 路由 `#/oidc/callback`：前端校验 `state` 后把 `code`/`state`/`nonce`/`redirect_uri` POST 到本端 exchange 端点。exchange 端点尚无登录会话，以授权码+`state` 本身抗 CSRF，在 `CsrfFilter` 中按路径豁免（与 token 端点同等待遇）；验码成功后后端写端内会话 Cookie 并返回用户信息，前端清除回调参数、恢复登录前页面（无保存值则进默认落地页）。

会话设计：两端各一个独立 Cookie（`ih_admin_session` / `ih_portal_session`，HttpOnly、`Path=/`、浏览器会话级，与 IdP 的 `idaas_login_session` 并存不冲突）；会话值存入统一缓存（键按端隔离，TTL 复用 `login-demo.session-ttl-seconds`），载荷含数字用户 ID、`sub`（工号）与展示名。两端会话过滤器 Order 在 CSRF 之前，拦截本端 `/api/**`（exchange 与 me 除外），无会话抛 `ADMIN_SESSION_REQUIRED`（401，经既有过滤器异常桥统一 `ApiResult`）。登出撤销本端会话并调用宿主 `LoginService.logout` 终止 IdP 会话、清除其 Cookie，前端登出后回到根首页且不再自动重新发起登录；OIDC 插件层面的 RP-initiated logout（`end_session_endpoint`）仍未实现，内部应用借宿主登出能力完成本地单点登出。

### D5: 系统应用种子与保护

删除现有演示应用种子全部五条（10001–10005：demo-app、demo-app-b、identity-hub-oidc-demo、identity-hub-oauth2-demo、identity-hub-saml-demo），系统应用种子重新占用 10001/10002（保留区段与 `seed_state` 新键 `internal-applications-v1`），应用实例种子此后仅此两条：

| 实例 | applicationPluginInstanceId / client_id | 种子 id | redirectUris |
| --- | --- | --- | --- |
| 管理端 | `identity-hub-admin` | 10001 | `/frontend/admin/#/oidc/callback`、`http://localhost:5174/frontend/admin/#/oidc/callback` |
| 用户端 | `identity-hub-portal` | 10002 | `/frontend/portal/#/oidc/callback`、`http://localhost:5175/frontend/portal/#/oidc/callback` |

存量开发库须重建（drop 后由 `schema.sql`/`data.sql` 重建）新种子才生效：`data.sql` 保持幂等 `INSERT IGNORE` + `seed_state` 守卫，不写 DELETE 清理语句（启动即删会误删管理员自建应用且违反"种子删除不复活"规则）；旧库中 10001 已被演示行占用时新种子会被静默跳过，任务 7.2 冒烟含种子存在性检查。依赖演示种子的测试（`ApplicationSeedTest`、仓储/注册表测试、应用插件集成测试）改为自建夹具行，不再依赖种子。

两实例均为 `oidc` 插件、`scopes=[openid, profile, email]`，`clientSecret` 为本地联调值（种子注释注明生产轮换、不得复制他处）。系统实例标识集合定义为核心常量，供 `admin-web` 的停用/删除保护、门户列表排除与登录客户端解析共用，避免字符串散落。保护点放在应用实例管理服务层（管理面唯一写入口）：命中系统实例集合的启用/禁用与删除请求一律拒绝。

### D6: 认证源全量放行的接缝

登录页的认证源列表保持现状（全部已启用且支持第一步认证），唯一改动是 `listFirstAuthns` 的过滤条件抽为以登录态应用实例 ID 为入参的纯函数：本期实现恒放行全部，函数签名即后续绑定的接入点。禁止在本变更内引入绑定表或配置项。

### D7: 默认应用与演示页清理

- 删除 `application_plugin_instance.is_default` 的模型字段、生成列与仓储 `findDefault`、管理端设默认接口与前端调用、`LoginDataController` 默认应用信息、登录前端无上下文建态分支与演示 SP 路由（`SpHome`/`SpCallback`）、静态 `sp/` 演示页。`schema.sql`/`data.sql` 删除该列与全部 `is_default` 写入（列有 `DEFAULT 0`，存量数据库多余列由代码不再引用自然失效，生成列唯一索引随列保留亦无害）。
- 无授权上下文打开登录页：前端展示不可直接登录提示；后端 `initLoginState(spCode)` 的无 `spCode` 分支删除，改为明确失败。
- 演示应用实例种子（10001–10005）全部删除（编号回收见 D5）：协议集成测试改自建应用夹具完成闭环；OIDC/SAML 真实 SP 联调规格改为"管理员已创建匹配实例"为前提（delta 已同步），外部 sample 的登录闭环不依赖种子存在。

### D8: CSRF 豁免调整

`CsrfFilter` 对 `/api/admin/**` 的豁免随令牌退役而删除；管理端与门户的写请求改走既有双提交模式（前端从 CSRF Cookie 读取并以 `__csrf_token` 参数提交，与登录页同一实现）。exchange 端点按 D4 豁免。管理端前端的 axios 客户端统一加拦截补参数，避免逐接口改造。

## Risks / Trade-offs

- [任意已认证者可进管理端、重置他人密码] → 本期明确接受（已确认决策），紧随其后的应用授权变更收口准入；期间管理操作至少留痕到登录人（会话主体）便于追溯。
- [回环调用在测试与 dev 环境的地址不正确] → issuer 回环地址走配置项；集成测试以固定测试端口运行 starter 后走真实 HTTP。
- [hash 路由的 redirect_uri 含 `#`，个别服务器/代理对 Location 头中的片段处理不一致] → CSRD 已按登记值原样回跳且片段由浏览器保留，前端回调路由解析片段内 query；种子中登记相对值为主、dev 绝对值为辅并在联调验证。
- [删列只改 schema.sql，存量库保留列与生成列] → 接受：列有默认值且代码不再引用，无行为差异；文档注明存量列可后续人工清理。
- [测试配置复制到各模块 src/test 后与主配置漂移] → 测试配置只保留运行最小集（数据源由 test-support 注入），主配置单源在 starter。
- [87 个测试随模块搬迁的上下文发现失败] → admin 测试以切片测试为主直接随迁；需要全上下文的在目标模块补测试启动类，迁移后全量 verify 收口。
- [存量库 10001/10002 已被演示行占用，新种子被 INSERT IGNORE 静默跳过] → 开发库重建后种子生效，任务 7.2 冒烟断言两系统实例存在；`data.sql` 不做破坏性清理。

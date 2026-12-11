# Proposal

## Why

当前前端虽已有登录页与管理端两套构建，但管理端靠共享静态令牌（`X-Admin-Token`）进入、无操作人身份，且不存在用户端门户；登录页还能通过"默认应用"无上下文直接登录。管理端与用户端应成为两个有明确身份的内部系统应用，经标准 OIDC 流程登录后定位到人，为紧随其后的应用授权改造打好基础。

## What Changes

- **BREAKING** 退役管理端静态令牌门禁：删除 `AdminTokenFilter`、`X-Admin-Token` 请求头、`IDENTITY_HUB_ADMIN_TOKEN` 配置与前端令牌门禁页；管理接口改由管理端 OIDC 登录建立的会话保护，操作者身份即登录用户。**BREAKING**
- 新增两个内部系统应用：管理端与用户端各注册为一个 OIDC 应用实例种子，登录一律走标准授权码流程（authorize -> 登录页选认证源 -> 回跳换码 -> 验 `id_token` -> 建立端内会话 -> 回到登录前页面）。
- 新增用户端门户前端与后端：本期只做登录进入、应用列表展示与个人信息占位页；门户跳转单点登录推迟到 SAML IdP 发起能力完成后另行做。
- **BREAKING** 废弃直接打开登录页与默认应用机制：无授权上下文的登录态创建被拒绝，删除默认应用字段语义、设置默认操作及相关规格条目。**BREAKING**
- 后台拆分为单进程模块装配：`sso-server` 收缩为 IdP 核心库，管理端点迁入新模块 `admin-web`，门户端点迁入新模块 `portal-web`，新增唯一可运行模块 `identity-hub-starter` 装配三者；删除 `sso-server` 的启动类与打包插件，测试配置改放各模块 `src/test`。
- 认证源本期仍对全部内部应用放行：登录页列出全部已启用且支持第一步认证的认证源，仅保留"按应用过滤"的扩展接缝，不做应用与认证源绑定。
- 删除演示页与演示应用数据：登录前端的演示 SP 页面、静态演示 SP 页面和现有演示应用实例种子（10001–10005）全部删除，系统应用种子重新占用 10001/10002，应用实例种子此后仅保留管理端与用户端两个系统应用；依赖演示种子的集成测试改为自建应用夹具。
- 认证源不变：不新增、不修改任何认证源种子，内部登录联调直接使用现有密码认证源。
- 权限判定本期不做：任意已认证用户可进入管理端与用户端；应用授权紧随其后另行立项，本变更不预埋授权判定逻辑。

## Capabilities

### New Capabilities

- `internal-application-login`: 内部系统应用（管理端、用户端）经标准 OIDC 授权码流程登录的行为，包括授权发起、登录页认证源放行范围、回调换码与验签、端内会话建立、登录前页面恢复与登出边界。
- `user-portal`: 用户端门户的页面与接口行为，包括登录进入后展示已启用应用列表、当前登录用户展示与个人信息占位页。

### Modified Capabilities

- `admin-console`: 管理令牌门禁改为 OIDC 登录门禁，未登录跳转登录流程，401 由壳层统一触发重新登录，顶栏展示操作人。
- `authentication-source-management`: 管理接口静态令牌保护改为管理端登录会话保护。
- `notification-source-management`: 管理接口静态令牌保护改为管理端登录会话保护。
- `signing-key-management`: 管理接口的管理令牌保护改为管理端登录会话保护。
- `application-plugin-instance-management`: 管理接口静态令牌保护改为管理端登录会话保护；删除设置默认应用能力与默认标记校验。
- `application-plugin-instance`: 删除默认应用与无 SP 直接登录要求，应用解析未命中时不得回退到其他应用。
- `permission-system`: 权限系统管理接口的静态令牌保护改为管理端登录会话保护（本期不做功能级判定）。
- `api-error-handling`: 管理接口过滤器失败场景由令牌缺失/错误改为登录会话缺失/失效，仍走统一 `ApiResult`。
- `database-baseline`: 删除"全局唯一默认应用"唯一性场景；`application_plugin_instance.is_default` 列移除，新增内部系统应用种子。
- `saml-application-plugin`: 授权解析场景中"不得回退到默认应用"的表述改为不得回退到其他应用；真实标准 SP 验证改为以管理员已创建匹配应用实例为前提。
- `oidc-application-plugin`: 真实 SP 登录改为以管理员已创建匹配应用实例为前提，不再依赖演示种子。
- `oauth2-application-plugin`: 兼容端点保留面向外部 SP 脚本；内置静态演示页与演示种子删除后，闭环场景改述为外部静态 SP。

## Impact

- 后端：`sso-server` 删除 `admin/**`（迁往 `admin-web`）、`AdminTokenFilter`、`AppProperties.adminToken` 与默认应用分支；新增 `admin-web`、`portal-web`、`identity-hub-starter` 三个模块；`CsrfFilter` 取消对 `/api/admin/**` 的令牌豁免；登录态创建收紧为必须携带授权上下文。
- 前端：管理端删除令牌门禁与令牌存储，新增 OIDC 回调页与会话检查；登录页删除无上下文创建登录态与演示 SP 路由；新增 `frontend/portal` 用户端，Vite 构建输出改指向各端模块资源。
- 配置与数据：唯一 `application.yml` 归 `identity-hub-starter`；删除现有演示应用种子（10001–10005），新增管理端、用户端两个 OIDC 系统应用种子并重新占用 10001/10002（新 `seed_state` 守卫键）；`data.sql`/`schema.sql` 删除默认应用相关内容。存量开发数据库需重建后新种子生效，`data.sql` 不写删除数据的清理语句。认证源种子与认证插件不在变更范围内。
- 规格：12 份现行能力规格涉及令牌保护、默认应用或演示种子的条目同步改写。

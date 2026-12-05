# Design

## Context

当前工程只有内部 Mock OIDC 页面与免密回调，认证插件 SPI 仅定义授权 URL 构造，没有回调、协议上下文或外部身份绑定。登录主流程已经具备 trace、状态机、会话与示例 SP 闭环，可作为真实 OIDC 的承载骨架。

外部 IdP 为 `kw-idp-simple`，运行于 `http://localhost:9010`，提供标准 Discovery、Authorization Code、PKCE、JWKS 与 RS256 ID Token。当前后端端口为 `9001`，但前端 Vite proxy 仍指向 `8080`。项目使用 Spring Boot 3、Java 17、SQLite 与 JdbcClient，没有 Flyway/Liquibase，也没有完整 Spring Security Filter Chain。

参见 `proposal.md` 了解动机与范围，参见两份 spec 了解行为契约。

## Goals / Non-Goals

**Goals:**

- 用真实 OIDC 替换 Mock，并保留现有密码登录与出站示例 SP 闭环。
- 将 OIDC 与未来 SAML 收敛到同一跳转型插件扩展点。
- 保证 state、nonce、PKCE、ID Token 验签和身份绑定的安全边界。
- 让协议回调与现有 trace、状态机、会话建立职责分离。
- 兼容已有本地 SQLite 数据库，避免手工删库才能升级。

**Non-Goals:**

- 不实现 SAML 登录，只定义扩展接缝。
- 不实现外部用户自动注册、自助绑定或管理后台。
- 不实现 refresh token、单点登出、多租户或多 OIDC 供应商动态管理。
- 不替换本仓库向示例 SP 签发 code/token 的 OAuth2 提供方能力。
- 不引入完整 Spring Security Filter Chain。

## Decisions

### D1: 增加 RedirectAuthenticationPlugin，不修改主流程协议分支

在现有 `AuthenticationPlugin` 下增加 `RedirectAuthenticationPlugin`，约束授权 URL 构造与回调处理；`InlineAuthenticationPlugin` 继续承载密码认证。OIDC 实现该扩展点，未来 SAML 也实现同一扩展点。

主流程只依赖 `AuthenticationPlugin` 与 `AuthTrace`，不判断 OIDC/SAML。HTTP 回调路由由协议适配层暴露，但回调成功后统一回填 trace。

备选：

- 把所有回调方法直接加入 `AuthenticationPlugin`：拒绝，会迫使密码插件承担无关协议方法。
- 引入完整 Spring Security OAuth2 Client Filter：拒绝，其会话式授权上下文与现有 trace 模型重复，且会扩大本次改造面。

### D2: 使用 Nimbus 处理 JOSE，不手写验签

新增 Nimbus JOSE/JWT 依赖，用其解析与验证 ID Token；HTTP 调用使用 Spring `RestClient`。授权 URL 使用标准参数构造，PKCE challenge 使用 S256。

JWKS 按 Discovery 地址动态加载并以 `kid` 缓存；未知 `kid` 触发一次刷新。MUST 校验签名算法、issuer、audience、exp 与 nonce。

备选：

- 手写 RSA 验签：拒绝，安全风险高且无收益。
- 完整 Spring Security OAuth2 Client：可作为未来替代，但当前自定义 trace 流程下集成成本更高。

### D3: OIDC 配置放 application.yml，按 enterpriseAuthId 定位

新增 `login-demo.oidc` 配置块，包含 issuer、client-id、client-secret、redirect-uri、scopes 与 frontend callback 地址。插件通过 `enterpriseAuthId` 选择配置，当前只有一个 OIDC 认证源。

issuer 固定为 `http://localhost:9010`，授权端点和 JWKS 从 `/.well-known/openid-configuration` 发现。client_secret 支持环境变量覆盖，本地演示可保留默认值。

回调 URI 固定为：

`http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback`

scope 使用空格分隔的 `openid profile email`。PKCE 显式发送 `S256`，避免 IdP 默认按 `plain` 处理。

### D4: OIDC 协议上下文独立存储

新增 `oidc_auth_context` 表：

```text
trace_id TEXT PRIMARY KEY
state TEXT NOT NULL UNIQUE
nonce TEXT NOT NULL
code_verifier TEXT NOT NULL
created_at INTEGER NOT NULL
expires_at INTEGER NOT NULL
```

上下文与 `auth_trace` 同生命周期，读取时先判过期。回调通过 state 定位 trace，验证成功后删除或标记上下文，保证重放失败。

不修改通用 `auth_trace` 的协议字段，避免 OIDC 细节污染主模型；未来 SAML 可增加独立上下文结构。

### D5: 外部身份使用显式绑定表

新增 `external_identity` 表：

```text
id TEXT PRIMARY KEY
auth_id TEXT NOT NULL
issuer TEXT NOT NULL
sub TEXT NOT NULL
user_uuid TEXT NOT NULL
created_at INTEGER NOT NULL
UNIQUE(auth_id, issuer, sub)
```

OIDC 回调从 ID Token 取得 `sub`，按 `auth_id + issuer + sub` 查询绑定。`preferred_username`、`name`、`email` 只用于展示或本地信息补齐，不作为认证匹配依据。

预置绑定：`system_plugin_oidc + http://localhost:9010 + admin -> usr_admin_001`。未绑定用户直接拒绝，不自动建号。

### D6: 回调只回填 trace，前端再调用 finish

OIDC 回调控制器完成以下职责：

1. 解析 code、state、error。
2. 通过 state 加载 OIDC 上下文与 trace。
3. 交换授权码并验证 ID Token。
4. 解析外部身份绑定。
5. 条件更新 trace 为 `AUTHENTICATED`，回填 `open_id=sub`、username、displayName、userUuid。
6. 302 到前端通用路由 `/frontend/login/#/auth/callback`，在 fragment 中携带 `loginStateId` 与 `traceId`。

前端在跳转 IdP 前将 state 写入短期 `oidc_state` Cookie，回调时先比对 Cookie 与 state，防止把其他浏览器发起的回调URL转移给当前浏览器造成登录 CSRF；成功后清除该 Cookie。

前端通用回调页调用现有 `finish_first_auth`，随后清理 URL 中的 traceId；若 stage 已为 `LOGIN_COMPLETE`，直接调用 `fetch_result`。traceId 只放在 fragment 中，不进入服务端访问日志，且消费后立即从浏览器历史移除。

LoginPage 在 begin 成功后把 traceId 保存到当前标签页 sessionStorage；AuthCallback 与 PasswordForm 必须校验 URL 中的 loginStateId、traceId 与 sessionStorage 中活动流程一致，拒绝其他浏览器或旧流程转移过来的完成 URL。

服务端另建 `login_state_binding` 表，将登录态与随机 HttpOnly Cookie 的 SHA-256 哈希绑定。`LoginStateResolver` 对所有登录态接口强制校验该绑定，避免前端校验被绕过或 URL 覆盖 sessionStorage 后失去浏览器归属证明。

### D7: 修正 finish 流程的校验顺序与事务边界

当前实现先消费 trace，再查询本地账号，且账号校验失败时无法恢复。新实现必须：

1. 先加载 trace 并校验归属、白名单、认证成功状态与过期时间。
2. 再查询并校验本地账号状态。
3. 在事务中完成：条件消费 trace、以 `WAIT_STEP1_AUTHN` 为前条件的 LoginState CAS 更新、状态机推进、持久化会话。
4. 会话 Cookie 的写入延迟到事务提交后，避免回滚后仍下发 Cookie。

`LoginFlowEngine` 需要返回会话结果或通过事务后回调输出 Cookie，不在事务内直接写响应。

### D8: IdP 客户端通过管理 API 注册

实施时先使用 `idp-simple` 管理员账号登录，再调用现有 `/api/clients` 创建 OIDC 客户端：

- `ssoType=oidc`
- `clientId=login-plugins-demo`
- `sub=username`
- `redirectUris=http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback`
- `grantTypes=authorization_code`
- `scopes=openid profile email`
- `requirePkce=true`

IdP 从数据库读取客户端配置，预计无需重启；若运行时缓存导致配置未生效，再按用户授权重启。无需修改 IdP 源码。

### D9: SQLite 升级采用新表与幂等种子修复

当前 schema 使用 `CREATE TABLE IF NOT EXISTS`，新表可直接加入并自动创建。已有数据库中的 Mock 认证源不会因修改 `INSERT OR IGNORE` 而消失，因此在 `DataInitializer` 中增加幂等修复：

- 仅删除精确匹配的旧 Mock 种子标识：`auth_uuid_mock_oidc`、`mock_oidc`、`system_plugin_mock_oidc`。
- 同时作废旧 Mock 认证轨迹、使用该认证源的登录态与会话，避免升级后 TTL 内仍可消费旧免密结果。
- 插入或保留真实 OIDC 认证源行。
- 插入或保留 admin 外部身份绑定。

不引入 Flyway，避免为了两张新表改变现有初始化体系。

### D10: 前端删除 Mock 并对齐端口

删除 Mock OIDC 页面、路由、API、fallback 与构建产物中的旧 bundle，重新执行前端构建。将 `INLINE_TYPES` 判断改为使用后端实际返回的 `INLINE`，其他类型按 `REDIRECT` 处理。

Vite proxy 统一指向 `http://localhost:9001`。生产式本地验证直接使用后端 9001 提供的静态资源，避免回调跨端口造成来源混乱。

## Risks / Trade-offs

- [IdP 部分错误使用 HTTP 200 + 响应体 code] → 客户端必须同时检查 HTTP 状态与响应体，不假设所有错误都是标准 4xx。
- [JWKS 密钥轮换] → 按 kid 缓存并支持未知 kid 刷新，不硬编码当前公钥。
- [已有 SQLite 数据不会自动迁移] → 新表使用幂等创建，DataInitializer 精确清理旧 Mock 种子。
- [traceId 出现在前端 fragment] → 仅用于一次性 finish，消费后立即清理，不进入服务端日志。
- [事务内写 Cookie 导致回滚后状态不一致] → 延后到事务提交后写 Cookie。
- [本地账号映射错误] → 只认显式外部身份绑定，不按用户名或邮箱自动匹配。
- [引入 Nimbus 增加依赖] → 依赖范围小于完整 Spring Security，且避免手写密码学验证。

## Migration Plan

1. 在 `idp-simple` 注册 OIDC 客户端并记录 client_secret。
2. 增加新表、配置、OIDC 上下文仓储、身份绑定仓储与种子修复。
3. 实现 Redirect SPI、OIDC 插件、回调控制器与前端通用回调页。
4. 修正 finish 事务与 Cookie 写入时机，移除 Mock 资产。
5. 重新构建前端并启动后端 9001。
6. 运行单元/集成测试与手工端到端验证。
7. 更新登录流程文档与运行说明。

回滚策略：恢复变更前代码与配置，停用或删除新建的 IdP 客户端；新增表可保留，不影响旧逻辑。已有本地账号与绑定数据不删除。

## Open Questions

无。

# Proposal

## Why

用户端门户当前只展示应用列表、磁贴不可点击，用户必须自行找到各 SP 的登录入口再发起登录，门户的单点登录价值没有兑现。SAML 的 IdP 发起能力后端已经就绪但门户未接线；OIDC/OAuth2 协议不存在 SAML 式未请求响应，启动方式必须按协议分别设计：由 SP 自己发起（state/nonce/PKCE 归 SP），OP 复用已有 SSO 会话快速签发。

## What Changes

- 门户应用磁贴对可启动的应用提供点击跳转；不支持启动或未配置启动地址的应用保持纯展示、不可点击。
- 新增受门户会话保护的启动端点 `GET /api/portal/v1/applications/{applicationPluginInstanceId}/launch`：点击时重新校验应用已启用、非系统应用、当前用户准入命中，再由所属应用插件给出启动目标并 302 跳转；跳转目标只能来自服务端配置或插件，禁止接受请求参数指定的地址。
- 应用插件 SPI（`application-plugin-core`）新增门户启动能力，默认不支持：SAML 插件返回其原生 IdP 发起入口 `/application/saml/authorize?sp=<SP entityID>`；OIDC/OAuth2 插件返回实例配置中登记的 SP 登录入口地址。
- OIDC/OAuth2 实例配置新增可选字段 `signInUrl`（SP 登录发起地址），写入各自 `schema.json` 供管理面登记；缺失或非法时该应用在门户不可启动，但不得影响 SP 发起授权、token、userinfo 等既有流程。
- 门户应用列表响应新增 `launchable` 布尔标记，前端据此渲染可点击/不可点击磁贴；响应仍不下发实例键、回调地址、启动地址、客户端密钥等协议配置。
- sample 演示的 OIDC/OAuth2 应用实例登记对应的 SP 登录入口，门户改动后重新执行前端构建并提交产物。
- 明确不做：门户代拟 OIDC/OAuth2 授权请求（不由门户生成 state/nonce）；门户跳转携带深层落地页地址（SAML RelayState 深链与 OIDC 落地页定制不在本期）。

## Capabilities

### New Capabilities

- 无。

### Modified Capabilities

- `user-portal`: 列表项由“禁止提供跳转”改为“可启动应用必须提供跳转、不可启动应用保持展示”，并新增门户启动端点的会话、准入复核与防开放重定向要求。
- `application-plugin-spi`: 新增插件门户启动能力契约（默认不支持，目标由插件决定，宿主不解释协议语义）。
- `oidc-application-plugin`: 实例配置支持登记 `signInUrl` 作为门户启动目标；该字段缺失或非法不影响既有授权流程。
- `oauth2-application-plugin`: 实例配置支持登记 `signInUrl` 作为门户启动目标；该字段缺失或非法不影响既有授权流程。

## Impact

- 代码：`plugins/application-plugin-core` 的 `ApplicationPlugin` SPI；`plugins/application-plugin-saml`、`plugins/application-plugin-oidc`、`plugins/application-plugin-oauth2` 的启动实现与后两者配置解析及 `schema.json`；`apps/identity-hub-portal-web` 的列表服务、启动端点与响应 DTO；`frontend/portal` 磁贴交互；`sample/sample-data.sql` 演示实例配置。
- API：新增 `GET /api/portal/v1/applications/{id}/launch`（整页 302）；门户列表响应新增 `launchable` 字段。
- 数据库：无表结构变化（启动地址存于既有插件私有配置 JSON）；无新增依赖、无新配置项由宿主解释。
- 规格关系：`saml-application-plugin` 的 IdP 发起要求已发布，本变更不修改该规格，仅由 SAML 插件实现新增 SPI 方法把既有入口接入门户。

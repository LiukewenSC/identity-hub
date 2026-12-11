# Proposal

## Why

OIDC 插件没有实现标准的退出应用同时退出 IdP：discovery 未发布 `end_session_endpoint`、无登出端点、无登出后回跳地址登记，外部 SP 在本地退出后 IdP 会话仍有效，下一次授权被静默重新登录，退出"退不掉"。SAML 插件同样从未发布 Single Logout，SP 无法通知 IdP 退出。管理端与用户端目前靠同进程直调宿主 `LoginService.logout` 绕过标准流程，外部 RP 无标准入口可用。完整设计讨论见 `docs/退出流程与单点登出设计.md`。

## What Changes

- 新增宿主统一登出入口 `GET/POST /application/{applicationPluginId}/logout`，与登录统一入口同构：宿主只按插件标识分发、组装会话视图、执行会话终止、确认页与写响应，MUST NOT 解释协议字段。
- 应用插件 SPI 新增带默认实现的登出解析方法及中立契约模型（会话视图、解析结论）：插件只做协议校验并返回处置结论（立即终止 / 先确认）与可选的终止后回跳指令（复用 CSRD）；未覆盖该方法的插件（OAuth2）行为不变，仅新增依赖不影响既有插件。
- OIDC：discovery 发布 `end_session_endpoint`；支持 RP-initiated logout——校验 `id_token_hint`（签名/`iss`/`aud`，允许过期）与 `client_id` 一致性，`post_logout_redirect_uri` 必须精确匹配实例登记的 `postLogoutRedirectUris` 才回跳，并回带 `state`；无有效 hint 或会话归属不一致时必须先向用户确认（防登出 CSRF）。
- SAML：metadata 发布 `SingleLogoutService`（HTTP-Redirect 与 HTTP-POST 绑定，指向统一入口）；支持 SP 发起的单点退出——校验 LogoutRequest（双绑定解码、Issuer/Destination/时间窗、SessionIndex 强绑定），宿主终止会话后回 LogoutResponse（Success/PartialLogout）到登记的 SP SLO 地址，未登记时回落 ACS。
- 管理端、用户端改标准实现：换码后把 `id_token` 仅暂存服务端端内会话供登出拼 `id_token_hint`，登出接口返回 OP 登出地址由前端整页跳转，删除两端对宿主 `LoginService` 的直调；登出终止 IdP 会话、不影响另一端会话、不自动重新登录的行为保持不变。
- OIDC 实例配置新增 `postLogoutRedirectUris`、SAML 实例配置新增可选 `sloUrl`（含 schema、管理面展示与种子同步）；本地 3306 数据库在实现阶段同步更新两条系统应用种子。
- Non-goals：OP 主动通知其它 RP/SP 退出（OIDC back/front-channel logout 与 SAML 逐 SP 通知）不做——依赖 OP 网络可达性且需参与者登记表，另行开变更并按 `docs/退出流程与单点登出设计.md` 第 9 章降级原则设计；SAML 签名 LogoutRequest 验签与 Redirect 绑定响应签名亦不在本期。

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- `application-plugin-spi`: 新增统一登出入口与插件登出解析契约（默认方法、会话视图、处置结论），未支持登出的插件行为保持不变。
- `oidc-application-plugin`: discovery 发布 `end_session_endpoint`；新增 RP-initiated logout 的参数校验、登记回跳、确认规则与敏感材料要求；实例配置新增登出回跳登记。
- `saml-application-plugin`: metadata 改为发布 SingleLogoutService；新增 SP 发起单点退出的 LogoutRequest 校验矩阵与 LogoutResponse 状态语义；实例配置新增可选 SLO 地址。
- `internal-application-login`: 登出终止 IdP 会话的实现机制由宿主直调改为标准 RP-initiated 流程（经统一登出入口、`id_token_hint` 与登记回跳），可观察行为保持不变。

## Impact

- 契约模块 `application-plugin-core`：新增登出模型与 SPI 默认方法（无新依赖，plugin-core 保持无 servlet 依赖）。
- 宿主 `identity-hub-sso-impl`：新增统一登出控制器与编排服务、确认页、`CsrfFilter` 对 `/application/*/logout` 的 POST 豁免；复用 `LoginService.logout` 与 `CrossSiteRedirectDirectiveWriter`。
- 插件：OIDC 新增登出校验服务与验签方法、discovery 字段、配置解析与 schema；SAML 新增 LogoutRequest 解析与 LogoutResponse 构造、metadata 的 SLO 发布、配置与 schema；OAuth2 插件零改动。
- 内部应用：`InternalAppSession` 暂存 `id_token`（仅服务端）、两端登出接口返回地址契约与前端跳转逻辑、两端登出测试改写。
- 数据：`relation/sql/data.sql` 两条系统应用种子补 `postLogoutRedirectUris`，本地 3306 MySQL 同步更新（实现阶段执行）；开发库需重建或执行更新语句才生效。
- 文档：`docs/退出流程与单点登出设计.md` 为本变更的设计依据（已落盘），实现时如有偏差需同步修订该文档第 10 章任务状态。

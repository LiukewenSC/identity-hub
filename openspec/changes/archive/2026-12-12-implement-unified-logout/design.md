# Design

## Context

登录授权已有宿主统一入口 `/application/{pluginId}/authorize`：宿主只读参数、按插件解析、管登录态，插件生成回跳指令（CSRD），宿主写响应。登出目前只有两条捷径：管理端/用户端同进程直调宿主 `LoginService.logout` 删除 IdP 会话；登录页旧 `PortalController` 的 legacy GET 登出。OIDC discovery 无 `end_session_endpoint`，SAML metadata 刻意不发布 `SingleLogoutService`，外部 RP/SP 没有标准登出入口。完整现状与规范分析见 `docs/退出流程与单点登出设计.md`（第 3、4、9 章），本设计只记录落地的技术决策。

约束：插件不得引用宿主类型（Enforcer/ArchUnit 强制），plugin-core 不得引入 servlet 依赖；宿主不得解释协议字段；`id_token` TTL 300 秒而 IdP 会话 TTL 7200 秒，hint 必然常过期。

## Goals / Non-Goals

**Goals:**

- OIDC RP-initiated logout 与 SAML SP 发起单点退出经同一宿主统一入口落地，协议校验与回跳生成各归插件代表，终止会话、确认页、写响应归宿主。
- 管理端/用户端改走同一标准链路，删除直调捷径，用户可观察行为与现行规格一致（另一端不受影响、不自动重登录）。

**Non-Goals:**

- OP 主动通知其它 RP/SP（OIDC back/front-channel、SAML 逐 SP LogoutRequest）：需参与者登记表与网络可达性/降级策略，另行开变更。
- SAML 签名 LogoutRequest 验签、Redirect 绑定 LogoutResponse 的 query 签名：需 SP 证书配置，后续增强。
- 访问令牌撤销（RFC 7009）与旧 `PortalController` legacy 登出端点清理。

## Decisions

### D1: 与登录同构的宿主统一登出入口

新增宿主 Controller `/application/{pluginId}/logout`（GET+POST），编排与 `ApplicationAuthorizationService` 同构：读参数表、按插件标识找插件、剥离宿主私有确认标记、组装会话视图、调用插件、执行处置。备选"每插件一个端点 + plugin-core 新增透传 servlet 的宿主回调"被否：core 被迫引入 servlet 依赖，且 SAML 落地时入口再次分裂；"插件直调 LoginService"违反模块边界。

### D2: SPI 用默认方法 + 纯数据契约

`ApplicationPlugin` 新增 `parseLogoutRequest(registry, parameters, sessionView)` 默认方法（抛不支持异常），OAuth2 等不覆盖者零改动，只有 OIDC、SAML 覆盖。契约模型为纯 record/枚举（无 servlet 类型）：

- `LogoutSessionView`：当前会话用户数字 ID（可空）、当前登录会话标识（可空）、issuer（宿主按当前请求推导，与 discovery 同源）、httpMethod、confirmed。插件据此用既有用户目录回调换算本协议主体（OIDC 工号、SAML NameID），宿主视图不绑死协议主体形态。
- `ParsedLogoutRequest`：动作（立即终止/先确认）+ 可空的终止后回跳 CSRD。复用既有 CSRD 与 `CrossSiteRedirectDirectiveWriter`（GET 拼 query、POST 表单天然表达 OIDC 回跳与 SAML LogoutResponse），宿主无新增写响应形态。

应用解析收进插件方法：OIDC 从已验签 hint 的 `aud`（或 `client_id`）认客户端、SAML 从 LogoutRequest 的 Issuer 认 SP；无应用键的合法登出（如无 hint）亦归插件决策。插件返回的动作即第 4 章决策表（见设计文档）的落地形态，宿主确认页提交后以 `confirmed=true` 重走插件解析、不信任首轮结论。

### D3: 终止执行归宿主

处置为终止时由宿主调用现有 `LoginService.logout(request, response)`（删会话行、清会话与 CSRF Cookie、清登录态绑定），其 `LogoutResp` 为旧契约、丢弃不用。确认页与已登出页由宿主最小 HTML 输出；`CsrfFilter` 增加 `/application/` 前缀下以 `/logout` 结尾的 POST 豁免（与 token 端点同理，外部 RP 表单不带本系统 CSRF 参数；GET 天然豁免）。

### D4: OIDC 校验细节

- 给 `OidcSigningKeyManager` 增加验签方法：用已发布公钥集（ACTIVE/NEXT/RETIRED）验 RS256，只验签与 `iss`（视图 issuer）、`aud`，不验 `exp`（规范允许过期 hint 在会话仍在时接受）；失败结论化为"无有效 hint"，不抛原文异常。
- `postLogoutRedirectUris` 只在 OIDC 配置层解析（`OidcApplicationConfigParser` 读 attributes 新字段），不进 OAuth2 共享配置；校验为精确字符串匹配，匹配才生成带 `state` 的 GET CSRD。
- `id_token` 暂不加 `sid`：本期以"Cookie 会话存在 + hint `sub` 与视图用户换算工号一致"近似规范的会话归属判断；将来在 token 服务从授权码的 bindSessionId 写 `sid` 后可精确到会话级，并支撑 back-channel。

### D5: SAML SP 发起范围与签名姿态

- 解析：按请求方法选绑定解码（GET=deflate+base64、POST=普通 base64，均走既有安全 XML 解析），校验版本/ID/时间窗口/NotOnOrAfter/Destination/Issuer；`SamlRequestContext` 增加当前 SLO 地址推导。
- 归属：SessionIndex 与视图当前会话标识一致为强绑定；缺失时以 NameID 确定性复算（复用断言生成的同一 NameID 逻辑）兜底，transient 不可复算则视为不一致。状态码 Success（命中或无会话）/ PartialLogout（不一致确认后）。
- 签名姿态与现行 AuthnRequest 一致：只接受未签名请求，签名形态明确拒绝；响应按请求绑定回送，POST 绑定在 `signResponse` 配置下做 XML 签名（复用响应构造器的签名助手），Redirect 响应本期不做 query 签名——两点互通限制写进规格场景，供后续增强立项时对照。
- 回送目标：新增可选 `sloUrl`，缺失回落 ACS（存量实例零改动），metadata 发布双绑定 SingleLogoutService。

### D6: 内部两端 hint 的服务端暂存

换码验签通过后，`id_token` 原文仅暂存服务端端内会话（载体在实现时二选一：`InternalAppSession` 加内部字段（防误序列化）或登录客户端内独立键暂存），不进 `ExchangeResult`/`*MeResp`、不回前端、不打日志。两端登出在撤销端内会话前先取 hint，构造统一登出入口地址（issuer 基址 + `/application/oidc/logout` + hint + 登记根路径 `/` + 随机 `state`）以 `*LogoutResp{redirectUri}` 返回，前端整页跳转；地址缺失时前端回退现状跳 `/`。会话过滤器与 CSRF 校验不变。

### D7: 流程代码的注释标准

本变更的流程性方法（统一入口编排、终止与确认分流、OIDC/SAML 校验决策、内部两端登出拼地址）除满足类级与方法级 Javadoc 外，方法内部 MUST 用编号步骤中文注释写清流转顺序，并在关键判断处注释说明"为什么"（如 hint 不验过期、未登记地址不跳转、确认后重走校验、SessionIndex 强绑定），与现有 `ApplicationAuthorizationService` 等流程代码的注释风格一致。仅有方法头注释而方法体无流转注释的，视为未完成。

## Risks / Trade-offs

- [登出 CSRF 强制退出] → 有效 hint 验签 + 无 hint/归属不一致必确认 + 回跳地址登记三重防线；Cookie 不显式设 SameSite，不以其兜底。
- [未登记地址钓鱼跳转] → 精确登记匹配，未登记一律不跳转；确认后亦然。
- [hint 进浏览器历史/URL] → 标准机制固有形态；id_token 短 TTL 且无资源访问能力，前端禁止记录该地址，服务端日志只记客户端标识与结论。
- [SAML 未签名请求可被伪造触发] → SessionIndex 强绑定（随机会话标识，攻击者未知）+ 不一致必确认；签名验签列后续增强。
- [要求签名的 SAML SP 不互通] → v1 拒绝签名请求、Redirect 响应不签名，规格场景明示；阻塞真实 SP 联调时优先立项补 SP 证书配置。
- [存量会话无 hint] → 过渡期登出多一次 OP 确认点击，属可接受的一次性成本。
- [种子与本地库漂移] → `data.sql`、`postLogoutRedirectUris` 本地 3306 更新、测试夹具三处同批修改并复查 SELECT；字段在旧代码下被忽略，回滚代码时残留字段无害。

## Migration Plan

1. 先落 plugin-core 契约与宿主统一入口（OAuth2 走默认拒绝），再落 OIDC、SAML 两插件实现，最后切内部两端并更新种子/本地库；每步保持可编译可测。
2. 上线时已登录的内部会话无 hint 暂存，走 OP 确认页兜底，无强制失效。
3. 回滚：还原代码即可；attributes 中新增字段与已更新种子在旧代码下被忽略，SAML metadata 恢复不发布 SLO 后 SP 回到本地登出，回滚不需要改数据。

## Open Questions

- 无阻断性问题。`sloUrl` 缺失回落 ACS、Redirect 响应不签名等边界已在规格中明示为本期行为，后续变更可演进。

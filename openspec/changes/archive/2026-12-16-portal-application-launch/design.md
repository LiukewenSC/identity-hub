# Design

## Context

门户列表只有展示数据（`PortalApplicationResp` 不含实例键与任何协议配置），磁贴无点击行为。SAML 已有 IdP 发起入口 `GET /application/saml/authorize?sp=<entityID>` 并通过 `SamlAuthnRequestParser` 解析（无 AuthnRequest 时以登记 ACS 生成未请求响应）；OIDC/OAuth2 的授权入口要求携带 SP 事务参数的完整授权请求，且宿主通用入口在已有 SSO 会话时有快速路径（准入判定后直接签发）。模块边界要求宿主与门户不得解释协议字段，启动目标的决定必须归插件。本设计只定“怎么启动”，各协议既有登录/签发行为不变。

## Goals / Non-Goals

**Goals:**

- 三类应用在门户磁贴层统一获得“点击直达登录”的体验，每类协议走自己的原生启动方式。
- 启动目标与协议配置不下发到前端；准入在点击时刻复核；坏的启动配置只关闭门户跳转，不拖垮既有 SP 发起流程。

**Non-Goals:**

- 门户代拟 OIDC/OAuth2 授权请求（生成 state/nonce/PKCE 交易）。
- 跳转携带深层落地页（SAML RelayState 深链、OIDC post-login 落地页定制）。
- 修改任一插件既有授权、token、登出语义；新增任何模块级依赖。

## Decisions

### 1. 在 `ApplicationPlugin` SPI 新增门户启动解析（默认不支持）

在 `application-plugin-core` 的 `ApplicationPlugin` 增加形如 `Optional<String> portalLaunchUrl(ApplicationPluginInstanceView application)` 的默认方法，默认返回空。返回非空即代表插件给出的启动目标（绝对地址或同源相对路径）；无法启动（不支持、未配置、配置非法）返回空，不因启动配置问题抛异常、不回显配置。该能力被 SAML/OIDC/OAuth2 三类插件与门户共同使用，满足共享内核“两模块以上共用"的准入。

备选：复用登录完成的 CSRD 类型——否决。CSRD 面向登录完成后的 GET/POST 回跳并携带凭据参数，门户启动只是登录前的导航目标，语义不同。

### 2. SAML 返回原生 IdP 发起地址，OIDC/OAuth2 返回登记的 SP 登录入口

- SAML 插件以实例键（entityID）做 URL 编码，返回相对地址 `/application/saml/authorize?sp=<encoded>`，不新增配置。
- OIDC/OAuth2 插件实例配置新增可选 `signInUrl`（各插件 `schema.json` 声明 `url` 类型字段，管理面通用 schema 表单自动获得展示/编辑入口）。插件只回该登记值原值（做语法校验后），不拼装任何授权参数。

备选 A（门户/服务端代拟授权请求）否决：`state`/`nonce` 是 SP 与 OP 的交易凭证，SP 未存过该交易时严格 SP 会在回跳校验失败；且多个登记 `redirect_uri` 选哪个、scope 取值都要额外定规则。方案 B 中这些问题全部由 SP 自有 registration 配置自洽解决（如 sample SP 为 `http://localhost:8081/oauth2/authorization/<registrationId>`）。

### 3. `signInUrl` 只在启动解析时判定合法性，解析失败不影响既有流程

插件解析启动目标时只读 `signInUrl` 这一字段（不复用完整 `parse()` 对 `clientSecret` 等的整体校验），规则：缺失/空白/非字符串 → 空；非绝对 http/https 地址、无 host、含 userinfo → 空。禁止把 `signInUrl` 校验并入授权/token 的配置解析入口，避免一个仅影响门户跳转的坏值打断 SP 发起登录。

备选：`launchable` 判定依赖完整配置解析——否决，完整解析在密钥缺失等情形抛异常，会使列表渲染被单个坏应用拖垮，也与“启动配置问题只关跳转”的规格相冲突。

### 4. 门户用服务端二次跳转端点，前端只导航不拼装

新增 `GET /api/portal/v1/applications/{applicationPluginInstanceId}/launch`，置于 `PortalSessionFilter` 保护范围（`/api/portal/v1/**`，换码端点除外）。前端磁贴以整页导航（链接/`location`）访问该端点，不用 axios；端点 302 到插件返回目标。

备选：列表响应直接下发 `launchUrl` 让前端跳转——否决。目标下发前端等于把协议配置暴露到浏览器、失去点击时刻的准入复核、且 URL 内状态易过期。列表仅新增布尔 `launchable`（由服务层逐应用调用 SPI 判定、异常收敛为 false）供前端渲染可点击态，目标本身永不下发。

端点的拒绝路径：准入不命中、应用已停用/为系统应用、目标不支持时，按域服务既有错误口径（`APP_NOT_FOUND`/`APP_ACCESS_DENIED` 等归一化错误，不回显配置）拒绝；面向整页导航的拒绝重定向回门户首页并携带归一化错误标记，由门户页提示，不把浏览器停在裸 JSON 上。具体错误标记形式实现时与门户前端约定。无门户会话时过滤器对该路径重定向到门户前端（由前端既有登录流程接管），其余 `/api/portal/v1/**` 保持 401。插件返回的目标由宿主在解析收敛点统一做传输形状校验（拒绝控制字符/反斜杠、非 http(s) 协议、缺少 host、含 userinfo、以 `//` 开头者拒绝并按不支持启动处理，宿主不解释协议语义）；启动解析遇 DB/缓存等基础设施故障同样重定向回门户并携带通用失败标记，完整堆栈只进服务端日志。

目标参数防注入：端点只接受路径中的实例标识，请求 query 中任何目标类参数一律忽略。

### 5. sample 种子补齐 `signInUrl`

`sample/sample-data.sql` 中 OIDC/OAuth2 演示实例按 `sample/spdemo/application.yml` 的 registration（`/oauth2/authorization/identity-hub-oidc`、`/oauth2/authorization/identity-hub-oauth2`）登记 `signInUrl`；种子已存在库的更新按既有 `seed_state` 版本守卫模式升版，不新造机制。SAML 演示实例不加字段（走原生入口）。

## Risks / Trade-offs

- [登记的 `signInUrl` 指向错误地址或已变更] → 磁贴把用户送到错误页面；只能靠管理面 help 文案说明应填 SP 的授权登录发起地址。准入仍在 OP 签发点强制，错填不构成越权。
- [SAML SP 关闭 unsolicited response] → IdP 发起在 ACS 处被 SP 拒绝；这是 SAML 既有能力的前提（sample 与既有联调脚本均接受），门户侧无额外处理，文档/任务中提示接入要求。
- [相对启动地址在分域 dev 环境下的解析] → 门户与授权入口同源于生产部署（starter 单入口）；Vite dev（5175）代理须覆盖启动端点与 `/application/saml/authorize` 路径，作为任务验证项。
- [启动配置语法校验与完整配置校验不一致] → `signInUrl` 合法但其余配置损坏时磁贴可点、跳转后在 OP 授权入口按既有口径归一化拒绝，属可接受的失败前移。
- [`launchable` 逐应用调用插件解析] → 每应用一次轻量 JSON 字段读取与 URL 校验，列表规模下成本可忽略；异常一律收敛 false 并只记异常类。
- [拒绝码区分不存在与无权（APP_NOT_FOUND/APP_ACCESS_DENIED）] → 已登录门户用户可据此探测实例是否已启用；该区分是域服务既有口径且 SSO 授权端点同样区分，单改门户不关闭探测面，实例标识本身非秘密且仅门户会话可达，故风险接受、不统一错误码。

## Migration Plan

无表结构与数据迁移：`signInUrl` 存于既有插件私有配置 JSON，存量应用未登记即不可启动。部署后管理员按需在管理面为 OIDC/OAuth2 应用补填登录入口；回滚仅需回退代码与前端产物，配置 JSON 中多余字段被旧解析器忽略，无残留影响。

## Open Questions

- 无阻塞性问题。拒绝重定向回门户时携带的错误标记形式属实现细节，由实现任务与前端约定，不改变 delta 规格的可观察行为。

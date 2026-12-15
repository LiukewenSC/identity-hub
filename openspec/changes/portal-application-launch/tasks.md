# Tasks

## 1. 应用插件 SPI 启动契约

- [x] 1.1 在 `application-plugin-core` 的 `ApplicationPlugin` 新增门户启动解析默认方法（入参实例视图、返回可选已 URL 编码的目标地址、默认不支持），补齐中文 Javadoc 说明契约（无法启动返回空、不回显配置）；验证：`mvn -pl :application-plugin-core -am test -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 1.2 为默认不支持行为补单元测试（未覆盖的插件实现返回空）；验证：对应测试类通过。

## 2. SAML 插件启动实现

- [x] 2.1 SAML 插件覆盖启动解析：以实例键为 `sp` 参数做 URL 编码，返回相对地址 `/application/saml/authorize?sp=<encoded entityID>`；验证：单元测试覆盖含 `://` 等特殊字符的 entityID。
- [x] 2.2 回归 SAML 既有测试（IdP 发起登录完成、SP 发起流程），确认无行为变化；验证：`mvn -pl :application-plugin-saml -am test` 通过。

## 3. OIDC/OAuth2 的 `signInUrl` 配置与启动解析

- [x] 3.1 OIDC 与 OAuth2 的 `schema.json` 各新增可选 `signInUrl`（`url` 类型、非必填、带 help 说明应填 SP 授权登录发起地址）；验证：管理面能展示/编辑该字段，`mvn -pl :application-plugin-oidc,:application-plugin-oauth2 validate` 通过。
- [x] 3.2 两插件的配置模型与解析器增加 `signInUrl`：启动解析只读该字段，规则为缺失/空白/非字符串/非绝对 http/https/无 host/含 userinfo 时视为不支持；不得并入授权与 token 的完整配置校验；OIDC 与 OAuth2 共用同一字段提取与校验逻辑，不复制实现；验证：单元测试覆盖合法、缺失、相对地址、非 http/https、含 userinfo 五类情形。
- [x] 3.3 回归两插件既有授权、token、userinfo 测试，确认未登记或非法 `signInUrl` 不影响既有流程；验证：`mvn -pl :application-plugin-oidc,:application-plugin-oauth2 -am test` 通过。

## 4. 门户后端启动端点

- [x] 4.1 `PortalApplicationResp` 增加 `launchable` 布尔标记，列表服务逐应用调用 SPI 判定并把插件异常收敛为 false（只记异常类、不回显配置）；验证：服务单测覆盖可启动/不可启动/插件抛异常三种情形且响应不含实例键、回调地址、启动地址与密钥。
- [x] 4.2 新增 `GET /api/portal/v1/applications/{applicationPluginInstanceId}/launch`：经既有启用实例查询与系统应用排除取目标实例，调用 `ApplicationAccessDecisionService.canAccess` 复核当前登录用户准入，命中后按插件返回目标 302；未命中/未启用/系统应用/不支持启动时拒绝且不回显配置，请求参数中的目标类参数一律忽略；验证：控制器与服务测试覆盖准入命中跳转、未准入拒绝、已停用拒绝、系统应用拒绝、未配置拒绝、参数注入被忽略。
- [x] 4.3 处理无会话访问启动端点：`PortalSessionFilter` 对启动路径重定向门户前端进入既有登录流程，其余 `/api/portal/v1/**` 保持 401 不变；验证：过滤器测试覆盖启动路径重定向与非启动路径 401 两类行为。
- [x] 4.4 全模块注释合规自检：新增/修改类型与公共方法的中英文注释、参数与返回值说明齐全；验证：`mvn -pl :identity-hub-portal-web checkstyle:check` 通过。

## 5. 门户前端磁贴交互

- [x] 5.1 `PortalHomePage.vue`：`launchable` 为 true 的磁贴渲染为可点击并整页导航到启动端点（不用 axios 请求目标地址）；为 false 时不可点击并呈弱化/禁用样式；验证：人工检查两类磁贴的渲染与点击行为。
- [x] 5.2 与任务 4.2 约定启动拒绝的错误标记展示：门户首页解析该标记并以页内错误提示呈现，文案不包含应用配置内容；验证：手动触发一次被拒绝的启动并看到提示、未跳转到 SP。
- [x] 5.3 在 `frontend/` 执行 `npm run build`，确认仅门户产物更新且落入 `apps/identity-hub-portal-web/src/main/resources/static/frontend/portal`；验证：构建成功且产物 diff 只含 portal 资源。
- [x] 5.4 核对 Vite dev（5175）代理覆盖启动端点与 `/application/saml/authorize`，缺失则补代理配置；验证：dev 模式点击 SAML/OIDC 磁贴可达后端并完成跳转。

## 6. sample 种子与文档

- [x] 6.1 `sample/sample-data.sql`：OIDC 演示实例登记 `http://localhost:8081/oauth2/authorization/identity-hub-oidc`、OAuth2 演示实例登记 `http://localhost:8081/oauth2/authorization/identity-hub-oauth2`，按既有 `seed_state` 版本守卫模式处理存量库更新；验证：`db-init.sh --include-sample` 后两实例配置含 `signInUrl` 且门户磁贴可点击。
- [x] 6.2 更新插件文档中的门户启动说明（OIDC/OAuth2 配置示例补 `signInUrl` 含义、SAML 文档注明门户经既有 IdP 发起入口启动）；验证：`grep -rn signInUrl docs README.md` 结果与实际配置一致。

## 7. 集成验证

- [x] 7.1 全量构建校验通过；验证：仓库根目录 `mvn -q verify` 退出码为 0（DB/容器测试缺前置环境时按仓库约定单独说明，不以本地跳过冒充通过）。
- [x] 7.2 sample 端到端：启动 Hub 与 sample SP，登录门户后分别点击 OIDC、OAuth2、SAML 三个演示应用磁贴，均能无二次输密进入 SP 且各 SP 的当前用户接口返回 `admin`；未登记 `signInUrl` 的自建应用磁贴不可点击；验证：浏览器操作记录与三个 SP 的当前用户信息响应。

## 8. 代码评审整改（Minor 项）

- [x] 8.1 宿主目标形状校验与注册表复用：`PortalApplicationService.resolveLaunchTarget` 统一校验插件目标形状（拒绝控制字符/反斜杠、非 http(s)、缺少 host、含 userinfo、`//` 开头），列表渲染对展示名与启动判定只查一次注册表；验证：`PortalApplicationLaunchTest` 新增不安全目标拒绝、合法相对路径与空白裁剪用例通过。
- [x] 8.2 启动端点基础设施兜底与错误码编码：`PortalApplicationController` 捕获运行时异常后回门户并携带通用失败标记（堆栈仅服务端日志），错误码拼入重定向前做 URL 编码；验证：`PortalApplicationLaunchTest` 新增基础设施故障回门户用例通过（错误码由 `ErrorDefinition` 格式校验限于字母数字下划线，编码为纵深防御）。
- [x] 8.3 SAML 启动解析 null 防御：`SamlApplicationPlugin.portalLaunchUrl` 对 null 实例返回空（实例键由宿主创建时已 trim，编码保持原值以保证 `sp` 精确往返）；验证：`SamlApplicationPluginTest` 新增 null 用例通过。
- [x] 8.4 门户磁贴键盘可达与失败提示可关闭：可启动磁贴支持 Tab 焦点与 Enter/Space 触发并渲染焦点样式，`LAUNCH_FAILED` 映射通用文案，`launchError` 提示可关闭；验证：`frontend/` 执行 `npm run build` 成功且仅门户产物更新（登录/管理端产物无源码变更，已恢复至原提交版本）。
- [x] 8.5 不修项留痕：错误码枚举信号（M4）、配置字段仅登记不走启动 getter（M6）、过滤器方法无关重定向与样本回填覆盖（Info）经评估接受风险，理由记入 design.md Risks，代码不改；整改后以本地 3307 MySQL 测试实例重跑全量 `mvn -q verify` 退出码 0（1161 个测试，0 失败/错误，42 跳过为无 Docker 时 Redis/Rabbit 契约测试自动跳过）。

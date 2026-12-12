# Design

## Context

登录骨架已预留第二步的全部零件（见 proposal）：`LoginStage.WAIT_STEP2_AUTHN` 阶段、`LoginState` 的 `require2Fa`/`requireStep2Authns`/`step2AuthnSourceId` 字段、`LoginFlowEngine.next()` 中"需要则停留"的分支、`undo_step1_authn` 回退实现、`AuthenticationPlugin.supportSecondAuth()` 默认 `false`。缺的是策略判定、第二步端点、插件声明与前端页面。本设计只接通骨架，不重构状态机。

关键既有事实约束方案形态：

- `LoginFlowEngine` 是每请求构造的无状态对象，构造参数已有 `LoginState`、`LoginSessionStore`、`UserDirectory`；`LoginServiceImpl` 在 `createLoginState` 与 `finishFirstAuth` 两处调用 `engine.next(WAIT_STEP1_AUTHN)`，SSO 复用与密码登录走同一个推进点。
- 统一凭据端点与验证码发送端点经 `AuthenticationCompletionService` 只校验轨迹（存在、PENDING、未过期、插件与实例匹配），不检查登录阶段，因此第二步轨迹可直接复用现有 BFF 端点，宿主不需要新增凭据端点。
- `AuthTraceView` 按既有 spec 故意不暴露身份回填字段；`LocalAccountLookup` 只有按用户名/邮箱/手机号查询，无按 ID 查询；宿主侧 `LocalAccountLookupAdapter` 的视图映射已包含 `phone`/`email`，`UserDirectory.findById` 已存在。
- 插件侧的 `ApplicationPluginInstanceView` 不包含任何宿主策略字段，应用实例的宿主字段（`enabled`、`systemId` 等）只存在于宿主记录中。
- 登录态、登录会话、认证轨迹全部存缓存，新增字段无数据迁移；只有应用实例表需要新增宿主列。

## Goals / Non-Goals

**Goals:**

- 应用实例可声明是否要求第二步认证，登录态创建时快照，判定逻辑收敛在 `LoginFlowEngine.needStep2Authn()`。
- 第二步端到端复用第一步的轨迹/CAS/epoch/白名单机制与既有 BFF 凭据端点，新增表面只有三个登录端点。
- 第二步验证码直发第一步用户绑定的手机号/邮箱，用户不输入地址；宿主以三方等式做最终判定。
- SSO 复用时按"应用要求 + 会话已完成步骤"决定放行或只补第二步（step-up），默认配置（全部实例未要求）下与现状行为逐字节一致。

**Non-Goals:**

- 不实现 `WAIT_CHANGE_PASSWORD` 强制改密阶段（`needChangePassword()` 保持恒 false）。
- 不实现安全等级数值比较、风险判定与 assurance 时间窗；`securityLevel` 现有硬编码值保持不动。
- 不新增 TOTP/WebAuthn 等认证插件，不为密码、OIDC、SAML 插件声明第二步支持。
- 不显示掩码后的目标地址（掩码提示需扩展发码返回值契约，留作后续增强）。
- 不处理应用与认证源的绑定关系（`isSelectableForApplication` 的收窄点保持现状）。

## Decisions

### 决策 1：第二步要求在登录态创建时快照到 LoginState

`createLoginState` 经宿主侧应用实例记录读出 `requireSecondAuth` 并写入 `LoginState` 新增快照字段（如 `requireSecondAuth`）。`LoginFlowEngine` 只读登录态快照，不查应用注册表。

理由：引擎是纯状态机，不应持有应用领域查询；快照让管理员中途改开关只影响新建登录，语义简单且可测试。备选"完成第一步时实时查应用记录"被否决：同一登录内可能被切换，且引擎需要新增依赖。备选"全局配置开关"被否决：不能按应用区分敏感度，与既有设计目标（同用户不同应用不同强度）冲突。

### 决策 2：needStep2Authn 在引擎内扩展为三段判定

```
needStep2Authn():
    if (!loginState.requireSecondAuth) return false
    session = loginState.bindSessionId == null ? null : store.findById(...)
    if (session != null && session.secondAuthnSourceId != null) return false
    return true
```

两个调用点天然共用：SSO 复用时 `userId` 已由会话填好，引擎停在第二步即 step-up；全新登录时无绑定会话，判定只剩快照。引擎构造签名不变（快照在登录态上、会话仓储已注入）。备选"调用方预计算布尔传入"被否决：判定属于状态机职责，散落到两个调用点容易漂移。

### 决策 3：AuthTrace 新增独立 expectedUserId 字段，视图受控投影

- `AuthTrace`（缓存对象）新增 `expectedUserId`（`Long`，可空）。第一步轨迹恒为空；`begin_second_auth` 创建轨迹时写入 `loginState.userId`。
- 不复用结果槽 `userId`：该字段由完成 CAS 写入已证明身份，预填会让 PENDING 轨迹携带未证明身份，后续任何只看该字段的逻辑都会误判。
- `AuthTraceView` 增加同名字段，`PluginParamsConverter.toTraceView` 按轨迹实际值投影。第一步插件看到的视图与现状仅多一个恒空字段。
- 不变量：`finishFirstAuth` 拒绝 `expectedUserId != null` 的轨迹；`finishSecondAuth` 要求其非空且等于登录态用户。两步轨迹借此字段互斥，即使白名单逻辑出现空列表放行也不串步。

备选"身份只存 LoginState、宿主在 finish 时比对结果"被否决：插件无从知道发码对象，第二步必须由用户重新输入地址，与已确认的产品要求冲突。备选"把手机号/邮箱写入轨迹"被否决：渠道语义属于插件，宿主决定填哪个字段即越界，且多一份 PII 副本。

### 决策 4：destination 在发码时刻由插件按预期身份现取

第二步的地址值不经过前端、不经过 HTTP 请求体、不落登录态。时序：`begin_second_auth` 只固化数字身份 → 用户点获取验证码时 `destination` 为空 → 插件在 `sendCode` 第二步分支调用 `LocalAccountLookup.findById(expectedUserId)` 取账号绑定地址、归一化后写入既有验证码挑战并发送 → 校验阶段以挑战里固化的地址为准并断言解出账号 ID 等于预期 ID。

配套契约调整：`VerificationCodeAuthenticationPlugin` 默认适配层在预期身份存在时把 `destination` 改为可选读取（`code` 仍必填）；第一步保持必填。短信/邮箱插件在第一步模式下对空白地址维持现有拒绝语义。

### 决策 5：宿主三方等式是最终信任根，插件校验是第一道

`finishSecondAuth` 依次校验阶段、白名单、轨迹归属与轮次、轨迹成功状态、`trace.expectedUserId == loginState.userId`、`trace.userId == loginState.userId`，再走既有登录态 CAS 推进。插件可以更早失败（码错、身份不一致、未绑定地址），但即使插件返回了错误身份，宿主也会拒绝。未绑定地址新增契约错误码 `DESTINATION_NOT_BOUND`（在 `AuthenticationPluginErrors` 定义，以失败分类抛出），第二步发送禁止走用第一步防枚举的静默成功分支。

### 决策 6：会话用两个命名来源字段表达保证，不解析扁平列表

`LoginSession` 新增 `firstAuthnSourceId`、`secondAuthnSourceId`。新建会话时从登录态写入（第二步未完成则为空）；SSO 复用且本次补完第二步时，由 `initLoginSession` 的复用分支照常刷新同时回写第二步来源。`finishAuthIds` 既有列表语义不变（审计与展示）。备选"从 finishAuthIds 列表反推"被否决：扁平列表分不清哪条是第二步、因素类别与先后关系，复用追加后更不可靠。

### 决策 7：回退清绑定与无候选 fail-closed

`undoStep1Authn` 增加清除 `bindSessionId`：step-up 场景下身份来自旧会话，若不清绑定，用户回退后以另一账号完成第一步会把新身份追加进旧会话（现代码无此校验，属不可达隐患，本变更一并消除）。第二步列表为空时登录停留在第二步阶段，前端提供回退到第一步的按钮；系统不自动放行、不自动降级，第一步发现机制不变。

## Risks / Trade-offs

- [契约 BREAKING 波及测试替身] `AuthTraceView` 增加组件、`LocalAccountLookup` 增加方法会使所有手写构造与实现类编译失败 → 工程处于未发布阶段不保兼容，逐个同步更新（约插件契约测试、短信/邮箱插件测试与宿主集成测试的替身），工作量已知且机械。
- [保证时长等于会话时长] `secondAuthnSourceId` 随会话续期一直有效，敏感应用在长会话末尾只补一次第二步 → MVP 接受（会话默认 2 小时滚动）；后续如需时间窗，在 LoginSession 增加完成时刻字段演进，届时再开变更。
- [发布前旧会话无第二步来源] 已缓存的存量会话新字段为空 → 对要求第二步的应用走 step-up，方向安全，无需迁移或强制登出。
- [快照与管理员改动窗口] 登录态最长 30 分钟，期内改开关不影响进行中的登录 → 已在 spec 中明确为预期语义。
- [step-up 无合格候选死角] 仅有一个短信实例且第一步用了它时第二步列表为空 → fail-closed 加回退路径，不放宽排除规则；运维上要求第二步的应用应至少配置两个不同因素的第二步来源。
- [绑定地址在两步之间被变更] 发码时刻现取最新绑定值，用户改绑后第二步发往新号码 → 视为正确语义（账号记录是单一数据源）；校验以发码时固化的挑战为准，不受校验前改绑影响。

## Migration Plan

单版本发布，无数据迁移：

1. 数据库：`relation/sql/schema.sql` 为 `application_plugin_instance` 增加 `require_second_auth` 列（默认 0），种子实例保持默认关闭；开发与测试环境按基线删库重建。
2. 部署顺序无先后约束；缓存中的登录态/会话/轨迹新字段为 null 时按缺省语义运行（未要求第二步、未完成第二步），滚动发布窗口内旧实例行为与现状一致。
3. 前端产物必须与后端同版本发布：跑登录端与管理端 `npm run build` 并提交生成的静态资源，不单独发布前端。
4. 回滚：全部应用实例默认未开启要求，回滚代码即可恢复现状；新增列保留无害。已完成第二步的存量会话回滚后按第一步会话正常工作。

## Open Questions

无。掩码地址提示、安全等级比较、assurance 时间窗均已明确延期处理，不阻塞本变更。

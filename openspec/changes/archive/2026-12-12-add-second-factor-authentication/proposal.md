# Proposal

## Why

登录状态机早已预留第二步认证骨架：`LoginStage.WAIT_STEP2_AUTHN`、`LoginState` 的 `require2Fa` 等字段、`AuthenticationPlugin.supportSecondAuth()` 以及不可达的 `undo_step1_authn` 回退接口，但 `LoginFlowEngine.needStep2Authn()` 恒返回 `false`、没有任何第二步端点、全部认证插件都声明不支持第二步，导致敏感应用（财务系统等）无法要求二次认证；同时 SSO 会话复用会直接进入 `LOGIN_COMPLETE`，即使应用要求第二步也会被绕过。需要把预留骨架接通为可配置、可用的二次认证能力。

## What Changes

- 新增按应用触发的第二步认证编排：应用实例新增宿主字段 `requireSecondAuth`（默认关闭），登录态创建时快照该要求；`LoginFlowEngine.needStep2Authn()` 改为真实判定（应用要求且当前会话未完成第二步时停留在 `WAIT_STEP2_AUTHN`）。
- 新增第二步端点三件套 `list_second_authns` / `begin_second_auth` / `finish_second_auth`：按 `supportSecondAuth()` 筛选并写入第二步白名单，排除第一步已使用的认证源实例；完成时以登录态 CAS 推进状态机，并校验"登录态用户 == 轨迹预期用户 == 轨迹结果用户"三方等式。
- 第二步轨迹携带预期身份：宿主 `AuthTrace` 新增 `expectedUserId`（仅第二步轨迹非空），经 `AuthTraceView` 受控投影给插件；第一步轨迹恒为空，插件不得把预期身份当作已证明身份。
- **BREAKING** 插件契约变更：`AuthTraceView` 增加 `expectedUserId` 组件，`LocalAccountLookup` 增加按数字 ID 查询，验证码默认适配层在第二步模式下不再要求前端提供 `destination`。
- 短信、邮箱验证码插件声明支持第二步认证：第二步直接发送到第一步用户账号绑定的手机号/邮箱，用户不再输入地址；忽略客户端传入的地址；账号未绑定对应地址时显式失败并提供返回上一步的路径。密码、OIDC、SAML 插件继续声明不支持第二步。
- 登录会话记录第一步与第二步认证源；SSO 会话复用时按"应用要求 + 会话已完成步骤"决定直接放行或只补第二步（step-up）；`undo_step1_authn` 同步清理会话绑定，避免串会话。
- 管理面与前端：应用实例表单增加"要求第二步认证"开关；认证源插件目录展示是否支持第二步；登录页第二步阶段变为真实的认证源列表与验证页面，验证码表单支持"直发绑定地址"模式。
- 非目标：本变更不实现强制改密阶段、不实现安全等级数值比较与风险判定、不新增 TOTP/WebAuthn 等认证插件、不改变第一步认证的任何现有行为与线格式。

## Capabilities

### New Capabilities

- `second-factor-authentication`: 宿主编排层第二步认证行为——按应用要求触发与快照、第二步端点与白名单、与第一步实例的排除、预期身份绑定与完成校验、SSO 复用时的 step-up 判定、会话两步来源记录与回退清理。

### Modified Capabilities

- `authentication-plugin-spi`: 轨迹视图在第二步下受控投影预期身份（修订"插件无法读取上一条认证身份"的范围）；宿主账号回调增加按 ID 查询；验证码默认适配层在预期身份存在时放宽 `destination` 必填，插件据此从账号绑定地址发码与校验。
- `sms-code-authentication-plugin`: 改为声明支持第二步认证；新增第二步绑定手机号直发、忽略客户端地址、未绑定显式失败与页面双模式要求。
- `email-code-authentication-plugin`: 改为声明支持第二步认证；新增第二步绑定邮箱直发、忽略客户端地址、未绑定显式失败与页面双模式要求。
- `authentication-source-management`: 已加载插件目录项增加"是否支持第二步认证"字段。
- `application-plugin-instance-management`: 应用实例宿主字段增加 `requireSecondAuth`，覆盖创建默认值、修改与详情返回。
- `internal-application-login`: 已有 IdP 会话快速回跳增加例外——应用实例要求第二步且会话尚未完成第二步时必须先完成第二步，不再直接回跳；默认关闭时现有场景不变。

## Impact

- 后端模块：`authentication-plugin-core`（契约）、`authentication-plugin-sms-code`、`authentication-plugin-email-code`、`identity-hub-sso-impl`（登录编排、登录态/会话/轨迹缓存对象、认证端点）、`identity-hub-authentication-impl`（账号查找适配）、`identity-hub-application-api/impl` 与 `identity-hub-admin-web`（应用实例新字段与管理 DTO）。
- 数据库：`application_plugin_instance` 新增宿主列 `require_second_auth`（经中央 `relation/sql/schema.sql` 与种子调整，开发阶段删库重建）；登录态、登录会话、认证轨迹均为缓存对象，新增字段无迁移。
- API：新增三个公开登录端点（路径前缀同既有第一步端点）；`AuthTraceView`、账号查找与验证码适配的契约变更影响全部认证插件测试替身，需同步更新。
- 前端：登录端（第二步页面、验证码表单双模式、第二步接口封装）与管理端（应用实例表单开关、插件目录第二步标识）；登录与管理构建产物需跑 `npm run build` 重新生成并入库。

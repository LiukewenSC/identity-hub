# Design

## Context

权限系统基线已落地（主体装载五型、判定服务、应用绑定 `systemId`、管理页）；`separate-admin-portal-apps` 已归档，把管理端/用户端拆为系统应用并明确“本期不做权限判定”。本设计只补准入层：新准入表与判定服务、两签发点拦截、门户过滤、`platform-admin` 种子与不变量、管理端“应用授权”页。已知约束：内核只做登录编排不承载域规则；宿主按 `builtin=1` 解析内置系统（`PermissionSystemService.findBuiltin()` 已存在）；凭据签发有两个调用点（`ApplicationAuthorizationService` 快速路径与 `LoginServiceImpl.fetchResult`）。

## Goals / Non-Goals

**Goals:**

- 普通应用准入按字符串主体表达式判定（用户/部门直连用户目录，角色复用权限域装载），失败关闭。
- 判定前置于两处 `finishAuthorization` 之前，拒绝统一错误且不签发凭据。
- 管理端准入由内置 `platform-admin` 角色决定，种子化并以“至少一名持有者”兜底。
- 门户列表按当前用户过滤（展示层），应用授权页可维护准入行。

**Non-Goals:**

- 管理端接口功能级判定与菜单推导（路线乙，另行变更）；内置功能目录种子。
- 门户应用点击跳转闭环（维持只展示）。
- 系统应用以外的管理员豁免；既有 IdP 会话的中途撤销逻辑改造。

## Decisions

### D1 准入归属应用域，权限域与用户目录只提供事实

新表 `application_access_grant` 与准入授予/判定服务放在应用域（`identity-hub-application-api` 契约 + `identity-hub-application-impl` 实现）；`identity-hub-sso-impl` 仅在两签发点前调用应用域判定端口。理由：准入对象是应用实例（应用域聚合根），用户/部门型行与任何权限系统无关，放权限域会强迫其携带系统维度；门户过滤也在应用域内自然组合。备选（权限域所有、内核内写判定）分别因维度耦合与边界违规被否。

### D2 字符串存储（类型恒第一），不设系统列

行只存 `subject` 字符串，解析规则为“第一段恒是类型，据此解释其余段”：`USER:<employee_no>`、`DEPT:<dept_code>`、`RELATIONDEPT:<dept_code>`、`ROLE:<system_code>:<role_code>`、`DEPT_ROLE:<dept_code>:<system_code>:<role_code>`——自身 code（用户/部门）在前，系统 code 与角色 code 相邻成 pair 在后。角色行把系统 code 内嵌在表达式里（系统 code 不可修改，引用稳定），表上不设系统引用列，避免字符串与列双写不一致。理由：落实“直接关联用户、与权限系统无关”决策；角色 code 跨系统可重名，内嵌系统段后 `ROLE:hr:admin` 与 `ROLE:crm:admin` 天然不同行。备选（结构化外键列、另存 `system_id` 列）被否：与已定字符串表达式矛盾且多一份副本。写入侧由服务端按选择器主键（userId/deptId/roleId）从目录与权限域解析出 code 后拼表达式，客户端不提交裸字符串。

### D3 判定复用两域既有装载，不新造主体模型

- 用户/部门型：用 `UserDirectory`/`OrganizationDirectory` 事实比对（工号、直属部门 code 集合、祖先部门 code 集合）。
- 角色型：D8 翻转后权限域主体与准入角色行同格式（`ROLE:<system_code>:<role_code>`、`DEPT_ROLE:<dept_code>:<system_code>:<role_code>`），准入行解析直接复用 `PermissionSubjectCodec.parse`（同一语法一套解析器），用 `PermissionEvaluationService.listSubjects(systemId, employeeNo)` 装载集合后直接字符串相等比对，不做任何拼接转换（系统禁用返回空集天然失败关闭）；只有当解析出的 systemCode 等于应用当前绑定系统时才参与（换绑被拒保证一致，仍显式校验防脏数据）。
- 系统应用特判在判定端口内部：`identity-hub-admin` 走 `findBuiltin()` + `listSubjects` 含 `identity-hub:ROLE:platform-admin`；`identity-hub-portal` 任意已认证通过；普通应用走准入表。特判用既有 `SystemApplicationIds`，不新增配置。

### D4 拒绝语义：专用错误码 + 登录页终态，IdP 会话不销毁

判定端口拒绝抛统一业务异常，错误码 `APP_ACCESS_DENIED`（应用域错误目录新增）。登录已在 `LOGIN_COMPLETE` 建立 IdP 会话（fetchResult 路径）时拒绝不销毁该会话；登录页把该码映射为终态文案并停留在页内（不自动重跳），用户可改走门户或退出。快速路径同理在 `finishAuthorization` 与登录态 CAS 之前拒绝，登录态不置 FINISHED；该路径是浏览器顶层导航，拒绝以统一错误响应（JSON 错误码）呈现，与既有应用解析失败一致，不渲染登录页终态（已接受）。

### D5 管理端准入只在签发点判定，过滤器不复核

`AdminSessionFilter` 保持只验会话存在（会话只能在准入判定通过后建立）。理由：与 SSO 会话模型一致，避免每请求跨域查角色；代价见风险。`platform-admin` 的保护（角色不可删/禁用、最后持有者不变量）在权限域内强制：角色启停/删除拒改该角色；用户角色整体更新路径在变更落地前以权限域仓储计数有效持有者（用户存在/启用/未锁/未归档且关系在、角色启用），归零则整单拒绝。用户归档/锁定/禁用触发的归零守卫通过权限 API 的新计数方法由用户管理编排层在调用用户目录变更前校验（用户目录域不反向依赖权限域）。

### D6 门户过滤按系统分组批量判定

门户服务改为接收会话用户（工号），目录事实取一次；角色型涉及系统按集合分组，每系统调一次 `listSubjects`，再在内存对应用逐行求交（行数小、无 N+1）。过滤只影响展示响应。

### D7 管理端准入维护接口与选择器复用

admin-web 新增应用准入维护端点（`GET/POST/DELETE /api/admin/v1/application-plugin-instances/{id}/access-grants`，Req 携带结构化选择 `{subjectType,userId,deptId,roleId}`，Resp 返回类型、表达式与展示名）；写入校验、拼表达式、重复判定都在应用域服务。前端从权限系统详情页抽主体选择建构逻辑为共享组件供两个页面使用；未绑定时角色选项禁用（前端提示 + 后端双重拒绝）。

### D8 主体表达式全域翻转为类型打头（BREAKING）

权限域现行格式 `<systemCode>:<TYPE>:<code>` 全域翻转为类型打头，与准入表共用同一语法：`USER:<employee_no>`、`DEPT:<dept_code>`、`RELATIONDEPT:<dept_code>`（不带系统段——用户与部门本身与权限系统无关）、`ROLE:<systemCode>:<roleCode>`、`DEPT_ROLE:<dept_code>:<systemCode>:<roleCode>`（系统与角色相邻成对）。`PermissionSubject.systemCode` 仅角色型有值，用户与部门型为 null（记录字段可空、构造校验按类型放宽）。改动面：`PermissionSubject.value()`、`PermissionSubjectCodec.parse`、`loadSubjects` 拼装、前端建构与类型解析（`split(':')[1]` → `[0]`）、全部测试固件旧字面量。判定纯字符串相等（授权行按所属系统隔离查询，用户/部门主体字符串天然跨系统相同，不构成串扰）。备选（两域格式不同、判定层转换）被否：转换是长期维护负担且易漂移。存量 `authz_function_grant.subject` 旧格式值不兼容，本变不写迁移：开发库删表重建（工程未发布、无种子授权行）。

反解析（`PermissionSubjectCodec.parse`）按标识分派，与准入行共用同一解析器，不另写第二套：

| 表达式 | 段数 | type | systemCode | codes |
|---|---|---|---|---|
| `USER:<employee_no>` | 2 | USER | null | [employee_no] |
| `DEPT:<dept_code>` | 2 | DEPT | null | [dept_code] |
| `RELATIONDEPT:<dept_code>` | 2 | RELATIONDEPT | null | [dept_code] |
| `ROLE:<system_code>:<role_code>` | 3 | ROLE | 第2段 | [role_code] |
| `DEPT_ROLE:<dept_code>:<system_code>:<role_code>` | 4 | DEPT_ROLE | 第3段 | [dept_code, role_code] |

规则即“自身 code 在前，系统与角色相邻成对在后”：仅角色型有 systemCode 且恒在 role_code 前一段；按 TYPE 校验段数，`USER` 出现三段（伪带系统段）或旧格式（系统打头）一律拒绝。`format(parse(x)) == x` 对五型须往返一致。角色删除守卫由手工拼串/前后缀匹配改为解析后按结构字段（systemCode + type + codes）比对。

### D9 删除联动与跨域引用守卫

应用删除与准入行清理同事务（应用域服务内联动，无外键）；角色删除守卫在原有功能授权引用检查之外增加应用准入引用检查。实施时发现授予服务依赖 RoleService、角色服务反向依赖授予服务会形成 Bean 环，故引用查询独立拆为 `ApplicationAccessReferenceService` 端口（只读准入行与系统 code，不依赖 RoleService），permission-impl 仅依赖该 api 端口调用，无环。

## Risks / Trade-offs

- [角色被中途撤销后既有管理端会话仍可用至会话失效] → 本期接受（与 IdP 会话语义一致）；如需即时踢人须另行给过滤器加复核。
- [零准入行新建应用全员拒入] → 失败关闭是既定决策；缓解：应用授权页显式展示“当前无人可进入”状态，管理员始终可经管理端（platform-admin 不受此表影响地进后台）配置自纠。
- [DEPT vs RELATIONDEPT 误配] → 选择器标签明确“直属部门（含下级用上级部门）”，详情页展示表达式原文；DEPT_ROLE 只组合直属部门与既有装载语义一致，不扩展祖先组合。
- [最后持有者并发移除竞态（两个请求同时撤不同持有者）] → 计数与写入在同一事务内以权限行锁或串行化更新实现；任务中列为必检测试。
- [系统被禁用时角色型行失效而用户型行仍放行] → 既定语义（准入与绑定正交）；规格已写明，不作异常处理。
- [根部门 RELATIONDEPT 死行：祖先链不含 id=0，`RELATIONDEPT:ROOT` 永不命中（权限域既有行为一致）] → 已接受的已知限制；选择器不特殊处理，管理员可自纠（`DEPT:ROOT` 只命中直属根用户）。
- [`DEPT_ROLE` 无祖先组合：子部门用户与上级部门行不命中] → 已接受，与权限域装载语义一致；本变不新增“祖先部门+角色”类型。
- [未来账号策略自动锁定上线可能绕过最后持有者守卫] → 当前密码插件只读锁定标记；自动锁定策略落地时须在锁定路径挂同一守卫（另行变更跟踪）。

## Migration Plan

- 增量部分：`schema.sql` 追加 `CREATE TABLE IF NOT EXISTS application_access_grant`（含唯一键），`data.sql` 追加 `platform-admin` 角色与种子用户关系行（新 `seed_state` 键如 `builtin-platform-admin-v1`，保留区段未占用 ID），均可重复执行。
- BREAKING 部分（D8）：主体格式翻转后旧格式 `authz_function_grant.subject` 值失效。开发阶段无种子授权行、无已发布环境，直接删库重建（或清该表数据），不提供迁移脚本；上线前须确认环境库已按新格式重建。
- 上线：随 starter 正常启动生效；存量普通应用若无准入行将变为无人可进入，上线前须在应用授权页为其配置准入行（仅系统应用豁免计算外）。
- 回滚：回退代码即可；新表与种子角色/关系行保留闲置无害。`seed_state` 守卫保证回滚再升级不复活已合法移除的种子关系。

## Open Questions

- 无阻塞问题；`platform-admin` 种子 ID 段位（现系统行 70001，角色/关系取未占用保留 ID）留待任务拆分时核定 schema 现状后落数。

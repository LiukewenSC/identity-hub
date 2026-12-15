# Design

## Context

See proposal.md for motivation. Current state that shapes the approach:

- 授权表与判定已实装：`authz_*` 六表在 `relation/sql/schema.sql`；`PermissionEvaluationService` 已有 `hasOperation`、`listAllowedOperations`、`filterMenus`、`previewByUserId`（`host/identity-hub-permission-impl/.../DefaultPermissionEvaluationService.java`），按工号装载主体（USER/ROLE/DEPT/RELATIONDEPT/DEPT_ROLE）、按授权行实时判定。
- 管理端只有会话门禁：`AdminSessionFilter`（order 15）校验管理端会话 Cookie 并写入 `InternalAppSession` 请求属性（可取用户主键），无任何功能判定；`docs/permission-system.md:181-182` 明确把用户级拦截、动态侧栏、内置种子列为"本次不包含"。
- 前端侧栏是 `frontend/admin/src/menu.js` 静态 13 项，路由无守卫，默认落地固定 `/accounts/org-users`；权限详情页"角色"页签无按角色编授权入口，后端 `PUT /{systemId}/roles/{roleId}/grants` 批量替换接口已存在但前端未封装。
- 约束基线：应用启动不执行 SQL（`database-baseline` 要求未初始化时启动失败），DB 只由 `scripts/db-init.sh` 顺序执行 schema→data 写入；开发阶段不保留兼容。

## Goals / Non-Goals

**Goals:**

- 管理端接口按 `(function, operation)` 标注判定当前登录人，失败关闭；`platform-admin` 靠种子 `*` 授权通吃，无代码特判。
- 内置系统写操作收紧到 `platform-admin`，堵住权限管理员的自提权路径。
- 侧栏、路由落地、按钮显隐与当前用户在内置系统的授权结果一致；菜单树勾选成为角色授权的主编辑方式。

**Non-Goals:**

- 数据权限、字段权限、审计读时掩码、URL 前缀规则、启动期自动补数据、程序内执行迁移。
- 外部应用的对外权限校验 API、菜单级授权表、公共基础 read 功能。

## Decisions

### D1 功能目录按能力域定义，操作对齐接口动作

内置系统种 15 个扁平功能（code 即标注与授权的主键语义）：

| 功能 | 操作（节选） | 对应控制器 |
|---|---|---|
| `user` | read/create/update/enable/lock/archive/reset-password/credential-enable/unlock | UserAdminController |
| `department` | read/create/update/archive | DepartmentAdminController |
| `user-policy` | read/update | UserPolicyAdminController |
| `authentication-source` | read/create/update/enable/delete（插件目录 GET 归 read） | AuthenticationSourceAdminController |
| `application-instance` | read/create/update/enable/delete/bind-system（插件目录 GET 归 read） | ApplicationPluginInstanceAdminController |
| `application-access` | read/create/delete | ApplicationAccessAdminController（普通应用） |
| `system-application-access` | read/create/delete | ApplicationAccessAdminController（系统应用）+ 系统应用实例列表 |
| `notification-source` | read/create/update/enable/delete/test/default-update | NotificationSourceAdminController（设置 GET 归 read，默认通知 PUT 归 default-update） |
| `signing-key` | read/rotate/activate/disable/destroy/emergency-rotate | SigningKeyAdminController |
| `audit` | read | AuditEventAdminController |
| `authz-permission-system` | read/create/update/enable/delete | PermissionSystemAdminController 顶层 |
| `authz-role` | read/create/update/enable/delete/assign-users | PermissionSystemAdminController roles 与用户角色 |
| `authz-function` | read/create/update/enable/delete | 同上 functions |
| `authz-grant` | read/preview/create/delete/replace-role-grants | 同上 grants 与 preview |
| `authz-menu` | read/create/update/delete | 同上 menus |

每个操作的 `operations` JSON 中 `endpoint` 提示与注解保持一致（如 `POST /api/admin/v1/users`），只作目录展示与守卫比对，不作运行时匹配依据。粒度取舍：`read` 统一覆盖列表/详情/目录类 GET；写动作按 HTTP 语义拆分，PATCH 的 enabled/locked/archived 分别映射 enable/lock/archive。

### D2 接口判定用方法注解 + 拦截器，默认拒绝

- 新增注解 `@AdminFunction(function, operation)`（admin-web 包内），贴在控制器方法上；一个方法恰好一个注解。
- 在 `AdminSessionFilter` 之后新增判定拦截：由处理程序映射取到目标方法与注解，解析会话中的用户主键后按内置系统（`PermissionSystemService.findBuiltin()`）判定。`PermissionEvaluationService` 现有按工号方法之外，补按用户主键的 `hasOperationByUserId`（内部复用既有工号逻辑，与 `previewByUserId` 同模式），避免依赖会话 `sub` 的格式假设。
- 无标注方法默认拒绝；白名单仅 `AdminAuthController` 的 me/logout 与新增的当前用户权限读取端点（exchange 本就由会话过滤器豁免）。拒绝统一返回 403（新错误码，命名对齐现有 `PermissionSystemErrors`/全局异常处理惯例），不回业务数据。
- 不采用 URL 前缀表或 DB `endpoint` 字符串运行时匹配：前者与代码脱节，后者要发明路径模板匹配语义且改 URL 会静默失效。注解随调用方代码演进，是唯一事实源；种子目录由守卫测试与注解对齐。

### D3 platform-admin 用种子 `*` 通吃，授权行不可删

不做判定短路。种子给 `platform-admin` 每功能一行 `operation_code='*'`；判定、预览、菜单过滤、允许操作展开全部走既有逻辑，行为可审计。`DefaultGrantService` 删除路径增加守卫：目标系统为内置系统且授权主体为 `platform-admin` 且 `operation_code='*'` 的行经接口删除必须拒绝（批量替换 `replaceRoleGrants` 同理，平台角色的 `*` 行不可被替换清空）。新功能上线靠守卫（D6）保证种子同步；万一被直改库坏数据，按文档破窗程序以受控 SQL 恢复，程序不自动修复。

备选的判定短路被否决：`filterMenus/listAllowedOperations/preview` 三处都需同步特判、预览撒谎、权限来源不可审计，收益（免维护种子）远低于代价。

### D4 内置目标写保护在 Web 层做"目标系统"第二道检查

功能判定只回答"能否做这类操作"，回答不了"能否作用在内置系统上"。在 admin-web 侧：权限管理端点标注正常功能操作（permission-admin 持有），拦截器（或控制器统一入口）再检查若目标 `systemId` 为内置系统且动作为写，则要求当前用户在内置系统持有 `platform-admin` 主体，否则 403。对系统应用准入端点双重设防：其功能 `system-application-access` 本就只有 platform 持有种子授权，再叠加同条目标检查。备选把检查下沉 permission-impl 服务层需给全部分工 API 加当前操作者参数，改动面大且越层；Web 层已有会话，检查成本最低。拒绝文案与 403 错误码与 D2 一致。

### D5 种子数据一次性设计（data.sql 追加块，守卫键 `builtin-admin-rbac-v1`）

- ID 分配（各表 10001 段续号）：`authz_role` 10002–10005（四分工角色）；`authz_function` 10001–10015（15 功能，operations JSON 含 endpoint 提示）；`authz_menu` 10001 起连续——6 个 DIRECTORY（复用现有前端分组 key：accounts/authentication/authorization/applications/audit/settings）+ 13 个 MENU（复用 `menu.js` 项 key，如 `accounts-org-users`，path 抄现有 hash 路由，planned 两项 meta 置 `{"planned":true}`）+ BUTTON 节点（每个有 UI 动作的非 read 操作种一个，挂所属 MENU 下，code 形如 `accounts-org-users.create`，icon/path 留空、hidden=1 不进侧栏）；`authz_function_grant` 10001 起——platform-admin 15 行 `*`，hr-admin（user/department/user-policy `*`）、plugin-admin（authentication-source/application-instance/notification-source `*`）、permission-admin（authz-* 五功能 `*` + application-access `*`）、audit-admin（audit.read 一行）；`application_access_grant` 10002–10005 四条 ROLE 准入行；`seed_state` 新行 id=10006。
- 分工角色不种持有者；`signing-key` 不给任何分工角色；`system-application-access` 仅随 platform 的 `*` 生效。`bind-system` 操作包含在 plugin-admin 的 `application-instance` `*` 内：绑定到普通权限系统属插件管理员职责，绑定内置系统被既有服务规则拒绝，D4 的目标检查只作用于权限系统管理端点族，不泛化到应用绑定。
- 菜单种子 `sort_order` 与现静态菜单顺序一致；MENU 一律绑 `read` 或页面主操作（审计两菜单同绑 `audit.read`），不使用空/`*` 操作绑，菜单树编辑语义一一对应。

### D6 构建期守卫替代启动扫描，分两层

1. 无 DB 层（ArchUnit/反射扫描 admin-web 全部控制器）：每个 `/api/admin/v1/**` 处理方法必须恰好一个 `@AdminFunction` 或在白名单内；注解的 (function, operation) 必须能解析到种子源头清单。
2. 有 DB 层（admin-web 既有 DB 测试基建，中央脚本建库）：扫描注解得到的全部三元组，断言内置种子中功能存在且已启用、operations 含该操作、`platform-admin` 对种子管理员会话判定结果为真、菜单无悬空绑定（function 存在且 operation 在目录内或为空/目录不绑）。
失败信息必须逐项列出缺失的 (接口, 功能, 操作)，开发者按文档"新增接口四步"补种子。启动扫描只读告警可后置，不在本变更内写库。

### D7 前端接管：权限先行加载 + 树渲染 + 路由守卫

- 新增 `GET /api/admin/v1/auth/my-permissions`（白名单）返回 `{operations:[{functionCode,operationCode}], menus: <过滤后菜单树>}`，服务端以 `previewByUserId(builtinId, sessionUserId)` 同一逻辑生成；`auth/me` 保持不变。
- 外壳加载顺序：会话校验（`getMe`）成功后拉取 my-permissions 存入组合式状态，再挂载路由守卫判定（`router.beforeEach`）：目标 MENU path 不在可见集 → 重定向首个可见 MENU（树深度优先序）；无任何可见 MENU → 专用空状态路由；`/` 与未知路径同理落首个可见菜单。
- 侧栏改渲染该菜单树：DIRECTORY→sub-menu（icon 由种子 icon 名查前端图标注册表，未登记名回退默认图标），MENU→menu-item（path 即路由），`meta.planned=true` 渲染"规划中"徽标，BUTTON 节点不渲染只参与操作集判定。
- 按钮显隐：提供 `hasOperation(function, op)` 组合函数供各页替换硬编码按钮（新建/删除/启停/轮转等），无权不渲染。
- 菜单树授权对话框：角色行新增"菜单授权"，`el-tree` 复选（目录级联），初始勾选由该角色现有 grants 反推（`*` 展开为全部）；保存前把勾选叶子/BUTTON 收集为操作集合去重，调既有批量替换端点（前端补封装）。内置系统 `platform-admin` 打开时整体只读并提示"种子 `*` 全部持有"。保存失败（403 等）在对话框内展示错误、不关闭。

### D8 选择器拆分：按消费方建 options 接口，复用域服务、Web 层投影

- 应用授权页与系统应用授权页：新增 `GET /api/admin/v1/application-access/...` 选择器接口（用户选项、部门选项、应用选项），注解 `application-access.read`（系统应用页为 `system-application-access.read`），仅返回 `{id, employeeNo/deptCode/instanceId, name}` 最小投影 + 关键字/上限参数，Web 层复用既有用户目录/部门/应用实例服务查询后投影，不新增域 API。
- 权限详情页：新增 `GET /api/admin/v1/permission-systems/{systemId}/selection/users|departments`，注解 `authz-grant.read`，同款最小投影（授权对话框与预览用户选择器共用）。角色选项继续用既有 `GET .../roles`（注解 `authz-role.read`，种子给 permission-admin；系统应用授权页仅 platform 可达，与之相容）。
- 完整列表接口（`/users`、`/departments` 等）注解放开后收紧到所有者功能，历史调用方逐一改指 options 接口。

### D9 文档随变更落地

`docs/permission-system.md` 新增"内置管理端权限：种子、守卫与运维"章节（大纲见 proposal），并在 README 文档指针中挂链（如需）。文档中的生产程序明确：备份→执行 `scripts/db-init.sh`（不带 `--reset/--include-sample`，传生产连接参数）→ 验证 SQL（逐表计数与守卫键存在）→ 部署 jar → 种子管理员登录冒烟。

## Risks / Trade-offs

- [每请求判定成本：主体装载与授权查询串行查库多次] → 管理端为低频操作面，先直查不缓存；后续如需在会话层缓存操作集，须接受角色变更延迟到会话刷新，届时单独立项。
- [种子 `*` 被管理员误删自锁] → D3 服务层不可删保护 + 文档破窗 SQL；守卫测试对种子文件的完整性断言。
- [菜单 path 与静态路由漂移（种子抄写错误）] → 种子 path 逐项抄自现 `menu.js`/路由表并在验证清单逐项点击核对；前端守卫对"菜单可见但无路由"的路径回退首个可路由菜单并在控制台提示。
- [permission-admin 在非内置系统内自录后门（给自己建角色再授权）] → 这是权限管理员的职责本义；内置系统双保险（D4）保证不波及宿主门禁与准入集合。
- [hr-admin 可重置任意用户密码（含 platform-admin）] → 属人力资源管理员职责面；种子管理员口令轮换与平台角色保护在文档中提示运维注意，不在本变更拦截。

## Migration Plan

1. 合并代码与种子后，对目标库执行 `scripts/db-init.sh`（不加 `--reset`），新守卫键补种；执行文档中的验证 SQL。
2. 部署新 jar；以种子管理员登录冒烟：侧栏全量、任选页面增删查；再以测试用户逐一验证四分工角色的进出与拒绝面（403 抽查）。
3. 回滚：仅回滚 jar。种子行对旧代码无副作用（旧代码不读内置功能/菜单授权判定管理接口），不回滚数据、不删库；若需撤销单个种子角色，在新代码下用权限管理界面停用即可。

## Open Questions

- 启动期只读告警（检测已部署 DB 与代码注解漂移）是否要加——不影响本变更规格与任务拆分，可在实施时视顺手程度决定；默认不加。

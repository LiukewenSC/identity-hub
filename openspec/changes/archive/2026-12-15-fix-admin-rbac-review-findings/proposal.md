# Proposal

## Why

管理端 RBAC 接入（`87aea7e`）经代码扫描评审发现两处分工隔离静默失效（菜单授权全量替换丢失未表示授权、hr-admin 可重置平台管理员口令实现接管）、三处规格不一致（系统应用详情读绕分工、未绑定菜单对零授权用户可见、路由守卫对深链初始导航不生效），以及若干低优的性能、重复与工具健壮性问题。方向已经正确（`@AdminFunction` 单一事实源、失败关闭、内置写保护均落地），需要在合并前把分工边界收紧并让实现与已发布规格一致。

## What Changes

- **H1 菜单树授权保存保留语义**：对话框保存合并全选与半选节点（父 MENU 部分勾选不再丢失其 `read`）；保存时保留角色既有授权中未被任何菜单节点表示的 `(function, operation)`，仅以勾选结果替换被菜单表示的部分；种子覆盖由守护测试约束（每个目录操作须有菜单节点表示或显式豁免），防止新增功能再次出现不可表示的操作。**BREAKING**（行为变更）：经对话框保存不再删除未表示授权。
- **H2 平台持有者口令操作守卫**：重置密码与凭据启停的目标用户为 `platform-admin` 有效持有者时，操作者必须本人持有 `platform-admin`，否则拒绝；种子授权矩阵不变（hr-admin 仍持有 `user` 全部操作、可为普通用户重置口令）。**BREAKING**：非平台管理员重置平台持有者口令将被拒绝。
- **M1 系统应用实例读切换判定功能**：应用实例详情读路径在目标为系统应用时改判 `system-application-access.read`，与专用系统列表的分工一致；写操作维持域层系统应用保护语义。
- **M2 未绑定菜单失败关闭**：菜单过滤对无功能绑定的 MENU/BUTTON/EXTERNAL 节点失败关闭（仅 DIRECTORY 在存在可见后代时呈现）；内置种子中登录策略、系统设置两个规划页在绑定功能前不再对任何用户可见。
- **M3 路由守卫覆盖初始导航**：权限视图写入后重跑守卫（或等效机制），深链打开不可见页面时重定向到首个可见菜单/空状态页，含登录回跳后的初始导航。
- **低优打包**：判定服务新增按用户主键装载主体接口供拦截器判持有者（消除内置写路径的重复主体装载）；拦截器内置系统解析失败记录异常类型；选择器接口去重（共用选项投影逻辑与菜单树响应映射）、`PermissionSelectionController.systemId` 写明语义（校验存在或移除）；侧栏渲染与路由守卫的可见性口径统一（递归或按顶层祖先分组，不再只认两级结构）；验收脚本补断言与退出码、测试用户种子可重跑、授权清空脚本恢复进 finally。

## Capabilities

### New Capabilities
（无）

### Modified Capabilities
- `permission-system`: 平台持有者口令操作守卫；未绑定菜单失败关闭；系统应用实例读的功能切换；菜单树授权保存的保留语义；判定服务新增按主键装载主体的能力
- `admin-console`: 占位页可见范围收紧（未绑定功能前不可见）；路由守卫覆盖初始导航；角色菜单授权对话框的保存语义；侧栏对任意层级菜单树的渲染口径

## Impact

- 后端：`host/identity-hub-permission-api`（`PermissionEvaluationService`、`RoleService` 接口扩展）、`host/identity-hub-permission-impl`（菜单过滤、持有者判定）、`apps/identity-hub-admin-web`（`AdminFunctionInterceptor`、`UserAdminController` 相关守卫挂钩、选择器控制器去重、菜单树映射去重）。
- 前端：`frontend/admin` 的 `PermissionSystemDetailPage.vue`（保存合并与保留）、`AdminApp.vue`/`router/index.js`（守卫重跑）、`AdminSidebar.vue`（层级渲染）；改后须 `npm run build` 并提交构建产物。
- 规格：`openspec/specs/permission-system/spec.md` 与 `openspec/specs/admin-console/spec.md` 增量同步（含修正 `admin-console` 中"仅含规划页面分组"场景与占位页要求）。
- 数据与脚本：不改种子授权矩阵；`relation/script/` 验收脚本与 `seed_test_users.sql` 健壮性修正。两个规划菜单行暂保留种子，仅不可见（待对应功能落地时绑定）。
- 测试：`BuiltinSeedGuardTest` 增加种子操作覆盖断言；`DefaultPermissionEvaluationServiceTest` 调整未绑定菜单用例；拦截器与用户管理守卫测试补充；无兼容保留（开发期，按仓库约束直接更新全部调用方与测试）。

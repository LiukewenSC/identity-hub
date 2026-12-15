# Tasks

## 1. 主体装载接口（M2/H2 前置，含 L1）

- [x] 1.1 `PermissionEvaluationService` 新增 `listSubjectsByUserId(systemId, userId)`，默认实现镜像 `previewByUserId` 语义（用户不存在/归档/禁用/锁定或系统不可用时空集，否则按工号装载），并在 `DefaultPermissionEvaluationServiceTest` 补有效用户、不可用用户、系统停用三类用例；验证：`mvn -pl :identity-hub-permission-impl -am test -Dtest=DefaultPermissionEvaluationServiceTest -Dsurefire.failIfNoSpecifiedTests=false` 全过

## 2. 菜单过滤失败关闭与种子覆盖守护（M2）

- [x] 2.1 `DefaultPermissionEvaluationService.filterNode` 对无功能绑定的 MENU/BUTTON/EXTERNAL 节点失败关闭（仅 DIRECTORY 豁免且须有可见后代），同步修改 `DefaultPermissionEvaluationServiceTest` 中"保留未绑定菜单"用例并补零授权空树、仅含未绑定子节点的 DIRECTORY 隐藏用例；验证：`DefaultPermissionEvaluationServiceTest` 全过且断言覆盖上述三类场景
- [x] 2.2 `BuiltinSeedGuardTest` 增加种子覆盖断言：内置目录每个操作须有至少一个菜单节点表示，或列入显式豁免名单（`department.read`、`authz-role.read`、`authz-function.read`、`authz-grant.read`、`authz-menu.read`）；验证：配置 `IDENTITY_HUB_TEST_MYSQL_*` 后该测试通过，且临时删改一处表示时断言能报出缺口（本地验证后还原）

## 3. 拦截器加固（H2、M1、L1 消费、L2）

- [x] 3.1 `AdminFunctionInterceptor.isPlatformAdmin` 改用 `listSubjectsByUserId`（会话无 userId 时回落 `listSubjects(sub)`），不再调用 `preview/previewByUserId`；`builtinOrForbidden` 捕获异常只记录异常类名后失败关闭；同步更新 `AdminFunctionInterceptorTest` 的 mock 桩；验证：该测试类全过且无 `previewByUserId` 桩残留
- [x] 3.2 拦截器增加平台持有者口令守卫：`UserAdminController` 的 `reset-password`、`credential-enable` 操作在目标为 `platform-admin` 有效持有者且操作者非持有者时返回 403（`ADMIN_FUNCTION_FORBIDDEN`）；在 `AdminFunctionInterceptorTest` 以 MockMvc 补四例（非持有者重置持有者拒绝、非持有者开关持有者凭据拒绝、非持有者重置普通用户放行、持有者重置持有者放行），且拒绝时业务服务未被调用；验证：测试四例全过
- [x] 3.3 `AdminFunctionInterceptor.resolveFunction` 扩展到 `ApplicationPluginInstanceAdminController` 且仅 `read` 操作切判 `system-application-access`（写路径保持声明功能以保留域层 `SYSTEM_PROTECTED` 错误）；补测系统实例详情对仅持 `application-instance.read` 者 403 且详情服务未被调用、普通实例详情放行、系统实例更新仍按声明功能判定；验证：`AdminFunctionInterceptorTest` 全过

## 4. 前端修复（H1、M3、L5）与构建产物

- [x] 4.1 `PermissionSystemDetailPage.vue` 菜单授权保存改为保留语义：打开时快照既有授权，保存集合 = 全选∪半选节点表示的操作 ∪ 快照中未被任何节点表示的操作（`*` 先按目录展开，仅保留功能可授予项），保证父菜单半选不丢 `read`、未表示授权（如 `department.read`）不丢；验证：`npm run build` 成功，并在本地种子栈以平台管理员对 hr-admin、permission-admin 角色执行"不修改直接保存"，预览操作集与保存前一致
- [x] 4.2 `AdminApp.vue` 在 `setMyPermissions` 后以 `router.replace(route.fullPath)` 重跑守卫（加载失败置空路径同样重跑，回调页除外），深链初始导航与登录回跳均受守卫约束；验证：审计角色深链 `/accounts/org-users` 落首个可见菜单、零授权用户深链落 `/no-access`、可见路径深链不回弹
- [x] 4.3 `AdminSidebar.vue` 改为按顶层祖先分组扁平化渲染（嵌套 DIRECTORY 后代归入顶层目录，顶层 MENU 自成条目），高亮逻辑同步；验证：`npm run build` 成功，经菜单管理创建顶层 MENU 与嵌套目录页后侧栏可见且与守卫放行一致
- [x] 4.4 执行 `npm run build` 并提交更新后的 `static/frontend/admin` 产物；验证：`git status` 仅含预期哈希变化文件且 `index.html` 引用新哈希

## 5. 选择器与映射去重（L3）

- [x] 5.1 抽共用选项投影组件供 `ApplicationAccessSelectionController` 与 `PermissionSelectionController` 共用（用户/部门选项单点实现），两控制器保留各自 `@AdminFunction` 标注；验证：`SelectionOptionsApiTest` 全过且两处 `contains` 私有重复消失
- [x] 5.2 `MenuTreeResp` 提供由 `MenuNode` 映射的单一静态工厂，`AdminAuthController` 与 `PermissionSystemAdminController` 删除各自重复的 `toMenuTreeResp` 改为委托；验证：`AdminMyPermissionsTest` 与权限系统控制器相关测试全过，仓库内 `toMenuTreeResp` 只剩一处实现
- [x] 5.3 `PermissionSelectionController` 对路径 `systemId` 做存在性校验，不存在时按既有错误映射拒绝且不返回选项；验证：`SelectionOptionsApiTest` 增加不存在系统 ID 的拒绝用例并通过

## 6. 验收脚本健壮性（L6）

- [x] 6.1 `verify_roles.py` 增加期望权限矩阵断言（状态码与操作数关键项），不一致时以非零退出码结束，JSON 解析失败计为失败项；验证：`python -m py_compile relation/script/verify_roles.py` 通过，且对本地种子栈运行时全部断言通过、故意改错一项期望时退出码非零
- [x] 6.2 `verify_replace_grants.py` 将授权恢复放入 finally（清空后任何中断都恢复 `audit.read`），保留硬编码种子 ID 并在文件头注明仅限全新种子库；验证：`python -m py_compile relation/script/verify_replace_grants.py` 通过，中断注入（本地临时异常）后角色授权已恢复
- [x] 6.3 `seed_test_users.sql` 改为 `INSERT IGNORE` 三表可重跑；验证：对测试库连续执行两次均成功且行数不变

## 7. 全量校验（集成）

- [x] 7.1 配置 `IDENTITY_HUB_TEST_MYSQL_URL/USER/PASSWORD` 后在仓库根执行 `mvn -q verify`，并对触及模块执行 `checkstyle:check`；验证：全量构建与注释校验通过、新增/修改测试全绿
- [x] 7.2 执行 `openspec validate fix-admin-rbac-review-findings --strict`；验证：校验通过（含新增与修改要求块结构）

## Workflow follow-up

- 本变更实施完成后按仓库流程归档：同步 `specs/permission-system/spec.md` 与 `specs/admin-console/spec.md` 增量，再移入 `openspec/changes/archive/`。
- 归档后验证主规格已包含平台持有者口令守卫、未绑定菜单失败关闭与守卫覆盖初始导航的要求，且两个规划菜单在种子中仍为未绑定状态。

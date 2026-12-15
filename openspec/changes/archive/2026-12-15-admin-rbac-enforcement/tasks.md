# Tasks

## 1. 内置 RBAC 种子数据

- [x] 1.1 在 `relation/sql/data.sql` 末尾追加守卫键 `builtin-admin-rbac-v1` 种子块：`authz_role` 10002–10005 四分工角色、`authz_function` 10001–10015 十五功能（operations JSON 带 endpoint 提示）、`authz_menu` 连续段（6 DIRECTORY + 13 MENU 复用现有前端 key/path + 每个 UI 动作一个 BUTTON）、`authz_function_grant` 连续段（platform-admin 全功能 `*`、hr/plugin/permission-admin 分工 `*`、audit-admin `read`）、`application_access_grant` 10002–10005 四条准入行、`seed_state` id=10006；验证：对已有库执行 `scripts/db-init.sh`（不加 `--reset`）补种后逐表计数符合预期，连续执行两次计数不变且无重复键错误。
- [x] 1.2 更新受种子内容影响的既有测试（如 `AuthzSchemaSmokeTest`、database-baseline 相关断言如有）并验证 `mvn -pl :identity-hub-sso-impl -am test -Dtest=AuthzSchemaSmokeTest -Dsurefire.failIfNoSpecifiedTests=false` 通过（DB 测试需已配置 `IDENTITY_HUB_TEST_MYSQL_*`）。

## 2. 功能判定骨架（注解、拦截器、当前用户权限端点）

- [x] 2.1 在 `identity-hub-permission-api` 的 `PermissionEvaluationService` 新增按用户主键的操作判定（复用工号逻辑，与 `previewByUserId` 同模式），并在 `DefaultPermissionEvaluationService` 实现；验证：单测覆盖按主键判定与按工号判定结果一致、归档/禁用用户为假。
- [x] 2.2 在 `apps/identity-hub-admin-web` 新增 `@AdminFunction(function, operation)` 注解与判定拦截器（订单在 `AdminSessionFilter` 之后）：无注解默认拒绝 403（新错误码并接入统一错误处理）、白名单仅 me/logout/新增当前用户权限端点；判定经 `findBuiltin()` 解析内置系统；验证：拦截器单测覆盖放行、403、无注解拒绝、白名单豁免四种路径。
- [x] 2.3 新增 `GET /api/admin/v1/auth/my-permissions` 返回当前用户在内置系统的允许操作集与过滤后菜单树（复用预览逻辑）；验证：接口测试断言种子管理员返回全功能操作与完整菜单、无授权用户返回空集且非 403。

## 3. 全量标注、内置目标保护与平台授权保护

- [x] 3.1 给 11 个管理控制器全部处理方法补 `@AdminFunction`（映射表见 design D1，含插件目录 GET 归 read、PATCH 按语义映射、系统应用准入用 `system-application-access`）；验证：人工对照 design 表逐控制器核对，`mvn -pl :identity-hub-admin-web test` 相关控制器测试通过。
- [x] 3.2 实现内置目标写保护：权限管理端点目标 `systemId` 为内置系统且为写操作时，非 `platform-admin` 持有者一律 403（系统应用准入端点叠加同检查）；验证：以 permission-admin 测试会话调用内置系统建角色/分配用户角色/改准入均被拒，调用非内置系统同操作放行。
- [x] 3.3 在 `DefaultGrantService` 删除与批量替换路径增加守卫：内置系统 `platform-admin` 的 `*` 种子授权行经接口删除拒绝；验证：服务单测覆盖单行删除与批量替换清空两种拒绝路径，其余授权删除不受影响。

## 4. 选择器接口拆分

- [x] 4.1 在应用准入控制器新增用户/部门/应用最小投影 options 接口（`application-access.read`；系统应用场景用 `system-application-access.read` 的对应接口），复用既有域服务查询并在 Web 层投影为 `{id, code 类字段, name}`；验证：接口测试断言仅持有准入操作、无 user/application 管理操作时 options 可用而完整列表接口 403。
- [x] 4.2 在权限系统控制器新增 `/{systemId}/selection/users|departments` 最小投影接口（`authz-grant.read`），供授权对话框与预览选择器使用；验证：接口测试断言投影字段不含完整用户视图字段（如联系方式等以实际响应模型为准逐项核对）。

## 5. 构建期守卫测试

- [x] 5.1 新增守卫测试（无 DB 层）：扫描 admin-web 全部控制器处理方法，断言每个 `/api/admin/v1/**` 方法恰好一个 `@AdminFunction` 或在白名单内；验证：故意去掉一处标注时测试失败且输出缺失接口名（本地临时验证后还原）。
- [x] 5.2 新增守卫测试（DB 层，沿用 admin-web 既有中央脚本建库测试基建）：对扫描得到的全部三元组断言种子功能存在且启用、operations 含该操作、种子管理员判定为真、菜单绑定无悬空；验证：测试通过且失败信息逐项列出 (接口, 功能, 操作)。

## 6. 前端动态呈现

- [x] 6.1 外壳先行加载当前用户权限（操作集+菜单树）并存入组合式状态；侧栏改为渲染菜单树（DIRECTORY 分组与图标注册表、MENU 路由项、planned 徽标），删除对静态 `menu.js` 的结构依赖（保留路由表）；验证：以种子管理员登录侧栏与现行静态菜单一致（项序、徽标），以审计角色测试用户登录仅见审计分组。
- [x] 6.2 路由守卫与动态落地：直达不可见路径与根/未知路径重定向首个可见菜单，无可见菜单显示空状态；验证：手工以审计角色深链组织页被重定向、根路径落审计页，无授权测试用户见空状态。
- [x] 6.3 页面按钮按 `hasOperation` 显隐：覆盖用户/部门、认证源、应用实例、通知源、签名密钥、审计（只读页无动作按钮则自然无改动）、权限系统相关页面的增删改与启停按钮；验证：以 hr-admin 测试用户确认有重置密码按钮、以被收窄授权的测试用户确认对应按钮消失且直调接口返回 403。
- [x] 6.4 权限详情页新增角色"菜单授权"对话框（菜单树复选、目录级联、操作集合去重提交既有批量替换接口，补 `api.js` 封装；内置 `platform-admin` 只读"全部"）；应用授权页与权限详情页选择器改调用新 options 接口；验证：勾选组织与人员+新建用户保存后预览包含对应菜单与操作，取消两个同绑菜单之一时共享操作不丢失（按集合语义核对）。
- [x] 6.5 执行 `npm run build` 并确认三端构建产物更新入库（admin 产物在 `apps/identity-hub-admin-web/.../static/frontend/admin`），无手写生成文件改动；验证：`git status` 仅见预期产物与源码变更。

## 7. 文档与全量验证

- [x] 7.1 在 `docs/permission-system.md` 新增"内置管理端权限：种子、守卫与运维"章节（三层模型、种子清单与操作指南、给用户分配分工角色的步骤、新增接口四步流程、守卫说明、生产执行 SQL 程序含验证 SQL 与破窗恢复）并更新"本次不包含"清单；验证：文档中的验证 SQL 与命令可在本地库原样执行通过。
- [x] 7.2 全量验证：`mvn -q verify` 通过（注释校验、ArchUnit、守卫测试）；对全新库执行两遍 `scripts/db-init.sh` 幂等检查后手工走查四分工角色的进入、菜单可见面与关键 403 抽查；验证结果记录于变更完成说明。

## Workflow follow-up

- 归档变更前由用户确认实现与手工走查结果，确认后运行 archive 并验证归档后的主规格包含本变更 delta。

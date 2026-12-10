# Tasks

## 1. 数据库基线与种子

- [x] 1.1 在 `relation/sql/schema.sql` 增加 `authz_permission_system`、`authz_role`、`authz_user_role`、`authz_function`、`authz_function_grant`、`authz_menu` 六张表及唯一键/索引/`builtin_marker` 生成列，并更新 `DatabaseSchemaConventionTest` 的预期表清单；验证 `mvn -pl sso-server test -Dtest=DatabaseSchemaConventionTest` 通过
- [x] 1.2 给 `application_plugin_instance` 增加 `system_id BIGINT NULL` 和索引；验证 schema 测试与现有应用实例测试通过
- [x] 1.3 在 `relation/sql/data.sql` 写入内置权限系统 `id=70001`、`code=identity-hub`、`builtin=1`；验证全新库启动和重复启动只存在一行内置系统
- [x] 1.4 增加授权表 Mapper/seed smoke test，验证六张表可读写、唯一键生效、`operations` JSON 可存取、内置系统 seed 不重复

## 2. 授权模块与持久层

- [x] 2.1 新增 `permission-system` Maven 模块并加入父 `pom.xml`，依赖 `identity-hub-core`、`user-directory`、MyBatis-Plus 和测试支持；验证 `mvn -pl permission-system -am test-compile` 通过
- [x] 2.2 实现六个 Entity 与 Mapper，验证映射测试覆盖插入、查询、唯一键冲突和 `operations` JSON 读写
- [x] 2.3 实现 Repository 接口与 MyBatis 实现，对外只返回 record/BO；验证 Repository 测试覆盖 CRUD、列表和唯一约束
- [x] 2.4 增加 ArchUnit 测试，验证 Entity/Mapper 只出现在 internal 包，Service/Controller 不引用 Entity/Mapper，`permission-system` 不依赖 `sso-server`，`sso-server` 的 admin 控制器不依赖 `permission.internal`

## 3. 主体目录只读查询

- [x] 3.1 在 `user-directory` 增加只读 `OrganizationDirectory` 公共接口：按 `dept_code` 查部门、查用户部门、展开严格上级链；验证接口单元/集成测试通过
- [x] 3.2 验证上级链排除自身与根部门 `id=0`、排除归档部门、缺失部门返回空、结果顺序稳定

## 4. Code、主体与授权判定

- [x] 4.1 实现统一 `AuthzCode` 校验器，验证合法 code、`:` 拒绝、长度边界和首尾字符规则
- [x] 4.2 实现 `PermissionSubject` 与 subject codec，验证 `USER`/`ROLE`/`DEPT`/`RELATIONDEPT`/`DEPT_ROLE`、系统前缀校验、跨系统角色拒绝、未知类型和段数错误
- [x] 4.3 实现 `operations` JSON codec，验证空数组、重复操作码、非法 code、`*` 拒绝和 `endpoint` 可选字段
- [x] 4.4 实现用户主体装载器，验证多部门/多角色、`DEPT_ROLE` 叉积、禁用角色、归档用户/部门、根部门跳过和跨系统隔离
- [x] 4.5 实现授权判定与 `*` 展开，验证具体操作、`*`、禁用功能、禁用权限系统和跨系统隔离
- [x] 4.6 实现菜单可见性过滤，验证目录按子节点推导、`hidden` 只影响展示、禁用功能隐藏菜单和菜单 `*` 语义

## 5. 权限系统、角色与用户角色

- [x] 5.1 实现权限系统创建/列表/详情/修改/禁用/删除检查，验证内置系统保护、code 不可变、有引用拒绝删除
- [x] 5.2 实现角色 CRUD 与用户角色批量替换，验证系统一致、重复分配拒绝、归档用户拒绝、禁用角色不贡献主体
- [x] 5.3 为权限系统和角色补充服务层测试，覆盖跨系统引用、code 复用拒绝和内置系统解析

## 6. 功能、授权与菜单

- [x] 6.1 实现功能资源 CRUD 与 operations JSON 校验，验证 code 唯一/不可变、软删、禁用和空 operations
- [x] 6.2 实现功能授权新增/删除/按角色批量替换，验证具体操作、`*`、重复授权、操作不在目录、禁用功能拒绝新增
- [x] 6.3 实现菜单 CRUD/树查询/移动/软删，验证父节点同系统、成环拒绝、有子节点拒绝删除和 `type` 规则
- [x] 6.4 实现授权预览服务，验证主体、允许的 `functionCode + operationCode` 集合、过滤后的菜单树、跨系统隔离和归档用户

## 7. 管理端接口与文档

- [x] 7.1 在 `sso-server` 的 `admin.permission` 包增加权限系统、角色、用户角色、功能、授权、菜单和预览接口，验证 MockMvc 正常路径测试
- [x] 7.2 接入现有 `X-Admin-Token` 保护和 `@JsonLongString`，验证 401/503、雪花 ID 字符串序列化和字段级错误响应
- [x] 7.3 编写 `docs/permission-system.md`，包含数据模型、subject 格式、code 规则、`*` 语义和 API 示例；验证文档示例与实现一致
- [x] 7.4 增加端到端管理接口测试：创建权限系统→功能→授权→角色→用户角色→预览，验证操作集合和菜单结果

## 8. 应用实例绑定

- [x] 8.1 扩展应用实例 Entity/Record/Repository 的 `systemId`，验证应用实例 Repository 测试覆盖读写和空绑定
- [x] 8.2 扩展应用实例创建/更新/列表/详情接口的 `systemId` 校验，验证合法绑定、内置系统拒绝、禁用/不存在系统拒绝和清除绑定
- [x] 8.3 在权限系统删除编排中加入应用绑定检查，验证有应用绑定时拒绝删除
- [x] 8.4 验证未绑定应用的公开授权和登录仍可用，业务权限按无权限处理

## 9. 集成验证

- [x] 9.1 运行 `mvn -q verify`，修复 Checkstyle、Javadoc、ArchUnit 和测试失败
- [x] 9.2 运行权限系统全流程、应用绑定和 schema seed 集成测试，验证全部通过
- [x] 9.3 使用全新 MySQL 库启动，验证内置系统存在、重复启动不重复、公开授权与登录不受影响
- [x] 9.4 更新 `docs/permission-system.md` 的最终接口与限制说明，验证文档与代码一致

## 10. 管理端「权限系统」页面

- [x] 10.1 在 `frontend/admin/src/api.js` 增加权限系统、角色、功能资源、授权、菜单和预览 API 客户端，全部使用主键路径；验证 `npm run build:admin` 通过
- [x] 10.2 新增 `PermissionSystemsPage.vue`：授权管理下提供“权限系统”列表，支持创建、编辑、启停、删除和“进入管理”；验证列表展示内置与 demo 权限系统
- [x] 10.3 新增 `PermissionSystemDetailPage.vue`：路径为 `/authorization/permission-systems/{systemId}`，提供角色、功能资源、菜单、授权和预览标签页；验证 demo 角色、功能资源、授权和菜单
- [x] 10.4 更新 `router/index.js`、`menu.js` 与 `AdminSidebar.vue`，把“权限系统”设为 ready，并让详情路由继续高亮该菜单；验证侧栏不再显示“规划中”
- [x] 10.5 详情页 URL 使用路径 `systemId` 和查询 `tab`、`userId` 主键，刷新后还原选择；授权标签页展示全部授权并支持主体类型筛选和关键字搜索，验证刷新后能恢复对应系统/标签页/用户
- [x] 10.6 预览使用 `GET /permission-systems/{systemId}/preview/users/{userId}`；验证选择用户后返回主体、操作和可见菜单
- [x] 10.7 重新构建管理端静态资源并重启应用；验证 `/frontend/admin/#/authorization/permission-systems` 和详情页可进入且管理端令牌门禁正常

## Workflow follow-up

- 评审通过并完成验证后归档本 change。
- 后续独立变更：内置权限系统的功能/操作/菜单 seed，以及管理端从静态菜单切换到 `authz_menu`。
- 后续独立变更：数据权限、字段/列级权限和对外权限校验 API。

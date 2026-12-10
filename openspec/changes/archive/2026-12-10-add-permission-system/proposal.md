# Proposal

## Why

identity-hub 目前只有认证、用户与组织管理，没有授权模型；管理端需要可操作的「权限系统」页面，而不是占位页。外部应用接入后需要一套可共享、可对外表达、可分应用隔离的权限系统，而 auth-rbac 的单授权域模型无法直接承载多权限系统。现在先在单租户内建立权限系统基线，为后续数据权限、应用授权和管理端权限接管提供稳定模型。

## What Changes

- 新增 6 张授权表：`authz_permission_system`、`authz_role`、`authz_user_role`、`authz_function`、`authz_function_grant`、`authz_menu`。
- 权限系统是顶层授权域；内置权限系统 `identity-hub` 由宿主固定使用，外部应用通过 `application_plugin_instance.system_id` 绑定到自建权限系统。
- 角色、功能资源、菜单、授权行全部带 `system_id`；`authz_user_role` 和 `authz_function_grant` 冗余 `system_id` 以便查询，写入时校验一致性。
- 统一 code 规则：不可包含 `:`，角色/功能/权限系统 code 不可变、不可复用；`dept_code`、`employee_no` 作为主体 code 使用时由授权侧校验。
- 主体表达式改为 `systemCode:TYPE:code[:code]`，支持 `USER`、`ROLE`、`DEPT`、`RELATIONDEPT`、`DEPT_ROLE`。
- 功能资源扁平化，操作码为 `read`/`create`/`update`/`archive` 等，存放在 `authz_function.operations`；授权行以 `function_id + operation_code + subject` 为单位，`operation_code='*'` 表示该功能下所有操作。
- 菜单用 `authz_menu` 层级模型，通过 `function_id + operation_code` 判断可见性；菜单不单独维护权限值。
- 管理端提供权限系统、角色、功能资源、功能授权、菜单树的基础管理接口；内置权限系统只 seed 系统行，不 seed 权限点。
- 管理端新增「权限系统」入口：先展示权限系统列表，再从列表进入单个权限系统的管理页；管理页提供角色、功能资源、菜单、授权和预览标签页。单个系统的主键放在路径 `/authorization/permission-systems/{systemId}`，标签页和预览用户选择使用 `tab`、`userId` 等主键查询，不使用 code 作为查询键。
- **BREAKING**：`application_plugin_instance` 增加 `system_id`，应用实例管理接口的列表/详情/创建/更新需要接受或返回该字段；未绑定的应用没有业务权限。

## Capabilities

### New Capabilities

- `permission-system`: 权限系统、角色、功能资源、功能授权、菜单、主体表达式与 code 规则，以及应用实例绑定权限系统的授权侧语义。

### Modified Capabilities

- `application-plugin-instance-management`: 应用实例管理新增权限系统绑定字段与校验；列表/详情返回绑定，创建/更新可设置或清除绑定。
- `admin-console`: 授权管理下新增「权限系统」列表页和单系统管理页；占位页行为继续覆盖仍规划中的能力。

## Impact

- 数据库：`relation/sql/schema.sql` 新增 6 张表，`application_plugin_instance` 增加 `system_id`；`data.sql` 新增内置权限系统种子。
- 代码：新增授权模块/包（实体、Mapper、Repository、Service、管理接口）；`application` 模块扩展实例字段与绑定校验；管理端前端新增 `PermissionSystemsPage`、`PermissionSystemDetailPage` 并重新构建静态资源。
- 接口：`/api/admin/v1/permission-systems`、`/roles`、`/functions`、`/grants`、`/menus` 等基础管理接口；应用实例管理接口增加 `systemId`；预览新增按 `userId` 查询。
- 非目标：数据权限、字段/列级权限、对外权限校验 API、管理端权限接管、租户、动态前端菜单改造。
- 测试：schema 约束、code/subject codec、`*` 授权、跨系统一致性、应用绑定、菜单树过滤、管理端页面构建与主键查询。

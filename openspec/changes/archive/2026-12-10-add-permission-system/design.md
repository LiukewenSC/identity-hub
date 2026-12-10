# Design

## Context

identity-hub 当前是单租户系统，已有 `ud_user`、`ud_user_credential`、`ud_dept`、`ud_user_dept` 和 `application_plugin_instance`。数据库基线要求所有表使用雪花 `BIGINT` 主键、毫秒 `BIGINT` 审计时间、无数据库外键，并由中央 `schema.sql` / `data.sql` 初始化。管理端目前使用静态 `X-Admin-Token`，尚无用户级权限。

本设计参考 auth-rbac 的主体模型（用户、角色、部门、`DEPT_ROLE`、`RELATIONDEPT`），但把单授权域改成多权限系统：权限系统是顶层授权域，角色、功能、授权、菜单都按权限系统隔离；identity-hub 自身使用内置权限系统，外部应用绑定到自建权限系统。See proposal.md for motivation and specs/permission-system/spec.md for requirements.

## Goals / Non-Goals

**Goals:**

- 建立单租户下的多权限系统 RBAC 基线，支持角色、扁平功能资源、操作级授权和层级菜单。
- 复用现有用户/部门身份，不复制 `ud_*` 表。
- 用稳定 code 表达主体和功能，避免雪花 ID 进入权限串和对外接口。
- 为后续数据权限、应用访问授权和管理端权限接管留下稳定扩展点。

**Non-Goals:**

- 不实现租户隔离、数据权限、字段/列级权限、对外权限校验 API。
- 管理端只新增权限配置页面，不把静态 `X-Admin-Token` 切换为用户级权限，也不做动态侧栏接管。
- 不 seed 内置权限系统的功能、操作和菜单数据；本次只 seed 内置系统行。

## Decisions

### 1. 权限系统是单租户下的顶层授权域

不新增 `tenant` 或 `business_system` 表。`authz_permission_system` 直接作为授权域，其他授权表用 `system_id` 指向它。内置系统 `code=identity-hub`、`builtin=1`，宿主固定使用；外部应用只能绑定非内置系统。

**Alternatives considered:** 引入租户/业务系统层级。当前明确单租户，过早加一层会让所有唯一键和 API 多一个维度；后续真正做租户时再单独设计。

### 2. 用户和部门继续由 `user-directory` 拥有

权限模块只引用 `ud_user.id`、`ud_user.employee_no`、`ud_dept.id`、`ud_dept.dept_code`，不新建用户/部门表，也不直接写 `ud_*`。权限模块依赖 `user-directory` 的公共查询接口；需要补充一个只读的部门查询能力（按 code 查部门、查用户部门、展开严格上级链），仍由 `user-directory` 实现。

**Alternatives considered:** 权限模块自己复制用户/部门快照。会带来同步和一致性问题，且违反 `user-directory` 的数据所有权。

### 3. 主体表达式使用稳定 code

主体格式固定为 `<systemCode>:<TYPE>:<code>[:<code>]`：

- `USER:<employee_no>`
- `ROLE:<role_code>`
- `DEPT:<dept_code>`
- `RELATIONDEPT:<dept_code>`
- `DEPT_ROLE:<dept_code>:<role_code>`

第一段是权限系统 code，必须与授权行的 `system_id` 一致。`employee_no`、`dept_code`、角色 code 都是稳定、不可变、不可复用的业务标识。主体串存 `VARCHAR(255)`。

**Why not snowflake IDs:** 长度本身不是问题（最长约 50 字符），但雪花 ID 不可读、跨环境不稳定、对外接口需要额外映射。code 版可读、可复制、可对外，且和 `user-directory` 的对外身份键一致。

**Why not typed subject columns:** `DEPT_ROLE` 需要两个 code，类型化列要多列或子表；未来加岗位等维度还要改表。字符串主体保留 auth-rbac 的扩展性，代价是写入校验和删除清理，用不可变 code + 禁用/软删控制。

### 4. 所有授权表带 `system_id`，冗余列由服务层校验

`authz_role`、`authz_user_role`、`authz_function`、`authz_function_grant`、`authz_menu` 都有 `system_id`。`authz_user_role.system_id` 和 `authz_function_grant.system_id` 是冗余列，用于按权限系统直接查询，写入时必须等于角色/功能的 `system_id`。

不使用数据库外键；跨系统引用、主体存在性、父菜单同系统等一致性全部在服务层校验，并在同一事务内写入。

**Trade-off:** 冗余列可能漂移。用统一的校验器和集成测试兜底；唯一键都包含 `system_id`，至少能防止同系统内重复。

### 5. 功能资源扁平化，操作用 JSON 目录

`authz_function` 是扁平资源，没有 `parent_id`。每个功能有系统内唯一 `code`，`operations` 是操作目录 JSON；功能用 `enabled` 停用、用 `deleted` 软删：

```json
[
  {"code":"read","name":"查看","endpoint":"GET /api/admin/v1/users"},
  {"code":"create","name":"新建"}
]
```

操作目录只用于管理端渲染和写入校验；授权行只存 `operation_code`。`endpoint` 是可选的宿主匹配信息，权限身份是 `function_id + operation_code`，不是 URL。

**Alternatives considered:** 保留 auth-rbac 的功能树。功能树把菜单和授权耦合在一起，多应用共享权限系统时菜单会混进权限数据；数据权限以后也不容易复用。另建 `authz_function_operation` 表更关系化，但操作目前只是元数据，JSON 足够；如果以后需要操作级审计/查询，再拆表，授权模型不变。

### 6. 授权行以 function + operation + subject 为单位

`authz_function_grant` 唯一键是 `(system_id, function_id, operation_code, subject)`。`operation_code` 必须是功能 operations 中的 code，或 `*`。`*` 表示该功能下所有操作；它不写进 operations 目录，只作为授权通配符。

授予具体操作和授予 `*` 是两种显式选择；管理端可以按功能展示“全选”并落成一条 `*`，减少授权行数量。

**Alternatives considered:** 资源级授权表（只存 function_id）会让“部分操作”无法表达；把 `*` 展开成多条授权行会让授权数量膨胀。当前折中最简单。

### 7. 菜单层级化，通过功能操作推导可见性

`authz_menu` 使用 `parent_id` 形成单棵菜单树，`type` 为 `DIRECTORY` / `MENU` / `BUTTON` / `EXTERNAL`。菜单通过 `function_id + operation_code` 关联授权：

- 目录：`function_id` 为空，子节点可见时目录可见。
- 菜单：通常关联 `read`；也允许空或 `*`。
- 按钮：关联具体操作。
- `operation_code='*'` 或空：该功能下任意授权即可见。
- `hidden=1` 只影响侧栏展示，不影响路由和 API 授权。

菜单不单独建权限值，也不建 `authz_menu_grant`。管理端可以按菜单树勾选，但落库仍然是 function+operation 授权；菜单树只是授权编辑视图和渲染视图。

**Why not menu-specific permission:** 两套授权源会出现“菜单给了但 API 没给”或“API 给了但菜单没给”的不一致；菜单调整还会影响授权值。菜单是 UI，功能是授权，保持单一授权源。

### 8. 内置权限系统只 seed 系统行

`data.sql` 只写入 `code=identity-hub`、`builtin=1` 的权限系统行，使用固定 ID 区段。内置功能、操作和菜单数据不在本次 seed；管理端仍使用现有静态菜单和 `X-Admin-Token`。后续管理端接入用户登录后，再补内置功能/菜单数据并启用过滤。

**Why:** 本次目标是模型和基础管理能力；把内置权限点和前端菜单一次性灌进去会扩大变更范围，且当前管理端还没有用户级身份。

### 9. 应用实例通过 `system_id` 绑定权限系统

`application_plugin_instance` 增加可空 `system_id`。外部应用最多绑定一个非内置、未禁用的权限系统；未绑定表示没有业务权限，但公开授权和登录仍可用。应用绑定变更不影响实例标识、插件标识和实例键。identity-hub 自己不在 `application_plugin_instance` 建行，宿主按 `builtin=1` 解析内置系统。

**Alternatives considered:** 独立绑定表 `authz_application_binding`。当前“应用 = 应用插件实例”且一个应用一个权限系统，列最简单；如果以后出现逻辑应用或一个应用多权限系统，再迁移到绑定表。

### 10. 模块与持久化边界

新增授权模块（建议 `permission-system`，包名 `com.cu.sso.permission`），对外暴露查询/管理接口，内部包含 Entity、Mapper、Repository。`sso-server` 的 `admin.permission` 包提供管理端 Controller，并负责编排应用实例绑定检查。

依赖方向：

- `permission-system` 依赖 `user-directory` 的公共查询接口和 `core` 的 JSON/错误能力。
- `permission-system` 不依赖 `sso-server`、应用插件或具体协议。
- `sso-server` 依赖 `permission-system`，在应用实例创建/更新时校验 `systemId`，在删除权限系统时检查应用绑定。
- Entity/Mapper 只出现在 `permission-system` 的 internal 包；Controller/Service 不直接引用 Entity。

### 11. 管理接口与授权预览

所有新接口位于 `/api/admin/v1/permission-systems/**`，复用现有 `X-Admin-Token` 过滤器和 `ApiResult`。ID 使用 `@JsonLongString` 序列化为字符串。

主要接口：

- 权限系统：列表、详情、创建、修改名称/描述/启用状态、删除。
- 角色：列表、创建、修改名称/描述/启用状态、删除（有授权引用时拒绝物理删除）。
- 用户角色：按用户查询、批量替换某用户在某系统的角色。
- 功能：列表、创建、修改名称/描述/操作目录/启用状态、软删。
- 授权：按功能或角色查询、单条新增/删除、按角色批量替换其授权集合。
- 菜单：列表/树、创建、修改、移动、软删。
- 预览：`GET /api/admin/v1/permission-systems/{systemId}/preview?employeeNo=...` 返回用户主体、允许的 `functionCode + operationCode` 集合和过滤后的菜单树。

预览使用与正式授权相同的判定逻辑；当前没有用户登录态，所以用 `employeeNo` 显式指定用户，仅管理面可用。

### 12. 生命周期：禁用/软删，code 不复用

- 权限系统：可禁用；内置不可禁用/删除；删除前检查应用绑定、角色、功能、授权、菜单。
- 角色：可禁用；有授权引用时拒绝物理删除，管理员改为禁用。
- 功能：`deleted=1` 软删；关联菜单不可见，已有授权保留但不生效。
- 菜单：软删；有子节点时拒绝删除。
- 所有 code 一旦使用不可复用；唯一键保留已禁用/软删行，防止新主体继承旧授权。

### 13. 性能与缓存

第一版直接查库：一个权限系统的角色、功能、菜单和授权数据量很小；预览/菜单过滤一次加载后在内存计算。后续如果成为热点，使用现有 `Cache` 抽象按 `systemId + 版本号` 缓存功能目录、菜单和授权，写入时递增版本。

### 14. 权限系统列表与单系统管理页

管理端授权管理下提供「权限系统」菜单，列表页 `/authorization/permission-systems` 展示全部权限系统并支持创建、编辑、启停和删除；点击“进入管理”后跳到 `/authorization/permission-systems/{systemId}`。管理页标签页顺序为角色、功能资源、菜单、授权、预览；`systemId` 放在路径，`tab`、`userId` 放在查询参数。授权标签页展示当前系统全部授权，支持主体类型筛选和关键字搜索；主体通过角色、用户、机构、上级机构、机构 + 角色主键选择器构建表达式，避免让管理员手工输入 code。

**Why:** 先展示权限系统列表可以把“权限系统是顶层授权域”这一概念放在入口处；进入单个系统后再管理角色和资源，路径语义也更清晰。功能资源与菜单相邻，因为菜单可见性由功能资源和操作码推导。

### 15. 管理端查询使用主键

页面查询和 URL 状态使用 `systemId`、`userId` 等主键；`code` 只用于展示和创建/编辑输入。**Why not code:** code 是稳定标识但更适合创建/展示；页面切换、刷新恢复和接口路径使用主键，和现有组织/人员、应用实例页面保持一致。

### 16. 预览按用户主键查询

管理端预览使用 `GET /permission-systems/{systemId}/preview/users/{userId}`，以用户主键查询；原有按 `employeeNo` 的预览继续保留给协议/外部场景。页面只使用主键接口，避免把 `employeeNo` 当作查询键。

## Risks / Trade-offs

- **[主体字符串完整性]** code 不可变、不可复用，但删除/禁用仍需人工策略 → 用唯一键保留行、物理删除前检查授权引用、统一 subject codec 校验。
- **[operations JSON 不便关系查询]** 操作目录不能直接 join 查询 → 目前只用于渲染/校验；需要操作级审计或统计时再拆 `authz_function_operation` 表。
- **[冗余 `system_id` 漂移]** → 所有写入走同一服务校验；集成测试覆盖跨系统写入拒绝。
- **[菜单可见性依赖 read 授权]** 只授予 `create` 的用户看不到 `read` 菜单 → 管理端勾选非 `read` 操作时自动补 `read` 或提示；预览接口可用于核对。
- **[`*` 授权过宽]** → 管理端明确显示“全部操作”，后续加审计；模型暂不支持 deny。
- **[主体 code 含冒号]** 现有 `employee_no`/`dept_code` 若有 `:` 无法构造主体 → 授权侧写入拒绝；开发库直接校验/重建。
- **[单租户假设]** 未来做租户需要给授权表和 `ud_*` 增加租户维度 → 单独立项，不在本次预留空列。
- **[管理端仍是静态令牌]** 用户级权限尚未接管管理端 → 本次只提供模型、管理接口和预览，实际拦截在后续变更。

## Migration Plan

- 开发阶段直接修改中央 `schema.sql`：新增 6 张表，`application_plugin_instance` 增加 `system_id`，重建开发数据库。
- `data.sql` 写入内置权限系统行；不写角色、功能、菜单。
- 现有应用实例默认 `system_id=NULL`；需要业务权限的外部应用在权限系统创建后手动绑定。
- 无历史权限数据需要迁移；回滚即删除新表/列并重建开发库。
- 生产前按数据库基线轮换本地种子凭据；本变更不新增敏感配置。

## Open Questions

- 内置权限系统的功能、操作和菜单 seed 具体清单，以及管理端何时从静态菜单切换到 `authz_menu`，可以在后续独立变更中确定。
- 数据权限的 `data_id` 类型（`BIGINT` 或 `VARCHAR`）和字段权限模型，留给数据权限变更。
- 操作目录是否长期保留 JSON，取决于后续是否需要操作级审计/统计。

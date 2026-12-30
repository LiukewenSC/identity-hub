# permission-system Specification

## Purpose

定义 identity-hub 的多权限系统 RBAC 基线：权限系统、角色、用户角色、扁平功能资源、功能授权、层级菜单、主体表达式与 code 规则，以及应用实例绑定权限系统的授权侧语义。

## Requirements

### Requirement: 权限系统必须是独立授权域

系统 SHALL 以 `authz_permission_system` 表示顶层授权域。每个权限系统 MUST 拥有全局唯一且不可变的 `code`，并支持启用/禁用；禁用后其下角色、功能授权和菜单 MUST NOT 生效。

#### Scenario: 创建自定义权限系统

- **WHEN** 管理员创建 `code=hr`、名称为“人力资源”的权限系统
- **THEN** 系统 MUST 持久化该权限系统并返回其 `id`、`code`、名称和启用状态

#### Scenario: 重复权限系统 code

- **WHEN** 管理员创建已存在的权限系统 code
- **THEN** 系统 MUST 拒绝创建
- **AND** MUST NOT 改变已有权限系统

#### Scenario: 修改权限系统 code

- **WHEN** 更新请求试图修改已创建权限系统的 code
- **THEN** 系统 MUST 拒绝修改
- **AND** 原 code MUST 保持不变

#### Scenario: 禁用权限系统

- **WHEN** 权限系统被禁用
- **THEN** 该系统下的角色、功能授权和菜单 MUST NOT 参与授权判定
- **AND** 绑定该系统的应用 MUST 按无权限处理

### Requirement: 内置权限系统必须受保护

系统 SHALL 初始化唯一的内置权限系统，`code=identity-hub` 且 `builtin=1`。内置系统 MUST NOT 被删除、禁用或修改 code；外部应用 MUST NOT 绑定内置系统；宿主 MUST 固定使用内置系统承载自身管理端授权。

#### Scenario: 初始化内置系统

- **WHEN** 应用连接全新数据库并启动
- **THEN** 系统 MUST 写入且仅写入一个 `builtin=1` 的权限系统
- **AND** 其 code MUST 为 `identity-hub`

#### Scenario: 删除或禁用内置系统

- **WHEN** 管理员尝试删除或禁用内置权限系统
- **THEN** 系统 MUST 拒绝操作

#### Scenario: 外部应用绑定内置系统

- **WHEN** 管理员把外部应用绑定到内置权限系统
- **THEN** 系统 MUST 拒绝绑定

#### Scenario: 宿主解析内置系统

- **WHEN** identity-hub 管理端需要校验自身权限
- **THEN** 宿主 MUST 按 `builtin=1` 解析内置系统
- **AND** MUST NOT 依赖应用实例行

### Requirement: 所有授权数据必须带权限系统维度

`authz_role`、`authz_user_role`、`authz_function`、`authz_function_grant`、`authz_menu` MUST 包含 `system_id`。授权行、用户角色和菜单引用的功能 MUST 与所在权限系统一致；跨系统引用 MUST 被拒绝。

#### Scenario: 跨系统角色授权

- **WHEN** 在权限系统 A 的授权行中写入权限系统 B 的角色 code
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 用户角色系统不一致

- **WHEN** `authz_user_role.system_id` 与角色的 `system_id` 不一致
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 授权行与功能系统不一致

- **WHEN** `authz_function_grant.system_id` 与功能的 `system_id` 不一致
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 菜单引用跨系统功能

- **WHEN** `authz_menu.system_id` 与其 `function_id` 所属系统不一致
- **THEN** 系统 MUST 拒绝写入

### Requirement: 统一 code 规则

所有授权 code（权限系统、角色、功能、菜单）MUST 匹配 `^[A-Za-z0-9](?:[A-Za-z0-9._-]{0,62}[A-Za-z0-9])?$`，MUST NOT 包含 `:`。code MUST 在作用域内唯一、创建后不可修改、不可复用；`dept_code` 和 `employee_no` 作为主体 code 使用时 MUST 满足同一字符规则。

#### Scenario: 合法 code

- **WHEN** 管理员提交 `hr-system`、`platform-admin`、`admin.user.read` 或 `accounts.org-users`
- **THEN** 系统 MUST 接受这些 code

#### Scenario: code 包含冒号

- **WHEN** 任意授权 code 包含 `:`
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 同一系统内角色 code 重复

- **WHEN** 同一权限系统内创建两个相同 code 的角色
- **THEN** 系统 MUST 拒绝第二个角色

#### Scenario: 不同系统复用角色 code

- **WHEN** 两个权限系统分别创建 code 为 `admin` 的角色
- **THEN** 系统 MUST 允许

#### Scenario: 修改已创建 code

- **WHEN** 更新请求试图修改角色、功能、菜单或权限系统的 code
- **THEN** 系统 MUST 拒绝修改

#### Scenario: 禁用后复用 code

- **WHEN** 角色、功能、菜单或权限系统被禁用或软删后再次使用同一 code
- **THEN** 系统 MUST 拒绝

#### Scenario: 主体 code 包含冒号

- **WHEN** `dept_code` 或 `employee_no` 包含 `:`
- **THEN** 系统 MUST 拒绝用其构造主体表达式
- **AND** MUST NOT 写入授权行

### Requirement: 主体表达式必须使用稳定 code

主体表达式 MUST 以类型打头：第一段恒为 TYPE（`USER`/`ROLE`/`DEPT`/`RELATIONDEPT`/`DEPT_ROLE`）。`USER`、`DEPT`、`RELATIONDEPT` MUST 只带自身 code（`USER:<employee_no>`、`DEPT:<dept_code>`、`RELATIONDEPT:<dept_code>`），MUST NOT 带系统段；`ROLE` MUST 为 `<systemCode>:<roleCode>`、`DEPT_ROLE` MUST 为 `<dept_code>:<systemCode>:<roleCode>`——系统 code 与角色 code 相邻成对出现。ROLE 与 DEPT_ROLE 的系统段 MUST 与授权行所在权限系统一致，角色 code MUST 属于同一系统。旧格式（系统段在前）字符串 MUST NOT 被接受。**BREAKING**

#### Scenario: 解析合法主体

- **WHEN** 系统解析 `ROLE:identity-hub:platform-admin` 或 `DEPT_ROLE:D001:identity-hub:platform-admin`
- **THEN** MUST 得到正确的类型和 code 段

#### Scenario: 系统前缀不匹配

- **WHEN** 授权行所在系统为 `hr`，主体系统段为 `identity-hub`
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 用户与部门主体不带系统段

- **WHEN** 系统解析 `USER:E0001` 或 `DEPT:D001`
- **THEN** MUST 得到类型与单个 code 段且无系统段
- **AND** 同一字符串在不同权限系统的授权行中 MUST 按行所属系统各自校验引用存在性

#### Scenario: 跨系统角色 code

- **WHEN** 授权行所在系统为 `hr`，主体引用只存在于 `crm` 的角色 code
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 未知主体类型

- **WHEN** 主体表达式使用未知 TYPE
- **THEN** 系统 MUST 拒绝解析和写入

#### Scenario: 段数错误

- **WHEN** 主体表达式的 code 段数与 TYPE 不匹配
- **THEN** 系统 MUST 拒绝解析和写入

#### Scenario: DEPT_ROLE 顺序固定

- **WHEN** 系统解析 `DEPT_ROLE:D001:hr:admin`
- **THEN** 第一个 code 段 MUST 为部门 code
- **AND** 第二个 code 段 MUST 为系统 code
- **AND** 第三个 code 段 MUST 为角色 code

### Requirement: 主体引用必须存在且可用

授权行主体 MUST 引用存在的用户、部门或角色。用户 MUST 未归档，部门 MUST 未归档，角色 MUST 属于同一权限系统且未禁用；不存在的 code MUST 被拒绝。

#### Scenario: 未知工号

- **WHEN** 授权行主体使用不存在的 `employee_no`
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 未知部门 code

- **WHEN** 授权行主体使用不存在的 `dept_code`
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 角色不存在

- **WHEN** 授权行主体使用当前权限系统不存在的角色 code
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 归档用户

- **WHEN** 授权行主体引用已归档用户
- **THEN** 系统 MUST 拒绝新增授权

#### Scenario: 归档部门

- **WHEN** 授权行主体引用已归档部门
- **THEN** 系统 MUST 拒绝新增授权

#### Scenario: 禁用角色

- **WHEN** 授权行主体引用已禁用角色
- **THEN** 系统 MUST 拒绝新增授权

### Requirement: 角色必须按权限系统隔离

`authz_role` MUST 属于一个权限系统并拥有系统内唯一的 `code`。同一用户 MAY 在不同权限系统拥有不同角色；角色 MUST 支持启用/禁用，禁用角色 MUST NOT 贡献主体；角色 code MUST NOT 被修改或复用。

#### Scenario: 不同系统同名角色

- **WHEN** 系统 A 和系统 B 分别存在 code 为 `admin` 的角色
- **THEN** 两者 MUST 独立存在
- **AND** 授权 MUST NOT 跨系统串用

#### Scenario: 用户跨系统角色

- **WHEN** 同一用户在系统 A 有 `admin`、在系统 B 有 `viewer`
- **THEN** 两个系统的授权 MUST 分别按各自角色计算

#### Scenario: 禁用角色

- **WHEN** 角色被禁用
- **THEN** 该角色 MUST NOT 贡献任何主体
- **AND** 已有授权行 MUST 保留但不得生效

#### Scenario: 修改角色 code

- **WHEN** 更新请求试图修改角色 code
- **THEN** 系统 MUST 拒绝

#### Scenario: 删除被授权引用的角色

- **WHEN** 角色仍被 `authz_function_grant.subject` 或任一应用的准入行引用
- **THEN** 系统 MUST 拒绝物理删除
- **AND** 管理员 MAY 改为禁用

### Requirement: 用户角色关系必须校验系统一致

`authz_user_role` MUST 记录 `system_id`、`user_id` 和 `role_id`。`system_id` MUST 与角色一致；同一用户在同一系统同一角色 MUST 至多一条；归档用户 MUST NOT 新增角色关系。

#### Scenario: 分配角色

- **WHEN** 管理员把系统 A 的角色分配给用户
- **THEN** 系统 MUST 写入一条 `authz_user_role`
- **AND** 其 `system_id` MUST 等于角色的 `system_id`

#### Scenario: 重复分配

- **WHEN** 同一用户在同一系统被重复分配同一角色
- **THEN** 系统 MUST 拒绝第二条记录

#### Scenario: 系统不一致

- **WHEN** 写入的 `authz_user_role.system_id` 与角色不一致
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 归档用户

- **WHEN** 管理员给已归档用户新增角色
- **THEN** 系统 MUST 拒绝

### Requirement: 功能资源必须扁平且按系统隔离

`authz_function` MUST 表示扁平功能资源，MUST NOT 有父子层级。每个功能 MUST 有系统内唯一 `code`；`operations` MUST 是操作码数组，操作码 MUST 满足统一 code 规则且在功能内唯一。功能 MUST 支持启用/禁用，禁用功能 MUST NOT 贡献任何操作权限。

#### Scenario: 创建功能与操作

- **WHEN** 管理员创建 `code=user`、操作包含 `read` 和 `create` 的功能
- **THEN** 系统 MUST 持久化该功能并可返回操作目录

#### Scenario: 功能 code 重复

- **WHEN** 同一权限系统内创建重复的功能 code
- **THEN** 系统 MUST 拒绝第二个功能

#### Scenario: 操作码重复

- **WHEN** 同一功能的 operations 包含重复操作码
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 非法操作码

- **WHEN** operations 中的操作码包含 `:` 或不满足 code 规则
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 空 operations

- **WHEN** 管理员创建没有 operations 的功能
- **THEN** 系统 MUST 允许
- **AND** 该功能只能使用 `*` 授权

#### Scenario: 禁用功能

- **WHEN** 功能被禁用
- **THEN** 该功能下所有操作 MUST NOT 参与授权判定

#### Scenario: 修改功能 code

- **WHEN** 更新请求试图修改功能 code
- **THEN** 系统 MUST 拒绝

### Requirement: 功能授权必须按 function + operation + subject 存储

`authz_function_grant` MUST 以 `function_id + operation_code + subject` 为一条授权。`operation_code` MUST 为功能 operations 中的 code 或 `*`；`*` MUST 表示该功能下所有操作；授权行 MUST 与功能同系统；同一三元组 MUST 至多一条。`subject` MUST 使用类型打头的主体表达式（见“主体表达式必须使用稳定 code”）。

#### Scenario: 授予具体操作

- **WHEN** 管理员把 `user.read` 授予 `ROLE:identity-hub:platform-admin`
- **THEN** 系统 MUST 写入一条 `function_id=user`、`operation_code=read` 的授权

#### Scenario: 授予所有操作

- **WHEN** 管理员把 `user.*` 授予某个角色
- **THEN** 系统 MUST 写入 `operation_code=*`
- **AND** 该角色 MUST 拥有 user 下所有操作

#### Scenario: 重复授权

- **WHEN** 同一系统、同一功能、同一操作码和同一主体被重复授权
- **THEN** 系统 MUST 拒绝第二条记录

#### Scenario: 操作不在功能目录

- **WHEN** 授权行使用功能 operations 中不存在的操作码
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 跨系统功能

- **WHEN** 授权行的 `system_id` 与 `function_id` 所属系统不一致
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 禁用功能上新增授权

- **WHEN** 管理员尝试在已禁用功能上新增授权
- **THEN** 系统 MUST 拒绝新增
- **AND** 已存在的授权 MUST 保留但不生效

### Requirement: 菜单必须使用层级模型

`authz_menu` MUST 使用 `parent_id` 形成单棵菜单树。每个菜单 MUST 有系统内唯一 `code`、`name` 和 `type`；`type` MUST 为 `DIRECTORY`、`MENU`、`BUTTON` 或 `EXTERNAL`；父节点 MUST 同系统，MUST 阻止成环；存在子节点的菜单 MUST NOT 被直接删除。

#### Scenario: 创建目录、菜单和按钮

- **WHEN** 管理员依次创建目录、菜单和按钮节点
- **THEN** 系统 MUST 按 `parent_id` 形成树

#### Scenario: 菜单 code 重复

- **WHEN** 同一权限系统内创建重复的菜单 code
- **THEN** 系统 MUST 拒绝第二个菜单

#### Scenario: 父节点跨系统

- **WHEN** 菜单的 `parent_id` 指向其他权限系统的菜单
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 菜单成环

- **WHEN** 管理员把菜单移动到自身或其后代下
- **THEN** 系统 MUST 拒绝移动

#### Scenario: 删除有子节点的菜单

- **WHEN** 管理员删除仍有子节点的菜单
- **THEN** 系统 MUST 拒绝删除

### Requirement: 菜单必须关联功能操作而不是独立权限值

菜单和按钮 MAY 通过 `function_id + operation_code` 关联功能；目录 MUST 不关联功能；`operation_code` MUST 为功能 operations 中的 code、`*` 或空；菜单 code MUST NOT 作为授权主体；系统 MUST NOT 提供菜单级授权表。

#### Scenario: 菜单关联查看操作

- **WHEN** 管理员把“组织与人员”菜单关联到 `user` 的 `read` 操作
- **THEN** 该菜单的可见性 MUST 由 `user.read` 授权推导

#### Scenario: 按钮关联操作

- **WHEN** 管理员把“新建用户”按钮关联到 `user.create`
- **THEN** 按钮可见性 MUST 由 `user.create` 授权推导

#### Scenario: 目录不关联功能

- **WHEN** 管理员把目录节点设置 `function_id`
- **THEN** 系统 MUST 拒绝

#### Scenario: 操作不在功能目录

- **WHEN** 菜单关联的操作码不在功能 operations 中
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 菜单使用任意授权

- **WHEN** 菜单的 `operation_code` 为 `*` 或空
- **THEN** 只要用户在该功能下拥有任意操作或 `*` 授权，菜单 MUST 可见

#### Scenario: 菜单 code 不参与授权

- **WHEN** 授权行试图使用菜单 code 作为功能或操作
- **THEN** 系统 MUST 拒绝

### Requirement: 菜单可见性必须由功能授权推导

系统 SHALL 按用户主体和功能授权过滤菜单树。目录 MUST 在至少一个子节点可见时可见；菜单和按钮 MUST 在拥有对应 `operation_code` 或 `*` 授权时可见；`hidden` MUST 只影响展示，不影响路由或授权；禁用功能 MUST 使关联菜单不可见。

#### Scenario: 拥有查看授权

- **WHEN** 用户拥有 `user.read` 或 `user.*`
- **THEN** 关联 `user.read` 的菜单 MUST 可见

#### Scenario: 只有新建授权

- **WHEN** 用户只有 `user.create`，没有 `user.read` 或 `user.*`
- **THEN** 关联 `user.read` 的菜单 MUST NOT 可见

#### Scenario: 任意授权菜单

- **WHEN** 菜单的 `operation_code` 为 `*`，用户拥有 `user.update`
- **THEN** 该菜单 MUST 可见

#### Scenario: 目录无可见子节点

- **WHEN** 目录下所有子节点均不可见
- **THEN** 目录 MUST 不可见

#### Scenario: 隐藏菜单

- **WHEN** 菜单的 `hidden=1` 且用户拥有对应授权
- **THEN** 菜单 MUST 不出现在侧栏
- **AND** 路由和 API 授权 MUST 保持可用

#### Scenario: 禁用功能

- **WHEN** 菜单关联的功能被禁用
- **THEN** 该菜单 MUST NOT 可见

### Requirement: 权限系统删除和禁用必须检查引用

删除权限系统前 MUST 检查应用绑定、角色、功能、授权和菜单；存在引用时 MUST 拒绝删除。内置系统 MUST NOT 删除或禁用；禁用权限系统 MUST 使其下应用业务权限失败关闭。

#### Scenario: 存在应用绑定

- **WHEN** 权限系统仍被应用实例绑定，管理员尝试删除
- **THEN** 系统 MUST 拒绝删除

#### Scenario: 存在角色或功能

- **WHEN** 权限系统下仍有角色、功能、授权或菜单
- **THEN** 系统 MUST 拒绝删除

#### Scenario: 内置系统

- **WHEN** 管理员尝试删除或禁用内置系统
- **THEN** 系统 MUST 拒绝

#### Scenario: 禁用后失败关闭

- **WHEN** 权限系统被禁用后应用请求业务权限
- **THEN** 系统 MUST 按无权限处理

### Requirement: 授权预览必须返回用户可见操作和菜单

系统 SHALL 提供管理面预览接口，按 `systemId` 和 `employeeNo` 返回用户主体、允许的 `functionCode + operationCode` 集合及过滤后的菜单树。预览 MUST 使用与正式授权一致的判定逻辑，MUST NOT 返回其他权限系统的数据。

#### Scenario: 预览具体操作

- **WHEN** 管理员预览拥有 `user.read` 的用户
- **THEN** 结果 MUST 包含 `user.read`
- **AND** MUST 包含关联 `user.read` 的可见菜单

#### Scenario: 预览所有操作

- **WHEN** 用户拥有 `user.*`
- **THEN** 预览 MUST 返回 user 下所有操作

#### Scenario: 跨系统隔离

- **WHEN** 预览系统 A 的用户
- **THEN** 结果 MUST NOT 包含系统 B 的角色、功能或菜单

#### Scenario: 归档用户

- **WHEN** 管理员预览已归档用户
- **THEN** 结果 MUST 为空
- **AND** 菜单树 MUST 不包含需要授权的节点

### Requirement: 权限系统管理接口必须受登录会话保护

所有 `/api/admin/v1/permission-systems/**` 请求 MUST 携带有效的管理端登录会话。无会话或会话失效 MUST 返回 401 且 MUST NOT 返回任何授权数据；公开认证与应用授权接口 MUST NOT 受影响；响应 MUST NOT 返回敏感配置。管理端会话只能在通过管理端准入判定（内置系统管理员角色，见 `internal-application-login`）后建立。本变更起，管理接口进一步按"管理端接口必须按功能操作判定"执行接口级判定。

#### Scenario: 已登录访问

- **WHEN** 请求携带有效的管理端登录会话且当前用户持有接口所需操作
- **THEN** 系统 MUST 允许请求进入权限系统管理接口

#### Scenario: 会话缺失或失效

- **WHEN** 请求权限系统管理接口未携带会话或会话已失效
- **THEN** 系统 MUST 返回 401
- **AND** MUST NOT 返回授权数据

#### Scenario: 公开接口不受影响

- **WHEN** 请求未携带管理端会话
- **THEN** 公开认证与应用授权接口 MUST 保持可用

### Requirement: 内置系统管理员角色必须受保护且至少保留一名持有者

内置权限系统 MUST 含种子角色 `platform-admin`（名称“系统管理员”）：该角色 MUST NOT 被删除、禁用或修改 code。系统 MUST 始终至少保留一名持有者：任何操作使持有者数量归零 MUST 被拒绝——包括移除最后一个持有者的用户角色关系、归档最后一个持有者、锁定或禁用最后一个持有者。为该角色新增持有者 MUST 允许（先授第二人再撤第一人以轮换）。持有者计数 MUST 只计入存在、已启用、未锁定、未归档的用户与该启用角色的真实关系。持有者的口令重置与凭据启停 MUST 仅当操作者本人为该角色的有效持有者时允许；非持有者操作者对任意持有者（含持有者数量大于一时）执行上述操作 MUST 被拒绝且目标凭据状态 MUST 保持不变。

#### Scenario: 初始化种子角色与持有者

- **WHEN** 应用连接全新数据库并启动
- **THEN** 内置系统 MUST 存在 `platform-admin` 角色
- **AND** 种子管理员用户 MUST 持有该角色

#### Scenario: 删除或禁用管理员角色被拒绝

- **WHEN** 管理员尝试删除或禁用 `platform-admin` 角色
- **THEN** 系统 MUST 拒绝操作
- **AND** 该角色 MUST 保持启用

#### Scenario: 撤走最后一个持有者被拒绝

- **WHEN** 管理员提交的用户角色更新将移除最后一个 `platform-admin` 持有者
- **THEN** 系统 MUST 拒绝整次更新
- **AND** 该持有关系 MUST 保持不变

#### Scenario: 授第二人后可撤第一人

- **WHEN** 系统已有两名持有者而管理员移除其中一名
- **THEN** 系统 MUST 允许该更新

#### Scenario: 归档最后一个持有者被拒绝

- **WHEN** 管理员试图归档、锁定或禁用唯一的 `platform-admin` 持有者
- **THEN** 系统 MUST 拒绝该操作
- **AND** 该用户状态 MUST 保持不变

#### Scenario: 非持有者重置持有者口令被拒绝

- **WHEN** 系统存在两名 `platform-admin` 持有者，持有 `user.reset-password` 操作但非该角色持有者的用户试图重置其中一名持有者的口令
- **THEN** 系统 MUST 拒绝该操作
- **AND** 目标持有者口令 MUST 保持不变

#### Scenario: 非持有者开关持有者凭据被拒绝

- **WHEN** 非 `platform-admin` 持有者的操作者试图停用或启用一名持有者的密码凭据
- **THEN** 系统 MUST 拒绝该操作
- **AND** 目标凭据启停状态 MUST 保持不变

#### Scenario: 非持有者仍可重置普通用户口令

- **WHEN** 持有 `user.reset-password` 操作的用户为非持有者用户重置口令
- **THEN** 系统 MUST 允许该操作

### Requirement: 内置系统种子必须包含分工角色与功能菜单目录

内置权限系统（`code=identity-hub`）种子 MUST 包含角色 `platform-admin`、`hr-admin`、`audit-admin`、`plugin-admin`、`permission-admin`，覆盖管理端全部业务接口的功能目录，以及与页面一一对应的层级菜单（含每个界面动作的 BUTTON 节点）。

#### Scenario: 全新数据库种子完整

- **WHEN** 对全新数据库执行基础初始化
- **THEN** 内置系统 MUST 存在五个种子角色、覆盖全部管理接口的功能与菜单

#### Scenario: 重复执行不重复种子

- **WHEN** 在已初始化数据库上再次执行基础初始化
- **THEN** 五个种子角色、功能与菜单 MUST 各只存在一份

### Requirement: 内置种子授权必须按分工授予

内置种子授权 MUST 按角色分工：`platform-admin` 对每个内置功能持有 `operation_code='*'`；`hr-admin` 持有用户、部门与账号策略全部操作；`audit-admin` 仅持有审计 `read`；`plugin-admin` 持有认证源、应用实例与通知源全部操作；`permission-admin` 持有权限系统、角色、功能、授权、菜单与应用准入管理操作。签名密钥与系统应用准入功能 MUST 仅 `platform-admin` 可执行。种子管理员 MUST 仅持有 `platform-admin`，其余分工角色 MUST 无持有者。

#### Scenario: 平台授权全覆盖

- **WHEN** 初始化完成
- **THEN** 每个内置功能 MUST 存在 `platform-admin` 的 `*` 授权行
- **AND** 签名密钥与系统应用准入功能 MUST NOT 存在任何分工角色授权行

#### Scenario: 分工角色默认无持有者

- **WHEN** 初始化完成且未做任何分配操作
- **THEN** `hr-admin`、`audit-admin`、`plugin-admin`、`permission-admin` MUST 无任何用户持有
- **AND** 种子管理员 MUST 仅持有 `platform-admin`

### Requirement: 管理端接口必须按功能操作判定并失败关闭

管理端全部 `/api/admin/v1/**` 业务接口 MUST 按其标注的 `(function_code, operation_code)` 在内置权限系统（按 `builtin=1` 解析）内判定当前登录用户是否持有该操作，判定 MUST 复用与预览一致的逻辑；持有 `*` 或该操作授权才可放行，不足 MUST 返回 403 且 MUST NOT 返回业务数据。未在标注或目录中登记的接口 MUST 默认拒绝。豁免范围 MUST 仅限：换码端点、查询当前登录人与登出端点、读取当前用户自身菜单与操作的端点。无任何功能授权的已准入用户访问豁免端点 MUST 正常返回（菜单树与操作集为空）。同一端点同时服务系统应用与普通应用实例时，目标实例为系统应用 MUST 改判系统应用准入功能，包括实例详情等读路径；判定对象 MUST 由被操作实例决定，不由请求方选择。

#### Scenario: 持有操作放行

- **WHEN** 当前用户持有 `user` 功能的 `create` 操作并调用新建用户接口
- **THEN** 系统 MUST 放行

#### Scenario: 无操作拒绝

- **WHEN** 当前用户没有 `user.create` 授权并调用新建用户接口
- **THEN** 系统 MUST 返回 403
- **AND** MUST NOT 创建用户或返回业务数据

#### Scenario: 平台管理员凭种子授权放行

- **WHEN** `platform-admin` 持有者调用任一已登记的管理接口
- **THEN** 系统 MUST 凭其 `*` 种子授权放行

#### Scenario: 豁免端点对无授权用户可用

- **WHEN** 已准入但无任何功能授权的用户查询当前登录人与自身菜单
- **THEN** 系统 MUST 返回其身份与空菜单树而非 403

#### Scenario: 系统应用实例详情按系统应用功能判定

- **WHEN** 持有应用实例 `read` 但不持有系统应用准入 `read` 的用户请求管理系统应用（管理端或用户端）的实例详情
- **THEN** 系统 MUST 返回 403 且 MUST NOT 返回该实例的任何配置数据

#### Scenario: 普通应用实例详情仍按应用实例功能判定

- **WHEN** 持有应用实例 `read` 的用户请求普通应用实例详情
- **THEN** 系统 MUST 放行

### Requirement: 内置系统写操作必须仅系统管理员可执行

对目标权限系统为内置系统的写操作——角色的创建/修改/启停/删除、用户角色分配、功能与菜单的创建/修改/启停/删除、功能授权增删与批量替换——MUST 仅当当前用户持有 `platform-admin` 时可执行，其余用户（包括持有相应管理功能的 `permission-admin`）MUST 被拒绝；系统应用准入行（管理端与用户端固定准入集合）的增删同样 MUST 仅 `platform-admin` 可执行。对非内置权限系统且当前用户持有对应管理操作时，上述写操作 MUST 按功能判定结果执行。

#### Scenario: 权限管理员管理外部系统

- **WHEN** `permission-admin` 持有角色管理操作并在某个非内置权限系统下创建角色
- **THEN** 系统 MUST 允许

#### Scenario: 权限管理员不得改内置系统

- **WHEN** `permission-admin` 尝试在内置系统下新增角色或给用户分配内置角色
- **THEN** 系统 MUST 拒绝
- **AND** 内置系统数据 MUST 保持不变

#### Scenario: 权限管理员不得改系统准入集合

- **WHEN** `permission-admin` 尝试增删管理端应用的准入行
- **THEN** 系统 MUST 拒绝

### Requirement: 平台管理员种子授权必须受保护

内置系统中 `platform-admin` 的 `*` 种子授权行 MUST NOT 通过管理接口删除；删除类请求命中该行 MUST 被拒绝且该行 MUST 保持不变。内置系统内发现 platform-admin 失去全部功能覆盖（例如被直接改库）时，系统 MUST NOT 自动修复，恢复操作 MUST 按运维文档的破窗程序经受控 SQL 执行。

#### Scenario: 删除平台授权被拒绝

- **WHEN** 管理员提交删除 `platform-admin` 某个 `*` 种子授权行的请求
- **THEN** 系统 MUST 拒绝删除
- **AND** 该授权行 MUST 保持存在

### Requirement: 选择器类接口必须按消费方功能判定并最小投影

为跨页面主体/对象选择而提供的接口 MUST 与其数据所有者领域的列表接口分离，建立按消费页面功能操作判定的专用接口，且返回字段 MUST 仅含选择所需的最小投影（如标识、工号/编码、名称）。消费方页面持有其自身功能操作即可使用选择器，即使不持有数据所有者领域的管理操作（如仅有应用准入管理权限的用户使用用户选择器）；数据所有者领域的完整列表接口 MUST 仍按其自身操作判定。

#### Scenario: 无用户管理权仍可用选择器

- **WHEN** 仅持有应用准入管理操作的用户在应用授权页打开用户选择器
- **THEN** 选择器接口 MUST 返回最小投影的用户选项
- **AND** 该用户直接调用完整用户列表接口 MUST 被返回 403

### Requirement: 菜单树授权编辑必须写成功能授权而非菜单级授权

角色的菜单树勾选授权 MUST 将已勾选菜单与 BUTTON 节点涉及的 `(function_id, operation_code)` 集合去重后批量写入功能授权，目录勾选 MUST 级联其全部后代叶子；同一操作被多个节点引用时 MUST 只产生一条授权。菜单 code MUST NOT 成为授权记录；系统 MUST NOT 提供菜单级授权表。不被任何菜单节点引用的操作 MUST 仍可由原始授权列表管理，且 MUST NOT 被菜单树保存删除：菜单树保存 MUST 只替换被菜单节点表示的操作范围，未被表示的既有授权 MUST 原样保留。父节点处于半选状态（部分后代勾选）时，其自身绑定的操作 MUST 计入保存集合。`platform-admin` 的 `*` 种子授权在菜单树编辑中 MUST 只读展示为全部持有，MUST NOT 被树保存改写为逐操作授权。

#### Scenario: 勾选菜单与按钮写入对应操作

- **WHEN** 管理员为某角色勾选"组织与人员"菜单及其"新建用户"按钮并保存
- **THEN** 系统 MUST 写入 `user.read` 与 `user.create` 两条授权
- **AND** MUST NOT 写入任何菜单级授权

#### Scenario: 共享操作只写一条

- **WHEN** 管理员勾选登录审计与操作日志两个同绑 `audit.read` 的菜单
- **THEN** 该角色 MUST 只产生一条 `audit.read` 授权

#### Scenario: 父菜单半选时自身操作保留

- **WHEN** 组织与人员菜单下取消勾选一个用户按钮但保留其余勾选并保存
- **THEN** 系统 MUST 保留该角色的 `user.read` 授权

#### Scenario: 未被菜单表示的授权经树保存保留

- **WHEN** 某角色持有未被任何菜单节点表示的操作授权（如 `department.read`），管理员在菜单树对话框中不修改任何勾选直接保存
- **THEN** 该操作授权 MUST 保持不变

### Requirement: 未绑定功能的菜单节点失败关闭

菜单过滤 MUST 对无功能绑定的 MENU、BUTTON、EXTERNAL 节点失败关闭：该类节点 MUST NOT 出现在任何用户的过滤菜单树中，包括持有该系统全部功能 `*` 授权的用户。仅 DIRECTORY 节点可无功能绑定，且 MUST 仅当其存在至少一个可见后代时呈现。已准入但无任何功能授权的用户因此 MUST 得到空菜单树与空操作集。

#### Scenario: 零授权用户不获得未绑定菜单

- **WHEN** 已准入用户没有内置系统的任何功能授权并查询自身菜单
- **THEN** 系统 MUST 返回空菜单树
- **AND** 未绑定功能的规划菜单 MUST NOT 出现

#### Scenario: 未绑定规划页对任何用户不可见

- **WHEN** 内置种子中已规划但尚未绑定功能的菜单在系统内存在
- **THEN** 任何用户 MUST NOT 在菜单树中获得该节点
- **AND** 绑定功能且持有对应操作后方可呈现

### Requirement: 按用户主键装载主体与按工号语义一致

权限判定服务 MUST 支持按用户主键装载当前用户在指定权限系统下的全部主体表达式，语义与按工号装载完全一致：用户不存在、已归档、被禁用或被锁定时 MUST 以空集失败关闭；权限系统不存在或被禁用时 MUST 以空集表示。调用方 MUST NOT 为了读取主体集合而装载整份预览（操作集与菜单树）。

#### Scenario: 主键装载包含角色与部门主体

- **WHEN** 调用方以有效用户主键装载其在内置系统下的主体
- **THEN** 结果 MUST 包含该用户的 USER 主体及其全部有效角色、部门与 `DEPT_ROLE` 主体

#### Scenario: 不可用用户主键装载为空集

- **WHEN** 调用方以被禁用、锁定或归档的用户主键装载主体
- **THEN** 结果 MUST 为空集且不得抛出异常

### Requirement: 角色管理支持数据字典扩展字段

角色新增与修改请求 MAY 携带可选 `dicts`，其校验、默认值归一化与同事务写入 MUST 遵循 `data-dictionary` 规格。ROLE 定义全局适用，值按角色主键隔离；角色详情查询 MUST 返回 ROLE 类型的有效 `dicts`，角色列表与用户角色等轻量角色响应 MUST NOT 包含 `dicts`。

#### Scenario: 创建角色携带字典值

- **WHEN** 管理员创建角色并携带合法的 ROLE 类型 `dicts`
- **THEN** 角色 MUST 创建成功
- **AND** 对应字典值 MUST 在创建角色的同一事务内保存

#### Scenario: 创建角色时字典校验失败回滚

- **WHEN** 创建角色的 `dicts` 包含未知、跨类型或不符合定义约束的值
- **THEN** 系统 MUST 返回业务错误
- **AND** 角色 MUST NOT 被创建且没有写入任何字典值

#### Scenario: 修改角色字典值保持与全量替换

- **WHEN** 管理员修改角色时省略 `dicts` 或提交 `null`
- **THEN** 该角色已有字典值 MUST 保持不变
- **WHEN** 管理员修改角色时提交非空或空的 `dicts` 映射
- **THEN** 系统 MUST 按当前 ROLE 类型定义全量替换该角色显式值

#### Scenario: 角色详情返回有效字典值

- **WHEN** 管理员请求 `GET /api/admin/v1/permission-systems/{systemId}/roles/{roleId}` 且该角色存在已保存 ROLE 字典值或默认值
- **THEN** 响应 `dicts` MUST 包含有效 `code -> value` 映射
- **AND** USER 与 DEPT 类型定义 MUST NOT 出现在该映射中

#### Scenario: 不同权限系统的角色值相互独立

- **WHEN** 两个权限系统中的角色保存同一 ROLE 字典定义的值
- **THEN** 两个角色 MUST 各自拥有独立的值记录
- **AND** 修改其中一个角色的字典值 MUST NOT 影响另一个角色

#### Scenario: 角色列表与用户角色响应不返回字典值

- **WHEN** 管理员查询权限系统角色列表、用户角色列表或替换用户角色
- **THEN** 响应中的角色项 MUST NOT 包含 `dicts` 字段

#### Scenario: 删除角色同一事务清理字典值

- **WHEN** 管理员删除一个存在 ROLE 字典值且未被授权引用的角色
- **THEN** 角色及其全部 ROLE 字典值 MUST 在同一事务内删除
- **AND** 其它角色的字典值与字典定义 MUST 保持不变

#### Scenario: 角色删除被拒绝时字典值保留

- **WHEN** 角色因仍被授权引用或属于受保护内置角色而被拒绝删除
- **THEN** 角色及其字典值 MUST 保持不变

#### Scenario: 内置系统角色写保护覆盖字典值

- **WHEN** 非 `platform-admin` 持有者尝试通过角色创建或修改接口修改内置系统角色的字典值
- **THEN** 系统 MUST 拒绝请求且角色及其字典值 MUST 保持不变

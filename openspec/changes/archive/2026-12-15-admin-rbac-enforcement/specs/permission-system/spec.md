# Spec Delta

## MODIFIED Requirements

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

## ADDED Requirements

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

管理端全部 `/api/admin/v1/**` 业务接口 MUST 按其标注的 `(function_code, operation_code)` 在内置权限系统（按 `builtin=1` 解析）内判定当前登录用户是否持有该操作，判定 MUST 复用与预览一致的逻辑；持有 `*` 或该操作授权才可放行，不足 MUST 返回 403 且 MUST NOT 返回业务数据。未在标注或目录中登记的接口 MUST 默认拒绝。豁免范围 MUST 仅限：换码端点、查询当前登录人与登出端点、读取当前用户自身菜单与操作的端点。无任何功能授权的已准入用户访问豁免端点 MUST 正常返回（菜单树与操作集为空）。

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

角色的菜单树勾选授权 MUST 将已勾选菜单与 BUTTON 节点涉及的 `(function_id, operation_code)` 集合去重后批量写入功能授权，目录勾选 MUST 级联其全部后代叶子；同一操作被多个节点引用时 MUST 只产生一条授权。菜单 code MUST NOT 成为授权记录；系统 MUST NOT 提供菜单级授权表。不被任何菜单节点引用的操作 MUST 仍可由原始授权列表管理。`platform-admin` 的 `*` 种子授权在菜单树编辑中 MUST 只读展示为全部持有，MUST NOT 被树保存改写为逐操作授权。

#### Scenario: 勾选菜单与按钮写入对应操作

- **WHEN** 管理员为某角色勾选"组织与人员"菜单及其"新建用户"按钮并保存
- **THEN** 系统 MUST 写入 `user.read` 与 `user.create` 两条授权
- **AND** MUST NOT 写入任何菜单级授权

#### Scenario: 共享操作只写一条

- **WHEN** 管理员勾选登录审计与操作日志两个同绑 `audit.read` 的菜单
- **THEN** 该角色 MUST 只产生一条 `audit.read` 授权

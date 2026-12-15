# Spec Delta

## MODIFIED Requirements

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

## ADDED Requirements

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

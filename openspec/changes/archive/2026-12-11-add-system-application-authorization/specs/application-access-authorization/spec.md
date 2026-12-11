# Spec Delta

## MODIFIED Requirements

### Requirement: 准入维护必须受管理端准入保护且即时生效

准入行的新增、列表与删除 MUST 只经管理端接口完成并受管理端登录准入保护；未通过管理端准入者 MUST NOT 读到或修改任何准入行。删除准入行 MUST 立即影响后续判定（下一次授权按剩余行判定）。应用的权限系统绑定变更 MUST 在存在角色型准入行时被拒绝，提示先删除角色型准入行；不存在角色型行时绑定变更 MUST 保持可用且 MUST NOT 改变用户与部门型准入行。内部系统应用的准入行维护按应用区分：管理端应用（`identity-hub-admin`）MUST 只允许维护 `ROLE` 型准入行（系统恒为内置系统），新增非 ROLE 型行 MUST 被拒绝，且 MUST 保留至少一行准入角色行（删除最后一行 MUST 被拒绝）；用户端应用（`identity-hub-portal`）MUST NOT 维护任何准入行。

#### Scenario: 删除准入行后立即拒绝

- **WHEN** 管理员删除某应用最后一行准入后该应用被原被授用户再次访问
- **THEN** 系统 MUST 按无准入行失败关闭拒绝

#### Scenario: 系统应用不得维护准入行

- **WHEN** 管理员对用户端系统应用请求新增准入行
- **THEN** 系统 MUST 拒绝并提示系统应用不适用准入行
- **AND** 系统应用准入 MUST 仍按内部应用规则判定

#### Scenario: 管理端只允许角色型准入行

- **WHEN** 管理员对管理端应用请求新增 USER、DEPT、RELATIONDEPT 或 DEPT_ROLE 型准入行
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 平台管理员准入行不可删除

- **WHEN** 管理员试图删除管理端应用的平台管理员默认准入行（`ROLE:identity-hub:platform-admin`）
- **THEN** 系统 MUST 拒绝删除
- **AND** 该准入行 MUST 保持存在

#### Scenario: 管理端最后一行准入角色不可删

- **WHEN** 管理员试图删除管理端应用仅剩的一行准入角色行
- **THEN** 系统 MUST 拒绝删除
- **AND** 该准入行 MUST 保持存在

#### Scenario: 存在角色型准入时拒绝换绑

- **WHEN** 管理员试图把存在 `ROLE` 型准入行的应用换绑到另一权限系统或清除绑定
- **THEN** 系统 MUST 拒绝操作
- **AND** 现有绑定与准入行 MUST 保持不变

## ADDED Requirements

### Requirement: 系统应用授权页面必须列出两个系统应用并按规则渲染

管理端 SHALL 在授权管理下提供"系统应用授权"页面（`/authorization/system-apps`，位于应用授权下方），列表 MUST 只包含管理端与用户端两个系统应用。选中管理端应用时页面 MUST 展示准入角色行列表（角色展示名与表达式）并支持新增角色行与删除角色行（新增只能选内置系统角色）；选中用户端应用时页面 MUST 只展示固定规则说明（任意已完成登录的用户可进入、不可配置），MUST NOT 提供准入维护操作。页面 MUST NOT 因此改变应用授权页对普通应用的准入行维护。

#### Scenario: 系统应用列表可见

- **WHEN** 管理员打开系统应用授权页面
- **THEN** 列表 MUST 包含管理端与用户端两个系统应用

#### Scenario: 管理端准入角色可维护

- **WHEN** 管理员选中管理端应用并新增一行准入角色
- **THEN** 页面 MUST 保存该 ROLE 行并展示其表达式与角色展示名

#### Scenario: 用户端只读说明

- **WHEN** 管理员选中用户端应用
- **THEN** 页面 MUST 显示登录完成即可进入的固定规则说明
- **AND** MUST NOT 显示新增或删除准入行入口

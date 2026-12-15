# Spec Delta

## MODIFIED Requirements

### Requirement: 内置系统管理员种子必须入基线

`data.sql` MUST 在 `10001` 起的主键区段内写入内置权限系统（`builtin=1`）的种子角色 `platform-admin` 与种子管理员用户（`id=10001`）的用户角色关系，并以新的 `seed_state` 守卫键保证幂等：全新数据库执行两次 MUST 各只产生一行；种子持有者被合法轮换移除（存在其他持有者时）后再次执行 MUST NOT 复活该关系。种子 MUST NOT 包含任何明文凭据新增项（复用既有种子用户凭据行）。

#### Scenario: 种子幂等

- **WHEN** 操作者在全新数据库上执行两次基础初始化
- **THEN** `platform-admin` 角色与种子用户角色关系 MUST 各只存在一行

#### Scenario: 轮换移除后重启不复活

- **WHEN** 存在第二名持有者时种子用户被移除角色且再次执行初始化
- **THEN** 该用户角色关系 MUST NOT 被重新插入
- **AND** 第二名持有者 MUST 保持有效

## ADDED Requirements

### Requirement: 内置 RBAC 种子必须入基线

`data.sql` MUST 在各表 `10001` 起的主键区段内以新的 `seed_state` 守卫键写入内置系统的分工角色（`hr-admin`、`audit-admin`、`plugin-admin`、`permission-admin`）、功能目录、菜单树、功能授权与管理端应用的对应准入行，并与 `platform-admin` 的 `*` 种子授权同批落地。种子块 MUST 只追加不改动已发布守卫块内容：已有数据库再次执行基础初始化 MUST 补齐种子且不重复，执行两次 MUST 各表只产生一行；分工角色种子 MUST NOT 包含任何用户角色关系行（播种管理员除外既有 `platform-admin` 关系）。

#### Scenario: 已有数据库追加补种

- **WHEN** 操作者在已初始化（但无内置 RBAC 种子）的数据库上执行基础初始化
- **THEN** 分工角色、功能、菜单、授权与准入行 MUST 被补齐
- **AND** 既有业务数据 MUST 保持不变

#### Scenario: 补种幂等

- **WHEN** 操作者连续执行两次基础初始化
- **THEN** 本种子涉及的各表行 MUST 只存在一份

#### Scenario: 种子不预置分工角色持有者

- **WHEN** 初始化完成
- **THEN** `authz_user_role` 中 MUST NOT 存在分工角色的任何行

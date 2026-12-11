# Spec Delta

## MODIFIED Requirements

### Requirement: 权限系统管理接口必须受登录会话保护

所有 `/api/admin/v1/permission-systems/**` 请求 MUST 携带有效的管理端登录会话。无会话或会话失效 MUST 返回 401 且 MUST NOT 返回任何授权数据；公开认证与应用授权接口 MUST NOT 受影响；响应 MUST NOT 返回敏感配置。管理端会话只能在通过管理端准入判定（内置系统管理员角色，见 `internal-application-login`）后建立；本变更不做接口级功能判定。

#### Scenario: 已登录访问

- **WHEN** 请求携带有效的管理端登录会话
- **THEN** 系统 MUST 允许请求进入权限系统管理接口

#### Scenario: 会话缺失或失效

- **WHEN** 请求权限系统管理接口未携带会话或会话已失效
- **THEN** 系统 MUST 返回 401
- **AND** MUST NOT 返回授权数据

#### Scenario: 公开接口不受影响

- **WHEN** 请求未携带管理端会话
- **THEN** 公开认证与应用授权接口 MUST 保持可用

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

## ADDED Requirements

### Requirement: 内置系统管理员角色必须受保护且至少保留一名持有者

内置权限系统 MUST 含种子角色 `platform-admin`（名称“系统管理员”）：该角色 MUST NOT 被删除、禁用或修改 code。系统 MUST 始终至少保留一名持有者：任何操作使持有者数量归零 MUST 被拒绝——包括移除最后一个持有者的用户角色关系、归档最后一个持有者、锁定或禁用最后一个持有者。为该角色新增持有者 MUST 允许（先授第二人再撤第一人以轮换）。持有者计数 MUST 只计入存在、已启用、未锁定、未归档的用户与该启用角色的真实关系。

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

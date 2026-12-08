# Spec Delta

## ADDED Requirements

### Requirement: 本地用户映射字段必须来自稳定身份白名单

认证源管理 SHALL 只接受 `employeeNo`、`username`、`email` 和 `phone` 作为本地用户映射字段。旧的 `uuid` 和 `id` MUST 被拒绝。未提供映射字段时 MUST 使用 `username` 作为默认值。映射字段 MUST 作为受控枚举处理，MUST NOT 作为 SQL 字段名直接拼接执行。

#### Scenario: 使用工号映射

- **WHEN** 管理员创建或修改认证源时选择 `employeeNo`
- **THEN** 系统 MUST 保存该映射字段
- **AND** 认证时 MUST 使用工号查询本地用户

#### Scenario: 使用旧 uuid 或 id 映射

- **WHEN** 创建或修改认证源时提交 `uuid` 或 `id`
- **THEN** 系统 MUST 拒绝该请求
- **AND** 错误 MUST 只标识映射字段非法，MUST NOT 回显提交值

#### Scenario: 默认映射字段

- **WHEN** 创建认证源时没有提供本地用户映射字段
- **THEN** 系统 MUST 使用 `username` 作为默认映射

#### Scenario: 映射字段不可注入

- **WHEN** 系统根据映射字段构造本地用户查询
- **THEN** 字段 MUST 从受控枚举映射到固定查询条件
- **AND** MUST NOT 把请求中的映射值作为 SQL 字段名或 SQL 片段执行

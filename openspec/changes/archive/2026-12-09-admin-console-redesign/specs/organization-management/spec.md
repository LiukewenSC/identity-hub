# Spec Delta

## MODIFIED Requirements

### Requirement: 部门树查询必须返回完整层级和用户数

系统 SHALL 提供部门树查询，返回每个部门的数字 `id`、`dept_code`、名称、父部门 ID、排序值、归档状态、关联用户数和主部门人数。`userCount` MUST 表示全部用户部门关联数（含兼职和归档用户），用于归档保护；`primaryUserCount` MUST 表示直接归属该部门且未归档的主部门用户数；`subtreePrimaryUserCount` MUST 表示该部门及全部未归档后代的主部门用户数，同一用户只计一次。默认 MUST 排除已归档部门；管理员显式请求时 MAY 包含归档部门。系统 MUST 同时提供扁平部门列表供用户表单选择，扁平列表 MUST 包含相同的统计字段。

#### Scenario: 查询完整部门树

- **WHEN** 管理员打开组织机构管理页
- **THEN** 系统 MUST 返回从根部门开始的完整层级
- **AND** 每个节点 MUST 包含编码、名称、排序、`userCount`、`primaryUserCount` 和 `subtreePrimaryUserCount`

#### Scenario: 主部门人数与兼职关系

- **WHEN** 一个用户的主部门是研发中心，同时在市场部兼职
- **THEN** 研发中心的 `primaryUserCount` MUST 包含该用户
- **AND** 市场部的 `primaryUserCount` MUST 不包含该用户
- **AND** 两个部门的 `userCount` MUST 都包含该用户的关联记录

#### Scenario: 含下级主部门人数去重

- **WHEN** 同一用户的主部门属于某个部门的子树
- **THEN** 该部门的 `subtreePrimaryUserCount` MUST 只计该用户一次

#### Scenario: 归档用户不计入主部门人数

- **WHEN** 部门下只有已归档用户
- **THEN** `primaryUserCount` MUST 为 0
- **AND** `userCount` MUST 仍包含该关联记录以阻止部门归档

#### Scenario: 默认排除归档部门

- **WHEN** 管理员查询部门树且未请求包含归档部门
- **THEN** 响应 MUST 不包含已归档部门

#### Scenario: 查询扁平部门列表

- **WHEN** 用户管理表单需要选择主部门或兼职部门
- **THEN** 系统 MUST 提供未归档部门的扁平列表
- **AND** 每个部门 MUST 包含 `id`、`dept_code`、名称、`primaryUserCount` 和 `subtreePrimaryUserCount`

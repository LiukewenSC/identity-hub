# Spec Delta

## MODIFIED Requirements

### Requirement: 组织机构必须是单根树

系统 SHALL 以 `id=0`、`dept_code=ROOT`、`parent_id=NULL` 预置唯一根部门。所有非根部门的 `parent_id` MUST 指向已存在的部门，并最终到达根部门；顶级部门的 `parent_id` MUST 为根部门 `id=0`。系统 MUST NOT 允许创建第二个根部门，MUST NOT 允许移动或归档根部门。

#### Scenario: 根部门预置

- **WHEN** 应用连接全新数据库并启动
- **THEN** 中央 `data.sql` MUST 写入 `id=0` 的根部门
- **AND** 根部门的编码 MUST 为 `ROOT`
- **AND** 根部门的 `parent_id` MUST 为 `NULL`

#### Scenario: 创建根部门下的部门

- **WHEN** 管理员创建部门且没有指定父部门
- **THEN** 系统 MUST 把该部门挂在根部门下
- **AND** 新部门的 `parent_id` MUST 为 `0`

#### Scenario: 创建第二个根部门

- **WHEN** 管理员尝试创建或写入第二个 `parent_id=NULL` 且编码不是 `ROOT` 的部门
- **THEN** 系统 MUST 拒绝创建
- **AND** 系统 MUST 保持只有一棵组织机构树

#### Scenario: 根部门不可移动或归档

- **WHEN** 管理员尝试修改根部门的 `parent_id`、归档根部门或修改根部门编码
- **THEN** 系统 MUST 拒绝该操作
- **AND** 根部门的 `parent_id` MUST 保持为 `NULL`

#### Scenario: 根部门按编码查询

- **WHEN** 系统需要定位根部门
- **THEN** 系统 MUST 按 `dept_code=ROOT` 查询
- **AND** MUST NOT 依赖散落的 `id=0` 常量作为唯一识别方式

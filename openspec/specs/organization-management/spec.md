# organization-management Specification

## Purpose

定义组织机构树的管理端行为：稳定部门编码、单根树、层级移动、排序、归档、删除保护，以及部门与用户之间的引用完整性校验。

## Requirements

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

### Requirement: 部门必须有稳定编码

系统 SHALL 要求每个部门拥有非空、全局唯一的 `dept_code`。`dept_code` MUST 在创建后不可修改且不可复用；部门名称、排序和父部门 MAY 修改。部门编码 MUST 作为对外组织标识，数字部门 `id` MUST NOT 出现在对外协议声明中。

#### Scenario: 重复部门编码

- **WHEN** 创建或修改部门时提交已存在的 `dept_code`
- **THEN** 系统 MUST 拒绝写入
- **AND** MUST NOT 产生两个具有相同编码的部门

#### Scenario: 修改部门编码

- **WHEN** 更新请求试图修改已创建部门的 `dept_code`
- **THEN** 系统 MUST 拒绝该修改
- **AND** 原编码 MUST 保持不变

#### Scenario: 归档后复用部门编码

- **WHEN** 创建一个与已归档部门相同 `dept_code` 的新部门
- **THEN** 系统 MUST 拒绝创建
- **AND** 已归档部门的编码 MUST 继续保留

### Requirement: 部门层级移动必须阻止成环

系统 SHALL 在修改部门父节点时校验目标父部门存在、未归档且不是当前部门自身或其后代。校验失败时 MUST 拒绝移动且 MUST NOT 改变原有层级。

#### Scenario: 移动到自身

- **WHEN** 管理员把部门的父节点设置为该部门自身
- **THEN** 系统 MUST 拒绝移动

#### Scenario: 移动到后代

- **WHEN** 管理员把部门的父节点设置为该部门的后代
- **THEN** 系统 MUST 拒绝移动
- **AND** 原有层级 MUST 保持不变

#### Scenario: 移动到已归档部门

- **WHEN** 管理员把部门移动到已归档的父部门下
- **THEN** 系统 MUST 拒绝移动

#### Scenario: 合法移动

- **WHEN** 管理员把部门移动到根部门或另一个有效部门下
- **THEN** 系统 MUST 更新 `parent_id`
- **AND** 部门的 `dept_code` MUST 保持不变

### Requirement: 部门删除必须是归档

系统 SHALL 以 `archived=1` 表示部门删除，MUST NOT 物理删除部门记录。存在子部门或关联用户时 MUST 拒绝归档；归档后部门编码 MUST 保留，且该部门 MUST NOT 接收新用户或新子部门。

#### Scenario: 归档空部门

- **WHEN** 管理员归档一个没有子部门且没有关联用户的部门
- **THEN** 系统 MUST 将部门标记为归档
- **AND** 部门记录和编码 MUST 保留

#### Scenario: 存在子部门时归档

- **WHEN** 管理员归档一个仍有子部门的部门
- **THEN** 系统 MUST 拒绝归档
- **AND** MUST 返回可识别的子部门冲突

#### Scenario: 存在关联用户时归档

- **WHEN** 管理员归档一个仍有主部门或兼职用户的部门
- **THEN** 系统 MUST 拒绝归档
- **AND** MUST 返回可识别的用户关联冲突

#### Scenario: 归档部门不再接收新关系

- **WHEN** 管理员尝试在已归档部门下创建子部门或分配用户
- **THEN** 系统 MUST 拒绝该操作

### Requirement: 部门排序和同级名称必须可管理

系统 SHALL 保存部门 `sort_order`，并按父部门分组、排序值和部门 ID 稳定返回。同一父部门下部门名称 MUST 唯一；不同父部门下 MAY 使用相同名称。

#### Scenario: 调整同级排序

- **WHEN** 管理员修改部门排序值
- **THEN** 部门树 MUST 按新的排序值返回
- **AND** 排序值相同时 MUST 使用稳定的次级排序

#### Scenario: 同级重名

- **WHEN** 管理员在同一父部门下创建或重命名为已存在的部门名称
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 不同父部门同名

- **WHEN** 两个不同父部门下存在相同名称的部门
- **THEN** 系统 MUST 允许这两个部门同时存在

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

### Requirement: 部门管理必须保证引用完整性

本次新增的 `ud_dept`、`ud_user`、`ud_user_credential`、`ud_user_dept` MUST NOT 使用数据库外键。`identity-hub-user-directory-impl` MUST 在创建、修改、归档和分配操作中校验父部门、子部门和用户存在性，并在同一事务内完成相关写入。

#### Scenario: 父部门不存在

- **WHEN** 创建或移动部门时指定的父部门不存在
- **THEN** 系统 MUST 拒绝操作
- **AND** MUST NOT 产生孤立部门

#### Scenario: 归档时的引用检查

- **WHEN** 归档部门前检查子部门和用户关联
- **THEN** 系统 MUST 使用业务查询完成检查
- **AND** MUST NOT 依赖数据库外键级联或约束

#### Scenario: 事务回滚

- **WHEN** 部门更新或用户部门分配在写入过程中失败
- **THEN** 该次操作的所有相关写入 MUST 一起回滚
- **AND** MUST NOT 留下部分更新的层级或关联

### Requirement: 部门管理支持数据字典扩展字段

部门新增与修改请求 MAY 携带可选 `dicts`（字典编码到字符串值）；其校验、默认值归一化与同事务写入 MUST 遵循 `data-dictionary` 规格。部门详情响应 MUST 返回 DEPT 类型的有效 `dicts` 映射，部门树与扁平列表 MUST NOT 新增 `dicts` 字段；部门归档 MUST 保留其字典值。

#### Scenario: 创建部门时写入字典值

- **WHEN** 管理员创建部门并携带合法的 DEPT 类型 `dicts`
- **THEN** 部门 MUST 创建成功
- **AND** 对应字典值 MUST 在创建部门的同一事务内保存

#### Scenario: 创建或修改失败时字典值回滚

- **WHEN** 部门新增或修改因非法字典编码、非法字典值或部门层级校验失败被拒绝
- **THEN** 部门变更与字典值变更 MUST 全部回滚

#### Scenario: 修改部门字典值保持与全量替换

- **WHEN** 管理员修改部门时省略 `dicts` 或提交 `null`
- **THEN** 该部门已有字典值 MUST 保持不变
- **WHEN** 管理员修改部门时提交非空或空的 `dicts` 映射
- **THEN** 系统 MUST 按当前 DEPT 类型定义全量替换该部门显式值

#### Scenario: 部门详情返回有效字典值

- **WHEN** 管理员查询存在已保存 DEPT 字典值或默认值的部门详情
- **THEN** 响应 `dicts` MUST 包含有效 `code -> value` 映射
- **AND** USER 与 ROLE 类型定义 MUST NOT 出现在该映射中

#### Scenario: 部门树与扁平列表不返回字典值

- **WHEN** 管理员查询部门树或部门扁平列表
- **THEN** 节点与列表项 MUST NOT 包含 `dicts` 字段

#### Scenario: 部门归档保留字典值

- **WHEN** 管理员归档一个没有子部门与关联用户的部门且该部门存在字典值
- **THEN** 部门 MUST 标记为归档且其字典值 MUST 保持不变

#### Scenario: 部门归档失败保留字典值

- **WHEN** 部门因存在子部门或关联用户而被拒绝归档
- **THEN** 该部门及其字典值 MUST 均保持不变

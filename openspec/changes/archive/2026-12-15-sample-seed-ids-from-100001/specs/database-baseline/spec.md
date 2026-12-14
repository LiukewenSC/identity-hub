# Spec Delta

## MODIFIED Requirements

### Requirement: 初始化种子必须使用保留主键区段

系统 SHALL 为初始化脚本中的固定数据分配主键：基础种子按表从 `10001` 开始顺序分配，sample 种子按表从 `100001` 开始顺序分配，两个号段互不复用；根部门 `id=0` 是唯一低于 `10001` 的例外。运行时业务数据 MUST NOT 使用 `10000-99999` 保留区段（基础种子号段）。

#### Scenario: 种子主键检查

- **WHEN** 检查 `data.sql` 与 `sample-data.sql` 中插入的初始化行
- **THEN** 除根部门外，每张表基础种子的第一个种子行 `id` MUST 为 `10001`
- **AND** 每张表 sample 种子的第一个种子行 `id` MUST 为 `100001`
- **AND** 同一表内种子 `id` MUST 唯一
- **AND** 运行时生成的主键 MUST NOT 与 `10000-99999` 区段重叠

#### Scenario: 基础与 sample 行共存

- **WHEN** 同时执行基础种子与 sample 种子
- **THEN** sample 行 MUST 从 `100001` 起编号
- **AND** MUST NOT 出现同一表内主键冲突
- **AND** 后续新增基础种子行 MUST NOT 要求 sample 行改号，反之亦然

#### Scenario: 根部门例外

- **WHEN** 初始化根部门
- **THEN** 根部门 `id` MUST 为 `0`
- **AND** 根部门 `parent_id` MUST 为 `NULL`

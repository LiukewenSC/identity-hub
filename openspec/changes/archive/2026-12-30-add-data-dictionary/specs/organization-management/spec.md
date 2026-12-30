# organization-management Spec Delta

## ADDED Requirements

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

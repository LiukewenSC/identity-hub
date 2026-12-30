# user-management Spec Delta

## ADDED Requirements

### Requirement: 用户管理支持数据字典扩展字段

用户新增与修改请求 MAY 携带可选 `dicts`（字典编码到字符串值）；其校验、默认值归一化与同事务写入 MUST 遵循 `data-dictionary` 规格。用户详情响应 MUST 返回 USER 类型的有效 `dicts` 映射，用户列表与分页摘要 MUST NOT 新增 `dicts` 字段；用户归档与恢复 MUST 保留其字典值。

#### Scenario: 创建用户时写入字典值

- **WHEN** 管理员创建用户并携带合法的 USER 类型 `dicts`
- **THEN** 用户 MUST 创建成功
- **AND** 对应字典值 MUST 在创建用户的同一事务内保存

#### Scenario: 创建用户时字典校验失败回滚

- **WHEN** 创建用户的 `dicts` 包含未知、跨类型或不符合定义约束的值
- **THEN** 系统 MUST 返回业务错误
- **AND** 用户 MUST NOT 被创建且没有写入任何字典值

#### Scenario: 修改用户字典值保持与全量替换

- **WHEN** 管理员修改用户时省略 `dicts` 或提交 `null`
- **THEN** 该用户已有字典值 MUST 保持不变
- **WHEN** 管理员修改用户时提交非空或空的 `dicts` 映射
- **THEN** 系统 MUST 按当前 USER 类型定义全量替换该用户显式值

#### Scenario: 用户详情返回有效字典值

- **WHEN** 管理员查询存在已保存 USER 字典值或默认值的用户详情
- **THEN** 响应 `dicts` MUST 包含有效 `code -> value` 映射
- **AND** DEPT 与 ROLE 类型定义 MUST NOT 出现在该映射中

#### Scenario: 用户列表不返回字典值

- **WHEN** 管理员查询用户列表或分页摘要
- **THEN** 响应项 MUST NOT 包含 `dicts` 字段

#### Scenario: 用户归档与恢复保留字典值

- **WHEN** 管理员归档一个存在字典值的用户
- **THEN** 用户 MUST 被标记为归档且其字典值 MUST 保持不变
- **WHEN** 管理员恢复该归档用户
- **THEN** 其原有字典值 MUST 仍可读取

# permission-system Spec Delta

## ADDED Requirements

### Requirement: 角色管理支持数据字典扩展字段

角色新增与修改请求 MAY 携带可选 `dicts`，其校验、默认值归一化与同事务写入 MUST 遵循 `data-dictionary` 规格。ROLE 定义全局适用，值按角色主键隔离；角色详情查询 MUST 返回 ROLE 类型的有效 `dicts`，角色列表与用户角色等轻量角色响应 MUST NOT 包含 `dicts`。

#### Scenario: 创建角色携带字典值

- **WHEN** 管理员创建角色并携带合法的 ROLE 类型 `dicts`
- **THEN** 角色 MUST 创建成功
- **AND** 对应字典值 MUST 在创建角色的同一事务内保存

#### Scenario: 创建角色时字典校验失败回滚

- **WHEN** 创建角色的 `dicts` 包含未知、跨类型或不符合定义约束的值
- **THEN** 系统 MUST 返回业务错误
- **AND** 角色 MUST NOT 被创建且没有写入任何字典值

#### Scenario: 修改角色字典值保持与全量替换

- **WHEN** 管理员修改角色时省略 `dicts` 或提交 `null`
- **THEN** 该角色已有字典值 MUST 保持不变
- **WHEN** 管理员修改角色时提交非空或空的 `dicts` 映射
- **THEN** 系统 MUST 按当前 ROLE 类型定义全量替换该角色显式值

#### Scenario: 角色详情返回有效字典值

- **WHEN** 管理员请求 `GET /api/admin/v1/permission-systems/{systemId}/roles/{roleId}` 且该角色存在已保存 ROLE 字典值或默认值
- **THEN** 响应 `dicts` MUST 包含有效 `code -> value` 映射
- **AND** USER 与 DEPT 类型定义 MUST NOT 出现在该映射中

#### Scenario: 不同权限系统的角色值相互独立

- **WHEN** 两个权限系统中的角色保存同一 ROLE 字典定义的值
- **THEN** 两个角色 MUST 各自拥有独立的值记录
- **AND** 修改其中一个角色的字典值 MUST NOT 影响另一个角色

#### Scenario: 角色列表与用户角色响应不返回字典值

- **WHEN** 管理员查询权限系统角色列表、用户角色列表或替换用户角色
- **THEN** 响应中的角色项 MUST NOT 包含 `dicts` 字段

#### Scenario: 删除角色同一事务清理字典值

- **WHEN** 管理员删除一个存在 ROLE 字典值且未被授权引用的角色
- **THEN** 角色及其全部 ROLE 字典值 MUST 在同一事务内删除
- **AND** 其它角色的字典值与字典定义 MUST 保持不变

#### Scenario: 角色删除被拒绝时字典值保留

- **WHEN** 角色因仍被授权引用或属于受保护内置角色而被拒绝删除
- **THEN** 角色及其字典值 MUST 保持不变

#### Scenario: 内置系统角色写保护覆盖字典值

- **WHEN** 非 `platform-admin` 持有者尝试通过角色创建或修改接口修改内置系统角色的字典值
- **THEN** 系统 MUST 拒绝请求且角色及其字典值 MUST 保持不变

# Spec Delta

## MODIFIED Requirements

### Requirement: 初始化种子必须使用保留主键区段

系统 SHALL 为初始化脚本中的固定数据按表从 `10001` 开始顺序分配主键；根部门 `id=0` 是唯一低于 `10001` 的例外。运行时业务数据 MUST NOT 使用 `10000-99999` 保留区段。基础种子与 sample 种子共用同一张表时，sample 行 MUST 在基础行之后顺序追加，MUST NOT 复用基础行主键。

#### Scenario: 种子主键检查

- **WHEN** 检查 `data.sql` 与 `sample-data.sql` 中插入的初始化行
- **THEN** 除根部门外，每张表的第一个种子行 `id` MUST 为 `10001`
- **AND** 同一表内种子 `id` MUST 唯一
- **AND** 运行时生成的主键 MUST NOT 与 `10000-99999` 区段重叠

#### Scenario: 基础与 sample 行共存

- **WHEN** 同时执行基础种子与 sample 种子
- **THEN** sample 行 MUST 从基础行之后继续编号
- **AND** MUST NOT 出现同一表内主键冲突

#### Scenario: 根部门例外

- **WHEN** 初始化根部门
- **THEN** 根部门 `id` MUST 为 `0`
- **AND** 根部门 `parent_id` MUST 为 `NULL`

### Requirement: 初始化必须由统一脚本和单一启动钩子完成

系统 SHALL 使用 `relation/sql/schema.sql`、`relation/sql/data.sql` 与可选的 `relation/sql/sample-data.sql` 作为唯一初始化脚本，并由外部初始化脚本执行。应用启动 MUST NOT 执行任何 SQL、DDL 或 DML。基础脚本 MUST 幂等；种子删除后再次执行 MUST NOT 复活。sample 脚本 MUST 仅在显式启用 sample 环境时执行。

#### Scenario: 全新数据库启动

- **WHEN** 操作者使用初始化脚本连接全新 MySQL 数据库执行基础初始化
- **THEN** `schema.sql` MUST 创建全部表、索引和唯一键
- **AND** `data.sql` MUST 写入基础种子
- **AND** 应用启动 MUST NOT 再执行建表或种子 SQL

#### Scenario: 重复启动

- **WHEN** 操作者在已有数据库上重复执行基础初始化
- **THEN** 初始化 MUST NOT 产生重复表或重复种子
- **AND** 已删除的种子实例 MUST NOT 被重新插入

#### Scenario: 应用启动不写库

- **WHEN** 应用连接一个没有表结构的空数据库并启动
- **THEN** 应用 MUST NOT 自行创建表或写入种子
- **AND** 启动 MUST 以明确的“数据库未初始化”错误失败

#### Scenario: 旧种子检测

- **WHEN** 操作者未传 `--reset` 且数据库中存在旧主键（例如管理员 `id=30001`）
- **THEN** 初始化脚本 MUST 停止
- **AND** 错误信息 MUST 提示使用 `--reset` 重建

#### Scenario: 初始化敏感信息

- **WHEN** 本地联调需要 SMTP、OIDC 等敏感配置
- **THEN** 初始化 SQL MAY 包含本地联调凭据
- **AND** 响应、异常与应用日志 MUST NOT 泄露这些凭据

### Requirement: 应用实例表不得包含默认标记

`application_plugin_instance` 表 MUST NOT 包含默认应用标记列，`schema.sql`、`data.sql` 与 `sample-data.sql` MUST NOT 写入任何默认应用标记。内部系统应用（管理端、用户端）实例 MUST 作为普通种子行写入并使用从 `10001` 开始的主键与 `seed_state` 守卫；sample 应用实例 MUST 只在 `sample-data.sql` 中追加，MUST NOT 写入基础 `data.sql`。

#### Scenario: 表结构检查无默认标记列

- **WHEN** 检查中央 `schema.sql`
- **THEN** `application_plugin_instance` 创建语句 MUST NOT 出现默认标记列
- **AND** `data.sql` 与 `sample-data.sql` MUST NOT 为任何应用实例写入默认标记值

#### Scenario: 系统应用种子幂等

- **WHEN** 操作者在全新数据库上执行两次基础初始化
- **THEN** 管理端与用户端系统应用实例 MUST 各只存在一行
- **AND** 第二次执行 MUST NOT 产生重复种子

#### Scenario: 演示应用只在 sample 种子

- **WHEN** 操作者只执行基础初始化
- **THEN** `application_plugin_instance` MUST 只包含管理端与用户端两个系统应用
- **AND** 演示应用 MUST NOT 出现
- **WHEN** 操作者追加执行 sample 初始化
- **THEN** 演示应用 MUST 从基础行之后的主键继续写入

### Requirement: 内置系统管理员种子必须入基线

`data.sql` MUST 在 `10001` 起的主键区段内写入内置权限系统（`builtin=1`）的种子角色 `platform-admin` 与种子管理员用户（`id=10001`）的用户角色关系，并以新的 `seed_state` 守卫键保证幂等：全新数据库执行两次 MUST 各只产生一行；种子持有者被合法轮换移除（存在其他持有者时）后再次执行 MUST NOT 复活该关系。种子 MUST NOT 包含任何明文凭据新增项（复用既有种子用户凭据行）。

#### Scenario: 种子幂等

- **WHEN** 操作者在全新数据库上执行两次基础初始化
- **THEN** `platform-admin` 角色与种子用户角色关系 MUST 各只存在一行

#### Scenario: 轮换移除后重启不复活

- **WHEN** 存在第二名持有者时种子用户被移除角色且再次执行初始化
- **THEN** 该用户角色关系 MUST NOT 被重新插入
- **AND** 第二名持有者 MUST 保持有效

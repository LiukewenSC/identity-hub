# Spec Delta

## MODIFIED Requirements

### Requirement: 初始化必须由统一脚本和单一启动钩子完成

系统 SHALL 使用 `relation/sql/schema.sql`、`relation/sql/data.sql` 与可选的 `sample/sample-data.sql` 作为唯一初始化脚本，并由外部初始化脚本执行。应用启动 MUST NOT 执行任何 SQL、DDL 或 DML。基础脚本 MUST 幂等；种子删除后再次执行 MUST NOT 复活（根部门与内置权限系统以存在性守卫缺失重建为例外）。sample 脚本 MUST 仅在显式启用 sample 环境时执行。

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
- **AND** 启动 MUST 失败，文档与初始化脚本 MUST 提示先执行 `db-init` 完成初始化

#### Scenario: 旧种子检测

- **WHEN** 操作者未传 `--reset` 且数据库中存在任一旧分段主键标记（旧种子管理员、部门、权限系统或 `seed_state` 行）
- **THEN** 初始化脚本 MUST 停止
- **AND** 错误信息 MUST 提示使用 `--reset` 重建

#### Scenario: 初始化敏感信息

- **WHEN** 本地联调需要 SMTP、OIDC 等敏感配置
- **THEN** 初始化 SQL MAY 包含本地联调凭据
- **AND** 响应、异常与应用日志 MUST NOT 泄露这些凭据

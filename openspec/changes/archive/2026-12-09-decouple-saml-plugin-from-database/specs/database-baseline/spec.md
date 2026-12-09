# Spec Delta

## MODIFIED Requirements

### Requirement: 插件不得创建或拥有数据库表

系统 SHALL 由中央 `schema.sql` 拥有所有表结构。插件 MUST NOT 执行 `CREATE TABLE`、`ALTER TABLE`、`DROP TABLE` 或其他 DDL；插件 MUST 通过宿主提供的契约读写宿主拥有的表，MUST NOT 直接使用 JDBC/DataSource、执行 SQL 或依赖自有数据库表。

#### Scenario: 插件源码检查

- **WHEN** 检查认证、应用与通知插件模块
- **THEN** 插件源码 MUST NOT 包含建表或改表语句
- **AND** 插件 MUST NOT 自行初始化数据库结构
- **AND** 插件源码 MUST NOT 包含直接数据库访问代码

#### Scenario: SAML 签名密钥表

- **WHEN** SAML 应用插件需要持久化签名密钥
- **THEN** `plugin_state` MUST 由中央 `schema.sql` 创建
- **AND** 表 MUST 包含 `plugin_id`、`state_scope`、`state_key`、`state_value`，并建立 `(plugin_id, state_scope, state_key)` 唯一键
- **AND** 插件 MUST 只通过 `ApplicationPluginStateStore` 读写该表
- **AND** 插件 MUST NOT 执行 DDL 或直接 SQL

#### Scenario: 插件状态值对宿主不透明

- **WHEN** 检查 `plugin_state` 的宿主实现
- **THEN** 宿主 MUST NOT 解析 `state_value` 的协议语义
- **AND** `state_value` MUST 按不透明文本原样存取

# Spec Delta

## REMOVED Requirements

### Requirement: 通知插件私有状态必须由插件自行管理

**Reason**: 数据库表结构统一由宿主中央 `schema.sql` 维护，插件不得拥有或创建数据库表。通知插件当前没有持久状态，未来如需持久化，应使用宿主提供的存储契约。

**Migration**: 现有通知插件没有私有表，无需数据迁移；后续新增持久状态时改用宿主存储契约，不再在插件内建表。

## ADDED Requirements

### Requirement: 通知插件不得创建或拥有数据库表

系统 SHALL 由宿主中央 `schema.sql` 拥有所有数据库表。通知插件 MUST NOT 执行 `CREATE TABLE`、`ALTER TABLE`、`DROP TABLE` 或其他 DDL，MUST NOT 依赖自有私有表。需要持久状态时，插件 MUST 使用宿主提供的存储契约。

#### Scenario: 插件模块检查

- **WHEN** 检查任一通知插件模块的源码和资源
- **THEN** MUST NOT 包含建表、改表或删表语句
- **AND** MUST NOT 在宿主数据源上自行初始化私有表

#### Scenario: 无持久状态的通知插件

- **WHEN** 通知插件不需要持久化任何状态
- **THEN** 插件 MUST 能在不访问数据库的情况下完成注册与发送
- **AND** 宿主 MUST NOT 强制插件建表

#### Scenario: 未来需要持久状态

- **WHEN** 新增一个需要持久状态的通知插件
- **THEN** 该插件 MUST 通过宿主提供的存储契约读写状态
- **AND** MUST NOT 自行创建数据库表

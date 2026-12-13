# Spec Delta

## MODIFIED Requirements

### Requirement: 用户表结构必须由中央数据库基线维护

系统 SHALL 由中央 `relation/sql/schema.sql` 创建 `ud_user`、`ud_user_credential`、`ud_dept`、`ud_user_dept`、`ud_setting` 及其索引和唯一键；`data.sql` SHALL 写入根部门与演示种子。`identity-hub-user-directory-impl` MUST 保留用户、凭据、组织与用户设置数据的数据访问、业务校验与事务职责。

#### Scenario: 全新数据库启动

- **WHEN** 应用连接一个全新的 MySQL 数据库并启动
- **THEN** 中央 `schema.sql` MUST 创建五张表及其索引
- **AND** 中央 `data.sql` MUST 写入 `id=0` 的根部门、演示用户、凭据和部门关系

#### Scenario: user-directory 不再建表或播种

- **WHEN** 检查 `identity-hub-user-directory-impl` 模块源码
- **THEN** MUST NOT 包含建表、索引或演示种子 SQL
- **AND** 该模块 MUST 只保留数据访问和业务校验实现

#### Scenario: 旧账号表结构

- **WHEN** 应用连接一个仍使用旧 `ud_account` 结构的数据库
- **THEN** 启动 MUST 失败并给出重建开发数据库的明确提示
- **AND** MUST NOT 在旧表上静默运行新查询

### Requirement: 新增用户与组织表不得使用数据库外键

本次新增的 `ud_user`、`ud_user_credential`、`ud_dept`、`ud_user_dept`、`ud_setting` MUST NOT 声明数据库外键。`identity-hub-user-directory-impl` MUST 在业务层校验用户、凭据、部门引用完整性与设置键唯一性，并在同一事务内完成多表写入。

#### Scenario: 建表检查

- **WHEN** 检查五张新表的建表语句
- **THEN** 语句 MUST NOT 包含 `FOREIGN KEY` 或 `REFERENCES`
- **AND** 唯一索引和业务校验 MUST 继续生效

#### Scenario: 创建用户时校验部门

- **WHEN** 创建用户时提交不存在或已归档的主部门或兼职部门
- **THEN** 系统 MUST 拒绝写入
- **AND** MUST NOT 留下部分写入的用户或部门关联

#### Scenario: 归档部门时校验引用

- **WHEN** 归档部门前检查子部门和用户关联
- **THEN** `identity-hub-user-directory-impl` MUST 使用业务查询完成检查
- **AND** MUST NOT 依赖数据库外键级联

## ADDED Requirements

### Requirement: 用户域通用配置必须按键值保存

系统 SHALL 在用户目录域以 `ud_setting` 通用键值表保存用户域配置：每个 `setting_key` MUST 全局唯一，`setting_value` 为文本；新增配置键 MUST 不需要修改表结构。其它宿主域与应用端 MUST NOT 直接读写该表，只能经用户目录公共接口获得解释后的策略视图。

#### Scenario: 新配置键免改表结构

- **WHEN** 用户域新增一类配置（如新的策略段）
- **THEN** 系统 MUST 仅以新键值行保存，`ud_setting` 表结构 MUST 保持不变

#### Scenario: 同键重复写入只留一行

- **WHEN** 同一策略键被连续更新两次
- **THEN** 表中 MUST 只存在该键的一行且值为最后一次写入的值

### Requirement: 密码凭据写入必须执行用户策略

系统 SHALL 在密码凭据写入（建号初始密码、管理员重置、门户自助设密/改密）时统一执行用户策略：先以当前强度表达式校验明文口令，不合规 MUST 拒绝写入；合规后 MUST 在同一事务内写入哈希并重算过期时间。口令校验接口 MAY 报告密码已过期结论，但 MUST NOT 向调用方交付密码哈希或过期时间等凭据内部字段。

#### Scenario: 强度不合规拒绝写入

- **WHEN** 任一设密入口提交不符合当前强度表达式的口令
- **THEN** 系统 MUST 拒绝写入
- **AND** 原有凭据 MUST 保持不变

#### Scenario: 已过期结论不交付凭据材料

- **WHEN** 口令校验命中已过期密码
- **THEN** 校验接口 MUST 只返回已过期结论
- **AND** MUST NOT 返回密码哈希、过期时间或锁定截止时间

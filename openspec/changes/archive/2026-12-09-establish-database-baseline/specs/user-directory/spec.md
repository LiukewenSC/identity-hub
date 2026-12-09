# Spec Delta

## REMOVED Requirements

### Requirement: 用户表初始化与种子数据由用户目录负责

**Reason**: 数据库初始化统一由根目录 `relation/sql/schema.sql` 与 `data.sql` 维护，user-directory 不再拥有建表与种子逻辑。

**Migration**: 四张用户/组织表的 DDL、索引、根部门、演示用户、凭据和部门关系迁移到中央初始化脚本；开发阶段直接删除并重建数据库。

## ADDED Requirements

### Requirement: 用户表结构必须由中央数据库基线维护

系统 SHALL 由中央 `relation/sql/schema.sql` 创建 `ud_user`、`ud_user_credential`、`ud_dept`、`ud_user_dept` 及其索引和唯一键；`data.sql` SHALL 写入根部门与演示种子。`user-directory` MUST 保留用户、凭据和组织数据的数据访问、业务校验与事务职责。

#### Scenario: 全新数据库启动

- **WHEN** 应用连接一个全新的 MySQL 数据库并启动
- **THEN** 中央 `schema.sql` MUST 创建四张表及其索引
- **AND** 中央 `data.sql` MUST 写入 `id=0` 的根部门、演示用户、凭据和部门关系

#### Scenario: user-directory 不再建表或播种

- **WHEN** 检查 `user-directory` 模块源码
- **THEN** MUST NOT 包含建表、索引或演示种子 SQL
- **AND** 该模块 MUST 只保留数据访问和业务校验实现

#### Scenario: 旧账号表结构

- **WHEN** 应用连接一个仍使用旧 `ud_account` 结构的数据库
- **THEN** 启动 MUST 失败并给出重建开发数据库的明确提示
- **AND** MUST NOT 在旧表上静默运行新查询

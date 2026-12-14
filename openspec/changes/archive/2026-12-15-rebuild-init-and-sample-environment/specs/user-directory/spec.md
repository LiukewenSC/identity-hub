# Spec Delta

## MODIFIED Requirements

### Requirement: 用户表结构必须由中央数据库基线维护

系统 SHALL 由中央 `relation/sql/schema.sql` 创建 `ud_user`、`ud_user_credential`、`ud_dept`、`ud_user_dept`、`ud_setting` 及其索引和唯一键。`data.sql` SHALL 写入根部门、种子管理员及其凭据和部门关系；`sample-data.sql` SHALL 写入演示用户、演示部门、演示凭据和部门关系。`identity-hub-user-directory-impl` MUST 保留用户、凭据、组织与用户设置数据的数据访问、业务校验与事务职责。

#### Scenario: 全新数据库启动

- **WHEN** 操作者使用基础初始化脚本连接一个全新的 MySQL 数据库
- **THEN** 中央 `schema.sql` MUST 创建五张表及其索引
- **AND** 中央 `data.sql` MUST 写入 `id=0` 的根部门、种子管理员、凭据和部门关系
- **AND** MUST NOT 写入演示用户或演示部门

#### Scenario: 启用 sample 后写入演示用户

- **WHEN** 操作者在基础初始化后追加执行 `sample-data.sql`
- **THEN** MUST 写入 `user1`、`kewen`、演示部门及其凭据和部门关系
- **AND** 重复执行 MUST NOT 产生重复行

#### Scenario: user-directory 不再建表或播种

- **WHEN** 检查 `identity-hub-user-directory-impl` 模块源码
- **THEN** MUST NOT 包含建表、索引或演示种子 SQL
- **AND** 该模块 MUST 只保留数据访问和业务校验实现

#### Scenario: 旧账号表结构

- **WHEN** 应用连接一个仍使用旧 `ud_account` 结构的数据库
- **THEN** 启动 MUST 失败并给出重建开发数据库的明确提示

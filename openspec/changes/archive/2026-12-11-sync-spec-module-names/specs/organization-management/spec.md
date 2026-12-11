# Spec Delta

## MODIFIED Requirements

### Requirement: 部门管理必须保证引用完整性

本次新增的 `ud_dept`、`ud_user`、`ud_user_credential`、`ud_user_dept` MUST NOT 使用数据库外键。`identity-hub-user-directory-impl` MUST 在创建、修改、归档和分配操作中校验父部门、子部门和用户存在性，并在同一事务内完成相关写入。

#### Scenario: 父部门不存在

- **WHEN** 创建或移动部门时指定的父部门不存在
- **THEN** 系统 MUST 拒绝操作
- **AND** MUST NOT 产生孤立部门

#### Scenario: 归档时的引用检查

- **WHEN** 归档部门前检查子部门和用户关联
- **THEN** 系统 MUST 使用业务查询完成检查
- **AND** MUST NOT 依赖数据库外键级联或约束

#### Scenario: 事务回滚

- **WHEN** 部门更新或用户部门分配在写入过程中失败
- **THEN** 该次操作的所有相关写入 MUST 一起回滚
- **AND** MUST NOT 留下部分更新的层级或关联

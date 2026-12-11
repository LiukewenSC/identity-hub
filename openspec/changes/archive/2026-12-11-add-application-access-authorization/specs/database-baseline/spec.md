# Spec Delta

## ADDED Requirements

### Requirement: 应用准入授权表必须入基线

`schema.sql` MUST 包含 `application_access_grant` 表：列只有 `id`（BIGINT 主键）、`application_plugin_instance_id`（应用实例业务标识）、`subject`（类型恒第一的字符串主体表达式）、`create_time`、`update_time`（毫秒时间戳）。表 MUST NOT 使用数据库外键，MUST NOT 设任何系统引用列（角色型表达式内嵌系统 code，见 `application-access-authorization`）。同一应用内 `(application_plugin_instance_id, subject)` MUST 至多一行。表 MUST 有实际业务读写方，MUST NOT 保留无使用方空表。

#### Scenario: 表结构检查

- **WHEN** 检查中央 `schema.sql`
- **THEN** `application_access_grant` 创建语句 MUST 含上述六列与毫秒时间列
- **AND** MUST NOT 出现 `FOREIGN KEY`

#### Scenario: 重复准入行被存储层拒绝

- **WHEN** 写入第二行与既有行应用与表达式均相同
- **THEN** 存储 MUST 拒绝该行

### Requirement: 内置系统管理员种子必须入基线

`data.sql` MUST 在保留主键区段（`10000-99999`）内写入内置权限系统（`builtin=1`）的种子角色 `platform-admin` 与种子管理员用户（`id=30001`）的用户角色关系，并以新的 `seed_state` 守卫键保证幂等：全新数据库启动两次 MUST 各只产生一行；种子持有者被合法轮换移除（存在其他持有者时）后重启 MUST NOT 复活该关系。种子 MUST NOT 包含任何明文凭据新增项（复用既有种子用户凭据行）。

#### Scenario: 种子幂等

- **WHEN** 服务在全新数据库上启动两次
- **THEN** `platform-admin` 角色与种子用户角色关系 MUST 各只存在一行

#### Scenario: 轮换移除后重启不复活

- **WHEN** 存在第二名持有者时种子用户被移除角色且服务重启
- **THEN** 该用户角色关系 MUST NOT 被重新插入
- **AND** 第二名持有者 MUST 保持有效

# Spec Delta

## REMOVED Requirements

### Requirement: 唯一键必须按业务语义建立

**Reason**: 其"全局唯一默认应用"场景随默认应用机制删除而失效；整条以其余三项部分唯一语义重新发布，通知源、主部门与邮箱/手机号唯一规则保持不变。

**Migration**: 删除 `application_plugin_instance` 的默认标记列及其唯一生成列后，该场景自然消解，无应用再依赖默认唯一性。

## ADDED Requirements

### Requirement: 部分唯一语义必须由数据库表达

系统 SHALL 为业务自然键建立唯一索引，并使用生成列 + 唯一索引表达部分唯一语义。MySQL 唯一索引中的多个 `NULL` 不视为冲突。

#### Scenario: 同插件唯一启用通知源

- **WHEN** 同一通知插件存在多个启用实例
- **THEN** 数据库 MUST 至多允许一个启用实例
- **AND** 冲突写入 MUST 被拒绝

#### Scenario: 每用户唯一主部门

- **WHEN** 同一用户被分配多个主部门
- **THEN** 数据库 MUST 至多允许一个主部门关系
- **AND** 冲突写入 MUST 被拒绝

#### Scenario: 非空邮箱与手机号唯一

- **WHEN** 两个用户填写相同的非空邮箱或手机号
- **THEN** 数据库 MUST 拒绝第二条记录
- **AND** 空邮箱或空手机号 MUST 允许存在多条

### Requirement: 应用实例表不得包含默认标记

`application_plugin_instance` 表 MUST NOT 包含默认应用标记列，`schema.sql` 与 `data.sql` MUST NOT 写入任何默认应用标记。内部系统应用（管理端、用户端）实例 MUST 作为普通种子行写入并使用保留主键区段与 `seed_state` 守卫。

#### Scenario: 表结构检查无默认标记列

- **WHEN** 检查中央 `schema.sql`
- **THEN** `application_plugin_instance` 创建语句 MUST NOT 出现默认标记列
- **AND** `data.sql` MUST NOT 为任何应用实例写入默认标记值

#### Scenario: 系统应用种子幂等

- **WHEN** 服务在全新数据库上启动两次
- **THEN** 管理端与用户端系统应用实例 MUST 各只存在一行
- **AND** 第二次启动 MUST NOT 产生重复种子

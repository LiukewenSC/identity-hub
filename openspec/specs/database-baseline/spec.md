# database-baseline Specification

## Purpose

定义 identity-hub 的统一数据库基线，约束所有持久化表的主键、审计时间、引用完整性、唯一约束、数据库方言、初始化方式，以及雪花主键在 JSON 边界的表示。

## Requirements

### Requirement: 所有持久化表必须使用 bigint 主键

系统 SHALL 为每张持久化表定义 `id BIGINT` 主键。表 MUST NOT 使用 UUID、字符串自然键或数据库自增整数作为主键。

#### Scenario: 表结构检查

- **WHEN** 检查中央 `schema.sql` 中的每张表
- **THEN** 每张表 MUST 包含 `id BIGINT` 主键
- **AND** MUST NOT 出现 UUID 主键或 `AUTO_INCREMENT` 主键

#### Scenario: 自然键不替代主键

- **WHEN** 表需要业务自然键
- **THEN** 自然键 MUST 作为普通列建立唯一索引
- **AND** MUST NOT 取代 `id` 主键
### Requirement: 运行时主键必须使用雪花算法

系统 SHALL 在应用创建业务记录时生成雪花 `long` 主键，MUST NOT 依赖数据库自增或数据库函数生成业务主键。

#### Scenario: 创建业务记录

- **WHEN** 应用创建用户、部门、应用实例、认证源实例或通知源实例
- **THEN** 主键 MUST 由应用侧雪花生成器生成
- **AND** 生成值 MUST 为正的 64 位整数

#### Scenario: 多实例部署

- **WHEN** 多个应用实例连接同一个数据库
- **THEN** 每个实例 MUST 使用互不相同的 worker 标识
- **AND** 不同实例生成的雪花主键 MUST NOT 冲突
### Requirement: 初始化种子必须使用保留主键区段

系统 SHALL 为初始化脚本中的固定数据分配主键：基础种子按表从 `10001` 开始顺序分配，sample 种子按表从 `100001` 开始顺序分配，两个号段互不复用；根部门 `id=0` 是唯一低于 `10001` 的例外。运行时业务数据 MUST NOT 使用 `10000-99999` 保留区段（基础种子号段）。

#### Scenario: 种子主键检查

- **WHEN** 检查 `data.sql` 与 `sample-data.sql` 中插入的初始化行
- **THEN** 除根部门外，每张表基础种子的第一个种子行 `id` MUST 为 `10001`
- **AND** 每张表 sample 种子的第一个种子行 `id` MUST 为 `100001`
- **AND** 同一表内种子 `id` MUST 唯一
- **AND** 运行时生成的主键 MUST NOT 与 `10000-99999` 区段重叠

#### Scenario: 基础与 sample 行共存

- **WHEN** 同时执行基础种子与 sample 种子
- **THEN** sample 行 MUST 从 `100001` 起编号
- **AND** MUST NOT 出现同一表内主键冲突
- **AND** 后续新增基础种子行 MUST NOT 要求 sample 行改号，反之亦然

#### Scenario: 根部门例外

- **WHEN** 初始化根部门
- **THEN** 根部门 `id` MUST 为 `0`
- **AND** 根部门 `parent_id` MUST 为 `NULL`
### Requirement: 数据库标识不得使用 UUID

系统 MUST NOT 在持久化表或表间关联中使用 UUID 作为数据库标识。实例间引用 MUST 使用 `bigint` 主键或稳定业务标识；一次性不透明令牌可以继续使用 UUID。

#### Scenario: 表结构不含 UUID 标识

- **WHEN** 检查中央 `schema.sql`
- **THEN** MUST NOT 出现 `*_uuid` 列或 UUID 主键
- **AND** 表间关联 MUST 使用 `bigint` 或业务标识

#### Scenario: 缓存与契约不引用 UUID 主键

- **WHEN** 认证轨迹、登录态或登录会话引用认证源实例
- **THEN** MUST 使用认证源实例业务标识
- **AND** MUST NOT 使用已删除的实例 UUID 字段
### Requirement: 所有表必须包含毫秒审计时间

系统 SHALL 为每张持久化表定义 `create_time` 与 `update_time`，类型 `BIGINT`，存储 epoch 毫秒。更新业务记录时 MUST 同步刷新 `update_time`。

#### Scenario: 表结构检查

- **WHEN** 检查中央 `schema.sql`
- **THEN** 每张表 MUST 包含 `create_time` 和 `update_time`
- **AND** 两列 MUST 为 `BIGINT NOT NULL`

#### Scenario: 更新刷新时间

- **WHEN** 业务记录被更新
- **THEN** `update_time` MUST 大于或等于原值
- **AND** `create_time` MUST 保持不变
### Requirement: 所有表不得使用数据库外键

系统 MUST NOT 在持久化表中声明 `FOREIGN KEY` 或 `REFERENCES`。引用完整性 MUST 由业务层校验和事务保证。

#### Scenario: 表结构检查

- **WHEN** 检查中央 `schema.sql`
- **THEN** MUST NOT 出现 `FOREIGN KEY` 或 `REFERENCES`
- **AND** 用户、凭据、部门、关系表的引用校验 MUST 在业务层完成

#### Scenario: 引用写入失败

- **WHEN** 业务层发现引用的用户、部门或实例不存在
- **THEN** 写入 MUST 被拒绝
- **AND** MUST NOT 留下部分写入
### Requirement: 数据库只支持 MySQL 8

系统 SHALL 使用 MySQL 8 作为唯一支持的数据库。运行时、开发与测试 MUST NOT 依赖 SQLite；测试 MUST 使用固定 MySQL 实例并为每个测试类创建独立 schema。

#### Scenario: 运行时依赖检查

- **WHEN** 检查运行时依赖和配置
- **THEN** MUST 只包含 MySQL JDBC 驱动
- **AND** MUST NOT 包含 SQLite JDBC 驱动或 SQLite 连接串

#### Scenario: 测试数据库隔离

- **WHEN** 一个测试类开始执行
- **THEN** 测试 MUST 创建独立 schema 并执行中央 `schema.sql` / `data.sql`
- **AND** 测试结束后 MUST 删除该 schema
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
### Requirement: 雪花 ID 必须通过注解转换为 JSON 字符串

系统 SHALL 对请求和返回 DTO 中标注 `@JsonLongString` 的 `long`、`Long` 及其集合字段，在 JSON 边界序列化为字符串并接受字符串或数字反序列化。未标注的数字字段 MUST 保持数字。

#### Scenario: 返回雪花 ID

- **WHEN** 管理端查询用户或部门详情
- **THEN** 标注字段 MUST 序列化为字符串
- **AND** 未标注的 `total`、`userCount`、时间戳 MUST 保持数字

#### Scenario: 接收字符串 ID

- **WHEN** 前端提交字符串形式的用户 ID、部门 ID 或父部门 ID
- **THEN** 服务端 MUST 正确反序列化为 `long` / `Long`
- **AND** MUST NOT 因字符串类型拒绝请求

#### Scenario: 协议数字不受影响

- **WHEN** OIDC 或 OAuth2 端点返回 `expires_in` 等协议数字
- **THEN** 这些字段 MUST 保持数字
- **AND** MUST NOT 因雪花 ID 转换规则被序列化为字符串
### Requirement: 不得保留未使用表

系统 SHALL 保持 `schema.sql` 中的表与代码使用方一致，MUST NOT 保留没有业务读写方的表。开发阶段调整表结构时 MUST 直接删除并重建开发数据库。

#### Scenario: 表清单检查

- **WHEN** 检查中央 `schema.sql`
- **THEN** 每张表 MUST 有明确的仓储、Mapper 或初始化用途
- **AND** MUST NOT 出现已废弃的历史表

#### Scenario: 开发库结构变更

- **WHEN** 开发阶段的表结构发生变化
- **THEN** 开发者 MUST 删除并重建开发数据库
- **AND** MUST NOT 依赖自动迁移保留旧表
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

`data.sql` MUST 在 `10001` 起的主键区段内写入内置权限系统（`builtin=1`）的种子角色 `platform-admin` 与种子管理员用户（`id=10001`）的用户角色关系，并以新的 `seed_state` 守卫键保证幂等：全新数据库执行两次 MUST 各只产生一行；种子持有者被合法轮换移除（存在其他持有者时）后再次执行 MUST NOT 复活该关系。种子 MUST NOT 包含任何明文凭据新增项（复用既有种子用户凭据行）。

#### Scenario: 种子幂等

- **WHEN** 操作者在全新数据库上执行两次基础初始化
- **THEN** `platform-admin` 角色与种子用户角色关系 MUST 各只存在一行

#### Scenario: 轮换移除后重启不复活

- **WHEN** 存在第二名持有者时种子用户被移除角色且再次执行初始化
- **THEN** 该用户角色关系 MUST NOT 被重新插入
- **AND** 第二名持有者 MUST 保持有效
### Requirement: 内置 RBAC 种子必须入基线

`data.sql` MUST 在各表 `10001` 起的主键区段内以新的 `seed_state` 守卫键写入内置系统的分工角色（`hr-admin`、`audit-admin`、`plugin-admin`、`permission-admin`）、功能目录、菜单树、功能授权与管理端应用的对应准入行，并与 `platform-admin` 的 `*` 种子授权同批落地。种子块 MUST 只追加不改动已发布守卫块内容：已有数据库再次执行基础初始化 MUST 补齐种子且不重复，执行两次 MUST 各表只产生一行；分工角色种子 MUST NOT 包含任何用户角色关系行（播种管理员除外既有 `platform-admin` 关系）。

#### Scenario: 已有数据库追加补种

- **WHEN** 操作者在已初始化（但无内置 RBAC 种子）的数据库上执行基础初始化
- **THEN** 分工角色、功能、菜单、授权与准入行 MUST 被补齐
- **AND** 既有业务数据 MUST 保持不变

#### Scenario: 补种幂等

- **WHEN** 操作者连续执行两次基础初始化
- **THEN** 本种子涉及的各表行 MUST 只存在一份

#### Scenario: 种子不预置分工角色持有者

- **WHEN** 初始化完成
- **THEN** `authz_user_role` 中 MUST NOT 存在分工角色的任何行

# user-directory Specification

## Purpose

定义用户身份目录与密码凭据数据的封装边界，使主模块和认证插件通过稳定接口查询用户、账号状态和密码凭据，而不直接访问用户表。

## Requirements

### Requirement: 用户目录必须封装用户数据访问

系统 SHALL 由 `identity-hub-user-directory-impl` 统一拥有 `ud_user`、`ud_user_credential`、`ud_dept`、`ud_user_dept` 及其数据访问实现。宿主模块与宿主适配器 MUST 通过 `identity-hub-user-directory-api` 的公共接口查询或修改用户、凭据和组织数据，MUST NOT 直接查询或修改这些表；认证插件 MUST NOT 直接调用用户目录公共接口，只能通过认证契约模块定义的宿主回调获得本地账号（回调由宿主适配器以用户目录接口实现）。

#### Scenario: 主模块查询用户

- **WHEN** 主模块需要按用户数字 ID 获取用户名或账号状态
- **THEN** 主模块 MUST 调用 `UserDirectory` 的查询方法
- **AND** MUST NOT 出现对 `ud_user` 的直接 SQL

#### Scenario: 管理端写入用户

- **WHEN** 管理端创建、修改、归档用户或调整用户部门
- **THEN** 管理端 MUST 调用 `identity-hub-user-directory-api` 的用户管理接口
- **AND** MUST NOT 直接写入 `ud_user`、`ud_user_credential` 或 `ud_user_dept`

#### Scenario: 外部模块绕过接口

- **WHEN** 构建期检查 `identity-hub-user-directory-impl` 之外的模块
- **THEN** 这些模块 MUST NOT 引用用户目录 impl 模块的任何类型
- **AND** 用户、凭据和组织数据访问 MUST 只出现在 `identity-hub-user-directory-impl` 内部

### Requirement: 用户查询必须返回身份与账号状态

系统 SHALL 提供按数字 ID、工号、用户名、邮箱和手机号查询用户的能力，并返回包含数字 ID、工号、用户名、显示名、邮箱、手机号、启用状态、锁定状态和归档状态的只读视图。数字 ID MUST 只用于系统内部关联，MUST NOT 作为对外身份键。

#### Scenario: 按用户名命中用户

- **WHEN** 调用方按用户名查询一个存在的用户
- **THEN** 返回结果 MUST 包含该用户的数字 ID、工号、用户名、显示名和账号状态

#### Scenario: 按工号命中用户

- **WHEN** 调用方按工号查询一个存在的用户
- **THEN** 返回结果 MUST 包含该用户的数字 ID、工号、用户名、显示名和账号状态

#### Scenario: 按数字 ID 命中用户

- **WHEN** 主模块按数字 ID 查询一个存在的用户
- **THEN** 返回结果 MUST 包含该用户的工号、用户名、显示名和账号状态
- **AND** 数字 ID MUST 只用于内部查询与关联

#### Scenario: 用户不存在

- **WHEN** 调用方按任意受支持字段查询一个不存在的用户
- **THEN** 返回结果 MUST 为空
- **AND** MUST NOT 自动创建用户

### Requirement: 密码凭据必须通过独立接口读取

系统 SHALL 通过独立的密码凭据接口只向宿主口令校验适配器提供密码哈希和凭据启用状态，适配器以布尔校验结果回复认证插件；认证插件 MUST NOT 获得密码哈希。通用用户视图 MUST NOT 包含密码哈希；密码哈希 MUST NOT 出现在认证结果、认证轨迹、登录会话或管理响应中。

#### Scenario: 密码插件读取凭据

- **WHEN** 宿主口令校验回调需要校验某个用户的密码
- **THEN** 适配器 MUST 通过密码凭据接口按用户数字 ID 读取密码哈希
- **AND** MUST 读取凭据启用状态
- **AND** MUST 只向插件返回校验成败，MUST NOT 向插件交付密码哈希

#### Scenario: 通用用户视图不含密码材料

- **WHEN** 主模块或非校验适配器查询用户
- **THEN** 返回的用户视图 MUST NOT 包含密码哈希字段
- **AND** 调用方 MUST NOT 通过用户查询接口获得密码材料

#### Scenario: 凭据不存在

- **WHEN** 适配器按用户数字 ID 读取密码凭据但用户没有凭据记录
- **THEN** 凭据接口 MUST 返回空结果
- **AND** 校验 MUST 按认证失败处理

### Requirement: 用户目录必须保持认证协议中立

`identity-hub-user-directory-impl` MUST 只提供身份目录与密码凭据读取能力，MUST NOT 依赖具体认证协议、认证插件实现或认证轨迹类型。OIDC sub、SAML NameID 等协议主体到本地账号的映射 MUST 保留在宿主侧。

#### Scenario: OIDC 与密码共用用户目录

- **WHEN** OIDC 与密码认证都需要定位本地用户
- **THEN** 宿主侧账号解析与口令校验适配器 MUST 复用同一个用户目录接口
- **AND** 用户目录 MUST NOT 包含 OIDC 或密码协议分支

#### Scenario: 协议主体映射

- **WHEN** 宿主需要把 OIDC sub 或 SAML NameID 映射到本地账号
- **THEN** 宿主 MUST 按认证源实例配置完成映射
- **AND** MUST 通过用户目录的字段查询定位账号
- **AND** 用户目录 MUST NOT 解释协议主体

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
- **AND** MUST NOT 在旧表上静默运行新查询

### Requirement: 非空手机号必须唯一映射本地账号

系统 SHALL 保证用户账号表中非空手机号唯一；一个手机号 MUST 至多对应一个本地账号。手机号为空时 MUST 允许存在多条账号记录。按手机号查询 MUST 返回零个或一个账号，MUST NOT 返回多个。

#### Scenario: 重复手机号写入

- **WHEN** 尝试写入与现有账号相同的非空手机号
- **THEN** 用户目录 MUST 拒绝写入
- **AND** MUST NOT 产生两个可按同一手机号查询到的账号

#### Scenario: 多个账号未填写手机号

- **WHEN** 多个账号未填写手机号
- **THEN** 用户目录 MUST 允许这些账号同时存在
- **AND** 按手机号查询 MUST 返回空结果

#### Scenario: 短信登录按手机号定位

- **WHEN** 宿主回调按规范化手机号查询本地账号
- **THEN** 用户目录 MUST 返回唯一的账号或空结果
- **AND** MUST NOT 自动创建账号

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

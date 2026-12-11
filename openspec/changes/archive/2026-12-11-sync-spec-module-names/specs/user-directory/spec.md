# Spec Delta

## MODIFIED Requirements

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

系统 SHALL 由中央 `relation/sql/schema.sql` 创建 `ud_user`、`ud_user_credential`、`ud_dept`、`ud_user_dept` 及其索引和唯一键；`data.sql` SHALL 写入根部门与演示种子。`identity-hub-user-directory-impl` MUST 保留用户、凭据和组织数据的数据访问、业务校验与事务职责。

#### Scenario: 全新数据库启动

- **WHEN** 应用连接一个全新的 MySQL 数据库并启动
- **THEN** 中央 `schema.sql` MUST 创建四张表及其索引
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

本次新增的 `ud_user`、`ud_user_credential`、`ud_dept`、`ud_user_dept` MUST NOT 声明数据库外键。`identity-hub-user-directory-impl` MUST 在业务层校验用户、凭据和部门引用完整性，并在同一事务内完成多表写入。

#### Scenario: 建表检查

- **WHEN** 检查四张新表的建表语句
- **THEN** 语句 MUST NOT 包含 `FOREIGN KEY` 或 `REFERENCES`
- **AND** 唯一索引和业务校验 MUST 继续生效

#### Scenario: 创建用户时校验部门

- **WHEN** 创建用户时提交不存在或已归档的主部门或兼职部门
- **THEN** `identity-hub-user-directory-impl` MUST 拒绝写入
- **AND** MUST NOT 留下部分写入的用户或部门关系

#### Scenario: 归档部门时校验引用

- **WHEN** 归档部门前检查子部门和用户关联
- **THEN** `identity-hub-user-directory-impl` MUST 使用业务查询完成检查
- **AND** MUST NOT 依赖数据库外键级联

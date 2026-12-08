# user-directory Specification

## Purpose

定义用户身份目录与密码凭据数据的封装边界，使主模块和认证插件通过稳定接口查询用户、账号状态和密码凭据，而不直接访问用户表。

## Requirements

### Requirement: 用户目录必须封装用户数据访问

系统 SHALL 由 `user-directory` 统一拥有用户账号表及其数据访问实现；未来的组织机构表在引入时 MUST 同样归 `user-directory` 所有。主模块、认证插件和其他调用方 MUST 通过 `UserDirectory` 接口查询用户，MUST NOT 直接查询或修改用户账号表。

#### Scenario: 主模块查询用户

- **WHEN** 主模块需要按用户 UUID 获取用户名或账号状态
- **THEN** 主模块 MUST 调用 `UserDirectory` 的查询方法
- **AND** MUST NOT 出现对用户账号表的直接 SQL

#### Scenario: 外部模块绕过接口

- **WHEN** 构建期检查 `user-directory` 之外的模块
- **THEN** 这些模块 MUST NOT 引用用户目录的内部实现包
- **AND** 用户数据访问 MUST 只出现在 `user-directory` 内部

### Requirement: 用户查询必须返回身份与账号状态

系统 SHALL 提供按用户名、UUID、邮箱和手机号查询用户的能力，并返回包含用户 UUID、用户名、显示名、邮箱、手机号、启用状态、锁定状态和归档状态的只读视图。

#### Scenario: 按用户名命中用户

- **WHEN** 调用方按用户名查询一个存在的用户
- **THEN** 返回结果 MUST 包含该用户的 UUID、用户名、显示名和账号状态

#### Scenario: 用户不存在

- **WHEN** 调用方按任意受支持字段查询一个不存在的用户
- **THEN** 返回结果 MUST 为空
- **AND** MUST NOT 自动创建账号

### Requirement: 密码凭据必须通过独立接口读取

系统 SHALL 通过独立的密码凭据接口向密码认证插件提供密码哈希。通用用户视图 MUST NOT 包含密码哈希；密码哈希 MUST NOT 出现在认证结果、认证轨迹或登录会话中。

#### Scenario: 密码插件读取凭据

- **WHEN** 密码插件需要校验某个用户的密码
- **THEN** 密码插件 MUST 通过密码凭据接口按用户 UUID 读取密码哈希

#### Scenario: 通用用户视图不含密码材料

- **WHEN** 主模块或非密码插件查询用户
- **THEN** 返回的用户视图 MUST NOT 包含密码哈希字段
- **AND** 调用方 MUST NOT 通过用户查询接口获得密码材料

#### Scenario: 凭据不存在

- **WHEN** 密码插件按用户 UUID 读取密码凭据但用户没有凭据记录
- **THEN** 凭据接口 MUST 返回空结果
- **AND** 密码插件 MUST 按认证失败处理

### Requirement: 用户目录必须保持认证协议中立

`user-directory` MUST 只提供身份目录与密码凭据读取能力，MUST NOT 依赖具体认证协议、认证插件实现或认证轨迹类型。OIDC sub、SAML NameID 等协议主体到本地账号的映射 MUST 保留在宿主侧。

#### Scenario: OIDC 与密码共用用户目录

- **WHEN** OIDC 插件和密码插件都需要定位本地用户
- **THEN** 两者 MUST 复用同一个用户目录接口
- **AND** 用户目录 MUST NOT 包含 OIDC 或密码协议分支

#### Scenario: 协议主体映射

- **WHEN** 宿主需要把 OIDC sub 或 SAML NameID 映射到本地账号
- **THEN** 宿主 MUST 按认证源实例配置完成映射
- **AND** MUST 通过用户目录的字段查询定位账号
- **AND** 用户目录 MUST NOT 解释协议主体

### Requirement: 用户表初始化与种子数据由用户目录负责

`user-directory` SHALL 负责用户账号表的建表与演示种子数据初始化；组织机构表在引入时 MUST 同样由 `user-directory` 建表。宿主建表脚本和种子脚本 MUST NOT 再包含用户账号表或用户种子数据。

#### Scenario: 全新数据库启动

- **WHEN** 应用连接一个全新的数据库并启动
- **THEN** `user-directory` MUST 创建用户账号表
- **AND** MUST 写入演示用户与密码凭据

#### Scenario: 宿主建表脚本不再拥有用户表

- **WHEN** 检查宿主的建表脚本和种子脚本
- **THEN** 它们 MUST NOT 创建用户账号表
- **AND** MUST NOT 插入用户账号数据

### Requirement: 非空手机号必须唯一映射本地账号

系统 SHALL 保证用户账号表中非空手机号唯一；一个手机号 MUST 至多对应一个本地账号。手机号为空时 MUST 允许存在多条账号记录。按手机号查询 MUST 返回零个或一个账号，MUST NOT 返回多个。

#### Scenario: 重复手机号写入

- **WHEN** 尝试写入与现有账号相同的非空手机号
- **THEN** 用户目录 MUST 拒绝写入
- **AND** MUST NOT 产生两个可按同一手机号查询到的账号

#### Scenario: 多个账号未填写手机号

- **WHEN** 多个账号的手机号均为空
- **THEN** 用户目录 MUST 允许这些账号同时存在
- **AND** 按手机号查询 MUST 返回空结果

#### Scenario: 短信登录按手机号定位

- **WHEN** 短信验证码插件按规范化手机号查询本地账号
- **THEN** 用户目录 MUST 返回唯一的账号或空结果
- **AND** MUST NOT 自动创建账号

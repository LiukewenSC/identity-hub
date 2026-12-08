# local-user-field-mapping Specification

## Purpose

定义外部认证协议主体与本地账号之间的直接字段映射契约，使 OIDC、SAML 等协议无需显式外部身份绑定表即可定位本地账号，并保持未匹配拒绝和账号状态校验。

## Requirements

### Requirement: 协议主体必须按实例配置映射本地字段

系统 SHALL 根据认证源实例的 `user_field_mapping` 将协议主体映射到本地用户字段。映射值 MUST 限制为 `employeeNo`、`username`、`email` 或 `phone`；旧的 `uuid` 和 `id` MUST 被拒绝。OIDC 的主体 MUST 使用 ID Token 的 `sub`，SAML 的主体 MUST 使用 `NameID`。

#### Scenario: OIDC sub 映射工号

- **WHEN** OIDC 实例的 `user_field_mapping` 为 `employeeNo`，且 ID Token 的 `sub` 为 `E0001`
- **THEN** 系统 MUST 查询工号为 `E0001` 的本地用户

#### Scenario: OIDC sub 映射用户名

- **WHEN** OIDC 实例的 `user_field_mapping` 为 `username`，且 ID Token 的 `sub` 为 `admin`
- **THEN** 系统 MUST 查询本地用户名为 `admin` 的用户

#### Scenario: SAML NameID 映射邮箱

- **WHEN** SAML 实例的 `user_field_mapping` 为 `email`，且 `NameID` 为 `admin@example.com`
- **THEN** 系统 MUST 查询本地邮箱为 `admin@example.com` 的用户

#### Scenario: 旧 uuid 或 id 映射

- **WHEN** 认证源实例配置的 `user_field_mapping` 为 `uuid` 或 `id`
- **THEN** 系统 MUST 拒绝认证
- **AND** MUST NOT 回退到用户名或其他字段

#### Scenario: 非法映射字段

- **WHEN** 认证源实例的 `user_field_mapping` 不在受支持白名单内
- **THEN** 系统 MUST 拒绝认证
- **AND** MUST NOT 将映射值作为 SQL 字段名直接执行

### Requirement: 本地用户定位不得依赖显式外部身份绑定

系统 MUST NOT 使用 `external_identity` 表或等价绑定记录定位本地账号。issuer MUST NOT 参与本地用户查询，但对应协议仍 MUST 在身份令牌或断言校验阶段验证 issuer。

#### Scenario: 相同 sub 在不同实例映射同一本地字段

- **WHEN** 两个 OIDC 实例的 `user_field_mapping` 都为 `username`，且各自 ID Token 的 `sub` 都为 `admin`
- **THEN** 两个实例 MUST 都映射到本地用户名为 `admin` 的账号

#### Scenario: 不存在的本地映射

- **WHEN** 协议主体在配置的本地字段中不存在
- **THEN** 系统 MUST 拒绝登录，MUST NOT 自动创建账号，MUST NOT 建立登录会话

### Requirement: 映射命中后仍必须校验本地账号状态

系统 MUST 在映射到本地账号后继续执行现有账号状态校验。账号被禁用、锁定或归档时，系统 MUST 拒绝建立登录会话。

#### Scenario: 映射账号被禁用

- **WHEN** 协议主体映射到的本地账号已被禁用
- **THEN** 系统 MUST 拒绝登录
- **AND** MUST NOT 消费已认证轨迹或建立会话

### Requirement: 用户映射必须支持未来 SSO 协议复用

本地用户映射契约 MUST 与具体协议解耦。未来 SAML 或其他 SSO 插件 MUST 能复用同一映射能力，MUST NOT 要求修改登录状态机、trace 消费或会话建立流程。

#### Scenario: 新增 SAML 插件复用映射

- **WHEN** 系统新增一个 SAML 认证源实例并配置 `user_field_mapping`
- **THEN** SAML 插件 MUST 能将 `NameID` 映射到本地账号
- **AND** 登录完成接口、状态机会话和结果获取流程 MUST 保持不变

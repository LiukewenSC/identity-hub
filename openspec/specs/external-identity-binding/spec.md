# external-identity-binding Specification

## Purpose

定义外部身份提供方中的主体如何显式绑定到本地账号，确保 OIDC 与未来 SAML 使用一致、可审计且不自动扩张权限的身份映射契约。

## Requirements

### Requirement: 外部身份必须通过显式绑定映射本地账号

系统 SHALL 使用认证源标识、issuer 和外部主体标识共同定位本地账号。OIDC 的外部主体标识 MUST 使用 ID Token 的 `sub`，MUST NOT 仅凭用户名或邮箱完成认证。

#### Scenario: 已绑定 OIDC 主体登录

- **WHEN** OIDC 回调得到 `auth_id + issuer + sub` 组合，且该组合存在有效绑定
- **THEN** 系统 MUST 使用绑定对应的本地账号完成登录

#### Scenario: 相同用户名但不同 issuer

- **WHEN** 外部身份的 preferred_username 与某本地账号相同，但 issuer 不同且没有对应绑定
- **THEN** 系统 MUST 拒绝登录，MUST NOT 仅凭用户名匹配账号

### Requirement: 未绑定外部身份必须拒绝且不得自动建号

当外部身份没有有效绑定时，系统 MUST 拒绝登录，MUST NOT 自动创建本地账号，MUST NOT 复用同名本地账号。

#### Scenario: 未绑定用户尝试登录

- **WHEN** IdP 用户通过 OIDC 认证成功，但本地不存在对应外部身份绑定
- **THEN** 系统 MUST 返回明确的未绑定身份错误，MUST NOT 建立登录会话

### Requirement: 本地账号状态必须决定绑定是否可用

即使外部身份已绑定，本地账号被禁用、锁定或归档时，系统 MUST 拒绝建立登录会话。

#### Scenario: 绑定的本地账号被禁用

- **WHEN** 已绑定外部用户登录，但对应本地账号处于禁用状态
- **THEN** 系统 MUST 拒绝登录，MUST NOT 建立会话

#### Scenario: 账号校验失败不得消费成功轨迹

- **WHEN** 完成认证时发现本地账号不可用
- **THEN** 系统 MUST NOT 消费已认证轨迹，MUST NOT 建立会话，以便错误配置修复后可重新处理

### Requirement: 身份绑定必须支持未来 SAML 复用

身份绑定契约 SHALL 与具体协议解耦。未来 SAML 认证源 MUST 能使用其 issuer 与 NameID 复用同一绑定模型，MUST NOT 要求修改登录状态机或会话流程。

#### Scenario: SAML 主体复用绑定

- **WHEN** 未来 SAML 认证源返回与某条绑定一致的 issuer 和 NameID
- **THEN** 系统 MUST 能解析到同一本地账号，且无需新增 OIDC 专属主流程分支

### Requirement: 初始演示身份必须显式绑定

系统 SHALL 为本地 `idp-simple` 的 `admin` 主体预置一条显式绑定，使该外部账号映射到现有本地 `admin` 账号。该绑定 MUST NOT 通过运行时通配符或自动注册生成。

#### Scenario: idp-simple admin 登录

- **WHEN** 用户通过 `http://localhost:9010` 的 OIDC 认证源登录，且 ID Token 的 `sub` 为 `admin`
- **THEN** 系统 MUST 映射到本地 `admin` 账号并允许其完成登录

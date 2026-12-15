# Spec Delta

## MODIFIED Requirements

### Requirement: 管理端准入必须持有内置系统管理员角色

管理端应用（`identity-hub-admin`）的授权签发 MUST 在签发凭据之前判定当前用户是否持有内置权限系统（按 `builtin=1` 解析）中管理端准入角色集合内的任一角色：该集合由管理端应用的 `ROLE` 型准入行定义，种子默认包含系统管理员（`platform-admin`）、人力资源管理员（`hr-admin`）、审计管理员（`audit-admin`）、插件管理员（`plugin-admin`）与权限系统管理员（`permission-admin`）五个内置角色。用户 MUST 存在、已启用、未锁定、未归档且在内置系统持有集合内角色。未持有集合内任一角色的用户 MUST 被拒绝，MUST NOT 签发管理端授权码，MUST NOT 因其能进入用户端或任何普通应用而放行。用户端应用（`identity-hub-portal`）MUST NOT 应用该判定，仍只要求已完成登录。判定通过的后续行为（回跳、换码、端内会话建立）MUST 保持不变。

#### Scenario: 系统管理员可进入管理端

- **WHEN** 持有内置系统管理员角色的用户经管理端授权端点完成登录
- **THEN** 系统 MUST 签发授权码并允许其进入管理端

#### Scenario: 准入角色集合内的其他角色可进入管理端

- **WHEN** 用户持有集合内非 platform-admin 的角色（且该行仍在集合内）并经管理端授权端点完成登录
- **THEN** 系统 MUST 签发授权码并允许其进入管理端

#### Scenario: 分工角色持有者可进入管理端

- **WHEN** 用户在初始化后被分配 `hr-admin` 角色并经管理端授权端点完成登录
- **THEN** 系统 MUST 签发授权码并允许其进入管理端
- **AND** 其可见菜单与可调用接口 MUST 仅为该角色授权范围

#### Scenario: 普通已认证用户进入管理端被拒

- **WHEN** 未持有集合内任一角色的已认证用户经管理端授权端点尝试进入管理端
- **THEN** 系统 MUST 拒绝签发并返回 `APP_ACCESS_DENIED`
- **AND** MUST NOT 建立管理端会话

#### Scenario: 普通用户仍可进入用户端

- **WHEN** 同一普通已认证用户经用户端授权端点进入用户端
- **THEN** 系统 MUST 允许其进入门户
- **AND** MUST NOT 因缺少管理员角色拒绝

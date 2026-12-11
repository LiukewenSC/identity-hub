# Spec Delta

## ADDED Requirements

### Requirement: 管理端准入必须持有内置系统管理员角色

管理端应用（`identity-hub-admin`）的授权签发 MUST 在签发凭据之前判定当前用户是否持有内置权限系统（按 `builtin=1` 解析）的系统管理员角色（`platform-admin`）：用户 MUST 存在、已启用、未锁定、未归档且在内置系统持有该角色。未持有该角色的用户 MUST 被拒绝，MUST NOT 签发管理端授权码，MUST NOT 因其能进入用户端或任何普通应用而放行。用户端应用（`identity-hub-portal`）MUST NOT 应用该判定，仍只要求已完成登录。判定通过的后续行为（回跳、换码、端内会话建立）MUST 保持不变。

#### Scenario: 系统管理员可进入管理端

- **WHEN** 持有内置系统管理员角色的用户经管理端授权端点完成登录
- **THEN** 系统 MUST 签发授权码并允许其进入管理端

#### Scenario: 普通已认证用户进入管理端被拒

- **WHEN** 未持有该角色的已认证用户经管理端授权端点尝试进入管理端
- **THEN** 系统 MUST 拒绝签发并返回 `APP_ACCESS_DENIED`
- **AND** MUST NOT 建立管理端会话

#### Scenario: 普通用户仍可进入用户端

- **WHEN** 同一普通已认证用户经用户端授权端点进入用户端
- **THEN** 系统 MUST 允许其进入门户
- **AND** MUST NOT 因缺少管理员角色拒绝

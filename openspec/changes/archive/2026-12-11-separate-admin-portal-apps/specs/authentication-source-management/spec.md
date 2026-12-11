# Spec Delta

## REMOVED Requirements

### Requirement: 管理接口必须受静态令牌保护

**Reason**: 管理端改走标准 OIDC 登录并定位到登录人，静态令牌不再作为管理接口准入凭据。

**Migration**: 删除 `X-Admin-Token` 校验与 `IDENTITY_HUB_ADMIN_TOKEN` 配置；管理接口改由管理端登录会话保护，无有效会话返回 401。

## ADDED Requirements

### Requirement: 管理接口必须受登录会话保护

系统 SHALL 要求所有 `/api/admin/**` 请求携带有效的管理端登录会话。无会话或会话失效 MUST 返回 401 并拒绝请求，响应 MUST NOT 返回任何管理数据。公开登录与应用授权接口 MUST NOT 受管理会话要求影响。管理接口 MUST NOT 再接受静态令牌作为准入凭据。

#### Scenario: 已登录访问

- **WHEN** 请求携带有效的管理端登录会话
- **THEN** 系统 MUST 允许请求进入管理接口

#### Scenario: 会话缺失或失效

- **WHEN** 请求未携带管理端会话或会话已失效
- **THEN** 系统 MUST 返回 401 并拒绝请求
- **AND** 响应 MUST NOT 包含管理数据

#### Scenario: 公开接口不受影响

- **WHEN** 请求未携带管理端会话
- **THEN** 公开登录接口与应用授权接口 MUST 保持可用

# Spec Delta

## REMOVED Requirements

### Requirement: 权限系统管理接口必须受管理面保护

**Reason**: 管理端改走标准 OIDC 登录并定位到登录人，权限系统管理接口不再以静态令牌准入；未配置令牌返回 503 的语义随之废弃。

**Migration**: 删除 `X-Admin-Token` 校验；接口改由管理端登录会话保护，无有效会话返回 401。本期不做功能级授权判定，后续应用授权变更再叠加判定层。

## ADDED Requirements

### Requirement: 权限系统管理接口必须受登录会话保护

所有 `/api/admin/v1/permission-systems/**` 请求 MUST 携带有效的管理端登录会话。无会话或会话失效 MUST 返回 401 且 MUST NOT 返回任何授权数据；公开认证与应用授权接口 MUST NOT 受影响；响应 MUST NOT 返回敏感配置。本期只校验登录会话存在，不做功能级授权判定。

#### Scenario: 已登录访问

- **WHEN** 请求携带有效的管理端登录会话
- **THEN** 系统 MUST 允许请求进入权限系统管理接口

#### Scenario: 会话缺失或失效

- **WHEN** 请求权限系统管理接口未携带会话或会话已失效
- **THEN** 系统 MUST 返回 401
- **AND** MUST NOT 返回授权数据

#### Scenario: 公开接口不受影响

- **WHEN** 请求未携带管理端会话
- **THEN** 公开认证与应用授权接口 MUST 保持可用
